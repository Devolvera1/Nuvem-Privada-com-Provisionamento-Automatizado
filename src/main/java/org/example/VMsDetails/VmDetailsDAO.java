package org.example.VMsDetails;

import org.example.Database.Database;
import org.example.VMsDetails.VmDetails.VmAtividadeItem;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class VmDetailsDAO {

    private static final DateTimeFormatter DATA_COMPLETA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DATA_HORA_LOG = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DateTimeFormatter HORA_CURTA = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    public record VmDbDetalhes(
            int id,
            String hostname,
            String statusBanco,
            int vcpus,
            int memoriaRamGb,
            int discoGb,
            String enderecoIp,
            String usuarioSo,
            String sistemaOperacional,
            String templateOrigem,
            String criadaEm,
            String templateNome,
            String imagemBase,
            String vlanNome,
            Integer vlanTag,
            String vlanBridge,
            String vlanSubRede,
            String vlanGateway
    ) {
    }

    public record VmSyncPayload(
            int vmid,
            String hostname,
            String nodeNome,
            String nodeHostIp,
            int nodePorta,
            Integer vlanTag,
            int vcpus,
            int memoriaRamGb,
            int discoGb,
            String enderecoIp,
            String usuarioSo,
            String sistemaOperacional,
            String templateOrigem,
            String statusBanco,
            LocalDateTime dataCriacaoMeta
    ) {
    }

    public Optional<VmDbDetalhes> buscarPorVmid(int vmidProxmox) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            return buscarPorVmid(conn, vmidProxmox);
        }
    }

    public VmDbDetalhes sincronizarVm(VmSyncPayload payload, int usuarioLogadoId) throws SQLException {
        try (Connection conn = Database.getConnection()) {
            Optional<VmDbDetalhes> existenteOpt = buscarPorVmid(conn, payload.vmid());
            if (existenteOpt.isPresent()) {
                atualizarVmExistente(conn, existenteOpt.get(), payload);
                return buscarPorVmid(conn, payload.vmid()).orElse(existenteOpt.get());
            }

            int usuarioId = resolverUsuarioId(conn, usuarioLogadoId);
            int noId = garantirNode(conn, payload.nodeNome(), payload.nodeHostIp(), payload.nodePorta());
            int vlanId = resolverVlanId(conn, payload.vlanTag());
            String hostnameUnico = garantirHostnameUnico(conn, payload.hostname(), payload.vmid());

            String ip = limitar(limparValor(payload.enderecoIp()), 45);
            String usuarioSo = limparValor(payload.usuarioSo());
            usuarioSo = limitar(usuarioSo != null ? usuarioSo : "aluno", 50);
            String sistemaOperacional = limitar(limparValor(payload.sistemaOperacional()), 120);
            String templateOrigem = limitar(limparValor(payload.templateOrigem()), 150);
            String status = "ONLINE".equalsIgnoreCase(payload.statusBanco()) ? "ONLINE" : "PARADA";
            LocalDateTime criadaEm = payload.dataCriacaoMeta() != null
                    ? payload.dataCriacaoMeta()
                    : LocalDateTime.now();

            String insertSql = """
                    INSERT INTO maquinas_virtuais (
                        vmid_proxmox, hostname, usuario_id, no_id, vlan_id,
                        vcpus, memoria_ram_gb, disco_gb, endereco_ip, usuario_so,
                        sistema_operacional, template_origem, user_data_gerado, status, data_criacao
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;

            try (PreparedStatement stmt = conn.prepareStatement(insertSql)) {
                stmt.setInt(1, payload.vmid());
                stmt.setString(2, hostnameUnico);
                stmt.setInt(3, usuarioId);
                stmt.setInt(4, noId);
                stmt.setInt(5, vlanId);
                stmt.setInt(6, Math.max(1, payload.vcpus()));
                stmt.setInt(7, Math.max(1, payload.memoriaRamGb()));
                stmt.setInt(8, Math.max(0, payload.discoGb()));
                if (ip != null) {
                    stmt.setString(9, ip);
                } else {
                    stmt.setNull(9, java.sql.Types.VARCHAR);
                }
                stmt.setString(10, usuarioSo);
                if (sistemaOperacional != null) {
                    stmt.setString(11, sistemaOperacional);
                } else {
                    stmt.setNull(11, java.sql.Types.VARCHAR);
                }
                if (templateOrigem != null) {
                    stmt.setString(12, templateOrigem);
                } else {
                    stmt.setNull(12, java.sql.Types.VARCHAR);
                }
                stmt.setString(13, "# Sincronizada automaticamente do Proxmox VE");
                stmt.setString(14, status);
                stmt.setTimestamp(15, Timestamp.valueOf(criadaEm));
                stmt.executeUpdate();
            } catch (SQLIntegrityConstraintViolationException ignored) {
            }

            return buscarPorVmid(conn, payload.vmid()).orElse(null);
        }
    }

    public int inserirLog(int vmDbId, int usuarioId, String acao, String status, String detalhesLog) throws SQLException {
        String sql = """
                INSERT INTO logs_provisionamento (vm_id, usuario_id, acao, status, detalhes_log)
                VALUES (?, ?, ?, ?, ?)
                """;

        try (Connection conn = Database.getConnection()) {
            int usuarioEfetivo = resolverUsuarioId(conn, usuarioId);
            try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                stmt.setInt(1, vmDbId);
                stmt.setInt(2, usuarioEfetivo);
                stmt.setString(3, acao);
                stmt.setString(4, status);
                stmt.setString(5, detalhesLog);
                stmt.executeUpdate();

                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        return keys.getInt(1);
                    }
                }
            }
        }
        throw new SQLException("Não foi possível obter o ID do log inserido.");
    }

    public void atualizarLog(int logId, String status, int duracaoSegundos, String detalhesLog) throws SQLException {
        String sql = """
                UPDATE logs_provisionamento
                SET status = ?, duracao_segundos = ?, detalhes_log = ?
                WHERE id = ?
                """;

        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, status);
            stmt.setInt(2, Math.max(0, duracaoSegundos));
            stmt.setString(3, detalhesLog);
            stmt.setInt(4, logId);
            stmt.executeUpdate();
        }
    }

    public void atualizarStatusVm(int vmDbId, String status) throws SQLException {
        String sql = "UPDATE maquinas_virtuais SET status = ? WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, status);
            stmt.setInt(2, vmDbId);
            stmt.executeUpdate();
        }
    }

    public List<VmAtividadeItem> buscarHistorico(int vmDbId) throws SQLException {
        String sql = """
                SELECT
                    lp.id,
                    lp.acao,
                    lp.status,
                    lp.duracao_segundos,
                    lp.detalhes_log,
                    lp.data_execucao,
                    COALESCE(u.username, 'sistema') AS username
                FROM logs_provisionamento lp
                LEFT JOIN usuarios u ON lp.usuario_id = u.id
                WHERE lp.vm_id = ?
                ORDER BY lp.data_execucao DESC, lp.id DESC
                LIMIT 15
                """;

        List<VmAtividadeItem> lista = new ArrayList<>();

        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, vmDbId);

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt("id");
                    String acao = rs.getString("acao");
                    String status = rs.getString("status");
                    int duracaoVal = rs.getInt("duracao_segundos");
                    boolean temDuracao = !rs.wasNull();
                    String detalhesLog = rs.getString("detalhes_log");
                    Timestamp ts = rs.getTimestamp("data_execucao");
                    String usuario = rs.getString("username");

                    String titulo = formatarTitulo(acao, status);
                    String quandoCurto = ts != null ? ts.toLocalDateTime().format(HORA_CURTA) : "—";
                    String quandoCompleto = ts != null ? ts.toLocalDateTime().format(DATA_HORA_LOG) : "—";
                    String duracaoTexto = temDuracao ? duracaoVal + "s" : "—";
                    String sufixoDuracao = temDuracao ? " · " + duracaoVal + "s" : "";
                    String subtitulo = quandoCurto + " · " + usuario + sufixoDuracao;

                    lista.add(new VmAtividadeItem(
                            id,
                            acao != null ? acao : "—",
                            titulo,
                            subtitulo,
                            status != null ? status : "—",
                            usuario,
                            quandoCompleto,
                            duracaoTexto,
                            detalhesLog
                    ));
                }
            }
        }

        return lista;
    }

    public void excluirVmLocal(int vmDbId) throws SQLException {
        String sql = "DELETE FROM maquinas_virtuais WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, vmDbId);
            stmt.executeUpdate();
        }
    }

    private Optional<VmDbDetalhes> buscarPorVmid(Connection conn, int vmidProxmox) throws SQLException {
        String sql = """
                SELECT
                    vm.id,
                    vm.hostname,
                    vm.status,
                    vm.vcpus,
                    vm.memoria_ram_gb,
                    vm.disco_gb,
                    vm.endereco_ip,
                    vm.usuario_so,
                    vm.sistema_operacional,
                    vm.template_origem,
                    vm.data_criacao,
                    t.nome AS template_nome,
                    t.imagem_base,
                    v.nome AS vlan_nome,
                    v.tag_vlan,
                    v.bridge,
                    v.sub_rede,
                    v.gateway
                FROM maquinas_virtuais vm
                LEFT JOIN templates_cloudinit t ON vm.template_id = t.id
                LEFT JOIN vlans v ON vm.vlan_id = v.id
                WHERE vm.vmid_proxmox = ?
                LIMIT 1
                """;

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, vmidProxmox);

            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }

                Timestamp ts = rs.getTimestamp("data_criacao");
                String criadaEm = ts != null ? ts.toLocalDateTime().format(DATA_COMPLETA) : "—";

                int tagVal = rs.getInt("tag_vlan");
                Integer tagVlan = rs.wasNull() ? null : tagVal;

                return Optional.of(new VmDbDetalhes(
                        rs.getInt("id"),
                        rs.getString("hostname"),
                        rs.getString("status"),
                        rs.getInt("vcpus"),
                        rs.getInt("memoria_ram_gb"),
                        rs.getInt("disco_gb"),
                        rs.getString("endereco_ip"),
                        rs.getString("usuario_so"),
                        rs.getString("sistema_operacional"),
                        rs.getString("template_origem"),
                        criadaEm,
                        rs.getString("template_nome"),
                        rs.getString("imagem_base"),
                        rs.getString("vlan_nome"),
                        tagVlan,
                        rs.getString("bridge"),
                        rs.getString("sub_rede"),
                        rs.getString("gateway")
                ));
            }
        }
    }

    private void atualizarVmExistente(Connection conn, VmDbDetalhes atual, VmSyncPayload payload) throws SQLException {
        int novoVcpus = payload.vcpus() > 0 ? payload.vcpus() : atual.vcpus();
        int novaRam = payload.memoriaRamGb() > 0 ? payload.memoriaRamGb() : atual.memoriaRamGb();
        int novoDisco = payload.discoGb() > 0 ? payload.discoGb() : atual.discoGb();

        String ipLive = limitar(limparValor(payload.enderecoIp()), 45);
        String novoIp = ipLive != null ? ipLive : atual.enderecoIp();

        String userLive = limitar(limparValor(payload.usuarioSo()), 50);
        String novoUsuario = userLive != null ? userLive : atual.usuarioSo();

        String soLive = limitar(limparValor(payload.sistemaOperacional()), 120);
        String novoSo = soLive != null ? soLive : atual.sistemaOperacional();

        String templateLive = limitar(limparValor(payload.templateOrigem()), 150);
        String novoTemplateOrigem = templateLive != null ? templateLive : atual.templateOrigem();

        String statusAtual = atual.statusBanco() != null ? atual.statusBanco().toUpperCase() : "PARADA";
        boolean emTransicao = "PROVISIONANDO".equals(statusAtual) || "RECRIANDO".equals(statusAtual);
        String novoStatus = emTransicao
                ? statusAtual
                : ("ONLINE".equalsIgnoreCase(payload.statusBanco()) ? "ONLINE" : "PARADA");

        boolean mudou = novoVcpus != atual.vcpus()
                || novaRam != atual.memoriaRamGb()
                || novoDisco != atual.discoGb()
                || !Objects.equals(novoIp, atual.enderecoIp())
                || !Objects.equals(novoUsuario, atual.usuarioSo())
                || !Objects.equals(novoSo, atual.sistemaOperacional())
                || !Objects.equals(novoTemplateOrigem, atual.templateOrigem())
                || !Objects.equals(novoStatus, statusAtual);

        if (!mudou) {
            return;
        }

        String updateSql = """
                UPDATE maquinas_virtuais
                SET vcpus = ?, memoria_ram_gb = ?, disco_gb = ?, endereco_ip = ?, usuario_so = ?,
                    sistema_operacional = ?, template_origem = ?, status = ?
                WHERE id = ?
                """;

        try (PreparedStatement stmt = conn.prepareStatement(updateSql)) {
            stmt.setInt(1, novoVcpus);
            stmt.setInt(2, novaRam);
            stmt.setInt(3, novoDisco);
            if (novoIp != null && !novoIp.isBlank()) {
                stmt.setString(4, novoIp);
            } else {
                stmt.setNull(4, java.sql.Types.VARCHAR);
            }
            stmt.setString(5, novoUsuario != null && !novoUsuario.isBlank() ? novoUsuario : "aluno");
            if (novoSo != null && !novoSo.isBlank()) {
                stmt.setString(6, novoSo);
            } else {
                stmt.setNull(6, java.sql.Types.VARCHAR);
            }
            if (novoTemplateOrigem != null && !novoTemplateOrigem.isBlank()) {
                stmt.setString(7, novoTemplateOrigem);
            } else {
                stmt.setNull(7, java.sql.Types.VARCHAR);
            }
            stmt.setString(8, novoStatus);
            stmt.setInt(9, atual.id());
            stmt.executeUpdate();
        }
    }

    private int resolverUsuarioId(Connection conn, int preferido) throws SQLException {
        if (preferido > 0) {
            try (PreparedStatement stmt = conn.prepareStatement("SELECT id FROM usuarios WHERE id = ? LIMIT 1")) {
                stmt.setInt(1, preferido);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt("id");
                    }
                }
            }
        }
        try (PreparedStatement stmt = conn.prepareStatement("SELECT id FROM usuarios ORDER BY id ASC LIMIT 1");
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return rs.getInt("id");
            }
        }
        throw new SQLException("Nenhum usuário cadastrado na tabela usuarios.");
    }

    private int garantirNode(Connection conn, String nodeNome, String hostIp, int porta) throws SQLException {
        String nome = limitar(limparValor(nodeNome), 100);
        if (nome == null) {
            nome = "pve";
        }

        try (PreparedStatement stmt = conn.prepareStatement("SELECT id FROM nos_cluster WHERE nome = ? LIMIT 1")) {
            stmt.setString(1, nome);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        }

        String ip = limitar(limparValor(hostIp), 45);
        if (ip != null) {
            try (PreparedStatement stmt = conn.prepareStatement("SELECT id FROM nos_cluster WHERE host_ip = ? LIMIT 1")) {
                stmt.setString(1, ip);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt("id");
                    }
                }
            }

            String insertSql = "INSERT INTO nos_cluster (nome, host_ip, porta, status) VALUES (?, ?, ?, 'ONLINE')";
            try (PreparedStatement stmt = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                stmt.setString(1, nome);
                stmt.setString(2, ip);
                stmt.setInt(3, porta > 0 ? porta : 8006);
                stmt.executeUpdate();
                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        return keys.getInt(1);
                    }
                }
            } catch (SQLIntegrityConstraintViolationException ignored) {
            }
        }

        try (PreparedStatement stmt = conn.prepareStatement("SELECT id FROM nos_cluster ORDER BY id ASC LIMIT 1");
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return rs.getInt("id");
            }
        }
        throw new SQLException("Nenhum nó encontrado na tabela nos_cluster.");
    }

    private int resolverVlanId(Connection conn, Integer vlanTag) throws SQLException {
        if (vlanTag != null) {
            try (PreparedStatement stmt = conn.prepareStatement("SELECT id FROM vlans WHERE tag_vlan = ? LIMIT 1")) {
                stmt.setInt(1, vlanTag);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt("id");
                    }
                }
            }
        }
        try (PreparedStatement stmt = conn.prepareStatement("SELECT id FROM vlans ORDER BY ativa DESC, tag_vlan ASC LIMIT 1");
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return rs.getInt("id");
            }
        }
        throw new SQLException("Nenhuma VLAN cadastrada na tabela vlans.");
    }

    private String garantirHostnameUnico(Connection conn, String hostname, int vmid) throws SQLException {
        String base = limparValor(hostname);
        if (base == null) {
            base = "vm-" + vmid;
        }
        base = limitar(base, 100);

        String sql = "SELECT COUNT(*) FROM maquinas_virtuais WHERE hostname = ? AND vmid_proxmox <> ?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, base);
            stmt.setInt(2, vmid);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next() && rs.getInt(1) == 0) {
                    return base;
                }
            }
        }

        String sufixo = "-" + vmid;
        return limitar(base, 100 - sufixo.length()) + sufixo;
    }

    private String limparValor(String valor) {
        if (valor == null) {
            return null;
        }
        String t = valor.trim();
        return (t.isEmpty() || "—".equals(t) || "Não registrado".equalsIgnoreCase(t)) ? null : t;
    }

    private String limitar(String valor, int max) {
        if (valor == null) {
            return null;
        }
        return valor.length() > max ? valor.substring(0, max) : valor;
    }

    private String formatarTitulo(String acao, String status) {
        String base = switch (acao == null ? "" : acao) {
            case "CRIAR" -> "Provisionamento";
            case "RECRIAR" -> "Recriação de VM";
            case "INICIAR" -> "VM iniciada";
            case "PARAR" -> "VM desligada";
            case "REINICIAR" -> "VM reiniciada";
            case "EXCLUIR" -> "Exclusão de VM";
            default -> acao;
        };

        if ("FALHA".equalsIgnoreCase(status)) {
            return base + " (falha)";
        }
        if ("EM_ANDAMENTO".equalsIgnoreCase(status)) {
            return base + " (em andamento)";
        }
        if ("CRIAR".equalsIgnoreCase(acao) && "SUCESSO".equalsIgnoreCase(status)) {
            return "Provisionamento concluído";
        }
        return base;
    }
}