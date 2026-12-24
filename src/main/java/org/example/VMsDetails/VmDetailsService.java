package org.example.VMsDetails;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.example.Proxmox.ProxmoxApiClient;
import org.example.Proxmox.ProxmoxApiClient.TarefaStatus;
import org.example.Proxmox.ProxmoxApiClient.VmDiscoUso;
import org.example.Proxmox.ProxmoxApiClient.VmRedeLive;
import org.example.Proxmox.ProxmoxApiClient.VmStatusDetalhado;
import org.example.VMs.VmService;
import org.example.VMsDetails.VmDetails.VmAtividadeItem;
import org.example.VMsDetails.VmDetailsDAO.VmDbDetalhes;
import org.example.VMsDetails.VmDetailsDAO.VmSyncPayload;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class VmDetailsService {

    private static final double BYTES_POR_GB = 1024.0 * 1024.0 * 1024.0;
    private static final DateTimeFormatter DATA_COMPLETA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Pattern PADRAO_BASE_DISK = Pattern.compile("base-(\\d+)-disk-");

    private final ProxmoxApiClient proxmoxClient;
    private final VmDetailsDAO detailsDAO;

    public VmDetailsService() {
        this.proxmoxClient = new ProxmoxApiClient();
        this.detailsDAO = new VmDetailsDAO();
    }

    public VmDetails carregarDetalhes(String node, int vmid) throws IOException, InterruptedException {
        return carregarDetalhes(node, vmid, -1);
    }

    public VmDetails carregarDetalhes(String node, int vmid, int usuarioLogadoId) throws IOException, InterruptedException {
        VmStatusDetalhado status = proxmoxClient.buscarStatusVm(node, vmid);
        JsonObject configJson = proxmoxClient.buscarConfigVm(node, vmid);

        Optional<VmRedeLive> agentRedeOpt = status.isOnline()
                ? proxmoxClient.obterRedeVm(node, vmid)
                : Optional.empty();
        Optional<VmDiscoUso> discoUsoOpt = status.isOnline()
                ? proxmoxClient.obterUsoDiscoVm(node, vmid)
                : Optional.empty();
        Optional<String> osInfoOpt = status.isOnline()
                ? proxmoxClient.obterOsInfoVm(node, vmid)
                : Optional.empty();

        String statusApi = (status.status() != null && !status.status().isBlank())
                ? status.status()
                : "stopped";
        String nomeProxmox = (status.nome() != null && !status.nome().isBlank())
                ? status.nome()
                : "vm-" + vmid;
        long uptime = status.uptimeSegundos();

        double cpuPct = status.cpuUsoPercentual();
        int vcpus = status.vcpus() > 0
                ? status.vcpus()
                : Math.max(1, getInt(configJson, "cores", 1) * getInt(configJson, "sockets", 1));

        long memUsadaBytes = status.memoriaUsadaBytes();
        long memTotalBytes = status.memoriaTotalBytes() > 0
                ? status.memoriaTotalBytes()
                : getLong(configJson, "memory", 0L) * 1024L * 1024L;

        boolean discoUsoDisponivel = discoUsoOpt.isPresent() && discoUsoOpt.get().totalBytes() > 0;
        long discoUsadoBytes = discoUsoDisponivel ? discoUsoOpt.get().usadoBytes() : 0L;
        long discoTotalBytes = discoUsoDisponivel ? discoUsoOpt.get().totalBytes() : status.discoTotalBytes();

        String net0 = getString(configJson, "net0", "");
        String ipconfig0 = getString(configJson, "ipconfig0", "");
        String ciUser = getString(configJson, "ciuser", "").trim();
        String osType = getString(configJson, "ostype", "");
        String tagNet0 = extrairValorParametro(net0, "tag");
        Integer vlanTagNet0 = !tagNet0.isBlank() ? parseIntSeguro(tagNet0) : null;
        LocalDateTime dataCriacaoMeta = extrairDataCriacaoMeta(configJson).orElse(null);

        String ipLive = agentRedeOpt.map(VmRedeLive::ipv4).orElse("");
        if (ipLive.isBlank()) {
            String ipCfg = extrairValorParametro(ipconfig0, "ip");
            if (!ipCfg.isBlank() && !"dhcp".equalsIgnoreCase(ipCfg)) {
                int barra = ipCfg.indexOf('/');
                ipLive = barra > 0 ? ipCfg.substring(0, barra).trim() : ipCfg.trim();
            }
        }

        String osPrettyName = osInfoOpt.orElse("").trim();
        Optional<VmDbDetalhes> dbAtualOpt = buscarDbSeguro(vmid);

        Integer baseVmid = extrairTemplateVmidDeDiscos(configJson).orElse(null);
        String templateOrigemDetectado = "";
        if (baseVmid != null) {
            boolean jaTemTemplate = dbAtualOpt
                    .map(db -> (db.templateNome() != null && !db.templateNome().isBlank())
                            || (db.templateOrigem() != null && !db.templateOrigem().isBlank()))
                    .orElse(false);
            if (!jaTemTemplate) {
                templateOrigemDetectado = proxmoxClient.buscarNomeRecursoQemu(baseVmid)
                        .map(n -> n + " (VMID " + baseVmid + ")")
                        .orElse("Template VMID " + baseVmid);
            }
        }

        String statusBancoSync = "running".equalsIgnoreCase(statusApi) ? "ONLINE" : "PARADA";
        VmSyncPayload payload = new VmSyncPayload(
                vmid,
                nomeProxmox,
                node,
                proxmoxClient.getHost(),
                proxmoxClient.getPort(),
                vlanTagNet0,
                vcpus,
                Math.max(1, (int) Math.round(memTotalBytes / BYTES_POR_GB)),
                (int) Math.round(discoTotalBytes / BYTES_POR_GB),
                ipLive,
                ciUser,
                osPrettyName,
                templateOrigemDetectado,
                statusBancoSync,
                dataCriacaoMeta
        );

        Optional<VmDbDetalhes> dbOpt = sincronizarBancoSeguro(payload, usuarioLogadoId);
        List<VmAtividadeItem> historico = dbOpt
                .map(db -> buscarHistoricoSeguro(db.id()))
                .orElse(List.of());

        String nome = (status.nome() != null && !status.nome().isBlank())
                ? status.nome()
                : dbOpt.map(VmDbDetalhes::hostname).orElse("vm-" + vmid);

        String driver = extrairDriverNet(net0);
        String mac = agentRedeOpt.map(VmRedeLive::macAddress)
                .filter(s -> !s.isBlank())
                .orElse(extrairMacNet(net0));
        String bridge = extrairValorParametro(net0, "bridge");
        if (bridge.isBlank()) {
            bridge = dbOpt.map(VmDbDetalhes::vlanBridge).orElse("—");
        }
        Integer vlanTag = vlanTagNet0 != null
                ? vlanTagNet0
                : dbOpt.map(VmDbDetalhes::vlanTag).orElse(null);

        String ifaceNome = agentRedeOpt.map(VmRedeLive::interfaceNome).orElse("net0");
        String interfaceExibicao = driver.isBlank() ? ifaceNome : ifaceNome + " · " + driver;
        if (vlanTag != null) {
            interfaceExibicao += " (VLAN " + vlanTag + ")";
        }

        String ipSimples = !ipLive.isBlank()
                ? ipLive
                : dbOpt.map(VmDbDetalhes::enderecoIp).filter(s -> !s.isBlank()).orElse("—");

        String ipCidr;
        if (agentRedeOpt.isPresent() && agentRedeOpt.get().prefixo() != null) {
            ipCidr = agentRedeOpt.get().ipv4() + "/" + agentRedeOpt.get().prefixo();
        } else {
            String ipCfg = extrairValorParametro(ipconfig0, "ip");
            if (!ipCfg.isBlank() && !"dhcp".equalsIgnoreCase(ipCfg)) {
                ipCidr = ipCfg;
            } else {
                ipCidr = ipSimples;
            }
        }

        String gateway = extrairValorParametro(ipconfig0, "gw");
        if (gateway.isBlank()) {
            gateway = dbOpt.map(VmDbDetalhes::vlanGateway).filter(s -> !s.isBlank()).orElse("—");
        }

        String configRede;
        if (ipconfig0.toLowerCase().contains("ip=dhcp")) {
            configRede = "DHCP (Cloud-Init)";
        } else if (!ipconfig0.isBlank()) {
            configRede = "Estático (Cloud-Init)";
        } else {
            configRede = agentRedeOpt.isPresent() ? "DHCP / Guest Agent" : "Manual";
        }

        String templateOrigem = dbOpt
                .map(db -> {
                    if (db.templateNome() != null && !db.templateNome().isBlank()) {
                        return db.templateNome();
                    }
                    if (db.templateOrigem() != null && !db.templateOrigem().isBlank()) {
                        return db.templateOrigem();
                    }
                    if (db.imagemBase() != null && !db.imagemBase().isBlank()) {
                        return db.imagemBase();
                    }
                    return "";
                })
                .filter(s -> !s.isBlank())
                .orElse(!templateOrigemDetectado.isBlank() ? templateOrigemDetectado : "Não registrado");

        String sistemaOperacional = resolverSistemaOperacional(osPrettyName, osType, dbOpt.orElse(null));
        String criadaEm = dbOpt
                .map(VmDbDetalhes::criadaEm)
                .filter(s -> !s.isBlank() && !"—".equals(s))
                .orElseGet(() -> dataCriacaoMeta != null ? dataCriacaoMeta.format(DATA_COMPLETA) : "—");
        String usuarioInicial = !ciUser.isBlank()
                ? ciUser
                : dbOpt.map(VmDbDetalhes::usuarioSo).filter(s -> !s.isBlank()).orElse("—");

        boolean emProvisionamento = dbOpt
                .map(db -> "PROVISIONANDO".equalsIgnoreCase(db.statusBanco())
                        || "RECRIANDO".equalsIgnoreCase(db.statusBanco()))
                .orElse(false);

        String statusExibicao;
        String categoria;
        if (emProvisionamento) {
            statusExibicao = "Provisionando";
            categoria = "PROVISIONANDO";
        } else if ("running".equalsIgnoreCase(statusApi)) {
            statusExibicao = "Em execução";
            categoria = "EXECUCAO";
        } else if ("stopped".equalsIgnoreCase(statusApi)) {
            statusExibicao = "Parada";
            categoria = "DESLIGADA";
        } else {
            statusExibicao = statusApi;
            categoria = "DESLIGADA";
        }

        return new VmDetails(
                vmid,
                dbOpt.map(VmDbDetalhes::id).orElse(null),
                nome,
                node,
                statusApi,
                statusExibicao,
                categoria,
                uptime,
                sistemaOperacional,
                templateOrigem,
                ipSimples,
                criadaEm,
                usuarioInicial,
                interfaceExibicao,
                bridge,
                ipCidr,
                gateway,
                mac.isBlank() ? "—" : mac.toUpperCase(),
                configRede,
                dbOpt.map(VmDbDetalhes::vlanNome).orElse(null),
                vlanTag,
                cpuPct,
                vcpus,
                memUsadaBytes / BYTES_POR_GB,
                memTotalBytes / BYTES_POR_GB,
                discoUsadoBytes / BYTES_POR_GB,
                discoTotalBytes / BYTES_POR_GB,
                discoUsoDisponivel,
                historico
        );
    }

    public Optional<VmDetails> carregarDetalhesApenasBanco(int vmid) {
        Optional<VmDbDetalhes> dbOpt = buscarDbSeguro(vmid);
        if (dbOpt.isEmpty()) {
            return Optional.empty();
        }

        VmDbDetalhes db = dbOpt.get();
        List<VmAtividadeItem> historico = buscarHistoricoSeguro(db.id());

        String statusBanco = db.statusBanco() != null ? db.statusBanco().toUpperCase() : "PROVISIONANDO";
        String statusExibicao;
        String categoria;
        switch (statusBanco) {
            case "RECRIANDO" -> {
                statusExibicao = "Recriando";
                categoria = "PROVISIONANDO";
            }
            case "ERRO" -> {
                statusExibicao = "Erro";
                categoria = "ERRO";
            }
            case "PROVISIONANDO" -> {
                statusExibicao = "Provisionando";
                categoria = "PROVISIONANDO";
            }
            default -> {
                statusExibicao = statusBanco;
                categoria = "DESLIGADA";
            }
        }

        String ipSimples = db.enderecoIp() != null && !db.enderecoIp().isBlank() ? db.enderecoIp() : "—";
        String bridge = db.vlanBridge() != null && !db.vlanBridge().isBlank() ? db.vlanBridge() : "—";
        String gateway = db.vlanGateway() != null && !db.vlanGateway().isBlank() ? db.vlanGateway() : "—";
        String iface = db.vlanTag() != null ? "net0 (VLAN " + db.vlanTag() + ")" : "net0";
        String templateOrigem = db.templateNome() != null && !db.templateNome().isBlank()
                ? db.templateNome()
                : (db.templateOrigem() != null && !db.templateOrigem().isBlank()
                ? db.templateOrigem()
                : (db.imagemBase() != null && !db.imagemBase().isBlank() ? db.imagemBase() : "—"));

        return Optional.of(new VmDetails(
                vmid,
                db.id(),
                db.hostname(),
                "—",
                statusBanco.toLowerCase(),
                statusExibicao,
                categoria,
                0L,
                resolverSistemaOperacional("", "", db),
                templateOrigem,
                ipSimples,
                db.criadaEm(),
                db.usuarioSo() != null && !db.usuarioSo().isBlank() ? db.usuarioSo() : "—",
                iface,
                bridge,
                ipSimples,
                gateway,
                "—",
                "—",
                db.vlanNome(),
                db.vlanTag(),
                0.0,
                db.vcpus(),
                0.0,
                db.memoriaRamGb(),
                0.0,
                db.discoGb(),
                false,
                historico
        ));
    }

    public String executarAcaoEnergia(VmDetails vm, VmService.AcaoEnergia acao, int usuarioId) throws Exception {
        if (vm == null || acao == null) {
            throw new IllegalArgumentException("VM ou ação inválida.");
        }

        String nomeAcao = acao.name();
        String acaoDb;
        String descricao;
        String statusDestinoBanco;
        int timeoutSeg;

        switch (nomeAcao) {
            case "INICIAR" -> {
                acaoDb = "INICIAR";
                descricao = "Inicialização da VM";
                statusDestinoBanco = "ONLINE";
                timeoutSeg = 60;
            }
            case "REINICIAR" -> {
                acaoDb = "REINICIAR";
                descricao = "Reinicialização da VM";
                statusDestinoBanco = "ONLINE";
                timeoutSeg = 90;
            }
            case "FORCAR_PARADA" -> {
                acaoDb = "PARAR";
                descricao = "Parada forçada da VM";
                statusDestinoBanco = "PARADA";
                timeoutSeg = 60;
            }
            case "PARAR" -> {
                acaoDb = "PARAR";
                descricao = "Desligamento da VM (ACPI shutdown)";
                statusDestinoBanco = "PARADA";
                timeoutSeg = 90;
            }
            default -> throw new IllegalArgumentException("Ação não suportada: " + nomeAcao);
        }

        Integer vmDbId = vm.dbId();
        if (vmDbId == null) {
            VmSyncPayload payload = new VmSyncPayload(
                    vm.vmid(),
                    vm.nome(),
                    vm.node(),
                    proxmoxClient.getHost(),
                    proxmoxClient.getPort(),
                    vm.vlanTag(),
                    vm.vcpus(),
                    Math.max(1, (int) Math.round(vm.memoriaTotalGb())),
                    (int) Math.round(vm.discoTotalGb()),
                    vm.enderecoIp(),
                    vm.usuarioInicial(),
                    "",
                    "Não registrado".equalsIgnoreCase(vm.templateOrigem()) ? "" : vm.templateOrigem(),
                    vm.isOnline() ? "ONLINE" : "PARADA",
                    null
            );
            vmDbId = sincronizarBancoSeguro(payload, usuarioId).map(VmDbDetalhes::id).orElse(null);
        }

        Integer logId = null;
        if (vmDbId != null) {
            try {
                logId = detailsDAO.inserirLog(
                        vmDbId,
                        usuarioId,
                        acaoDb,
                        "EM_ANDAMENTO",
                        descricao + " solicitada no nó " + vm.node() + " (VMID " + vm.vmid() + ")."
                );
            } catch (SQLException e) {
                System.err.println("Aviso: falha ao registrar início da atividade no banco: " + e.getMessage());
            }
        }

        long inicioMs = System.currentTimeMillis();
        boolean logFinalizado = false;

        try {
            String upid = switch (nomeAcao) {
                case "INICIAR" -> proxmoxClient.iniciarVm(vm.node(), vm.vmid());
                case "REINICIAR" -> proxmoxClient.reiniciarVm(vm.node(), vm.vmid());
                case "FORCAR_PARADA" -> proxmoxClient.forcarParadaVm(vm.node(), vm.vmid());
                default -> proxmoxClient.desligarVm(vm.node(), vm.vmid());
            };

            TarefaStatus status = proxmoxClient.aguardarTarefa(vm.node(), upid, timeoutSeg);
            int duracaoSeg = (int) Math.max(0L, Math.round((System.currentTimeMillis() - inicioMs) / 1000.0));

            if (status.concluida() && status.sucesso()) {
                if (logId != null) {
                    atualizarLogSeguro(
                            logId,
                            "SUCESSO",
                            duracaoSeg,
                            descricao + " concluída com sucesso.\nUPID: " + upid + "\nStatus Proxmox: " + status.exitStatus()
                    );
                    logFinalizado = true;
                }
                if (vmDbId != null) {
                    atualizarStatusVmSeguro(vmDbId, statusDestinoBanco);
                }
                return upid;
            }

            if (logId != null) {
                atualizarLogSeguro(
                        logId,
                        "FALHA",
                        duracaoSeg,
                        descricao + " falhou.\nUPID: " + upid + "\nStatus Proxmox: " + status.exitStatus()
                );
                logFinalizado = true;
            }
            throw new IOException(descricao + " falhou: " + status.exitStatus());
        } catch (Exception ex) {
            if (!logFinalizado && logId != null) {
                int duracaoSeg = (int) Math.max(0L, Math.round((System.currentTimeMillis() - inicioMs) / 1000.0));
                atualizarLogSeguro(
                        logId,
                        "FALHA",
                        duracaoSeg,
                        descricao + " interrompida com erro.\nErro: " + ex.getMessage()
                );
            }
            throw ex;
        }
    }

    public void excluirVm(VmDetails vm) throws Exception {
        if (vm.isOnline()) {
            throw new IllegalStateException("Desligue a VM antes de excluí-la.");
        }

        String upid = proxmoxClient.excluirVm(vm.node(), vm.vmid(), true, true);
        TarefaStatus status = proxmoxClient.aguardarTarefa(vm.node(), upid, 60);
        if (!status.concluida() || !status.sucesso()) {
            throw new IOException("Falha ao excluir VM no Proxmox: " + status.exitStatus());
        }

        if (vm.dbId() != null) {
            detailsDAO.excluirVmLocal(vm.dbId());
        }
    }

    public void abrirConsole(VmDetails vm) throws IOException {
        if (vm == null) {
            throw new IllegalArgumentException("Nenhuma VM selecionada.");
        }

        String ip = vm.enderecoIp() == null ? "" : vm.enderecoIp().trim();
        if (ip.isBlank() || "—".equals(ip)) {
            throw new IllegalStateException("Endereço IP não disponível para conexão SSH.");
        }
        if (!ip.matches("[a-zA-Z0-9._:-]+")) {
            throw new IllegalArgumentException("Endereço IP inválido para SSH: " + ip);
        }

        String usuario = vm.usuarioInicial() == null ? "" : vm.usuarioInicial().trim();
        if (usuario.isBlank() || "—".equals(usuario)) {
            usuario = "aluno";
        }
        if (!usuario.matches("[a-zA-Z0-9._-]+")) {
            throw new IllegalArgumentException("Usuário SSH inválido: " + usuario);
        }

        String destino = usuario + "@" + ip;
        String os = System.getProperty("os.name", "").toLowerCase();

        if (os.contains("win")) {
            new ProcessBuilder("cmd.exe", "/c", "start", "cmd.exe", "/k", "ssh " + destino).start();
        } else {
            new ProcessBuilder("x-terminal-emulator", "-e", "ssh", destino).start();
        }
    }

    private Optional<Integer> extrairTemplateVmidDeDiscos(JsonObject configJson) {
        String[] barramentos = {"scsi", "virtio", "sata", "ide"};
        for (String prefixo : barramentos) {
            for (int i = 0; i < 6; i++) {
                String valor = getString(configJson, prefixo + i, "");
                if (valor.isBlank()) {
                    continue;
                }
                Matcher m = PADRAO_BASE_DISK.matcher(valor);
                if (m.find()) {
                    return Optional.ofNullable(parseIntSeguro(m.group(1)));
                }
            }
        }
        return Optional.empty();
    }

    private Optional<LocalDateTime> extrairDataCriacaoMeta(JsonObject configJson) {
        String meta = getString(configJson, "meta", "");
        String ctimeStr = extrairValorParametro(meta, "ctime");
        if (ctimeStr.isBlank()) {
            return Optional.empty();
        }
        try {
            long epochSeg = Long.parseLong(ctimeStr);
            if (epochSeg <= 0) {
                return Optional.empty();
            }
            return Optional.of(LocalDateTime.ofInstant(Instant.ofEpochSecond(epochSeg), ZoneId.systemDefault()));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private String resolverSistemaOperacional(String osPrettyName, String osType, VmDbDetalhes db) {
        if (osPrettyName != null && !osPrettyName.isBlank()) {
            return osPrettyName;
        }
        if (db != null && db.sistemaOperacional() != null && !db.sistemaOperacional().isBlank()) {
            return db.sistemaOperacional();
        }
        if (db != null) {
            String fonte = ((db.templateNome() != null ? db.templateNome() : "") + " "
                    + (db.imagemBase() != null ? db.imagemBase() : "")).toLowerCase();
            if (fonte.contains("ubuntu-24.04") || fonte.contains("ubuntu 24.04")) return "Ubuntu 24.04 LTS";
            if (fonte.contains("ubuntu-22.04") || fonte.contains("ubuntu 22.04")) return "Ubuntu 22.04 LTS";
            if (fonte.contains("debian-12") || fonte.contains("debian 12")) return "Debian 12";
        }
        return switch (osType == null ? "" : osType.toLowerCase()) {
            case "l26" -> "Linux (Kernel 2.6 - 6.x)";
            case "l24" -> "Linux (Kernel 2.4)";
            case "solaris" -> "Solaris";
            case "win11" -> "Windows 11";
            case "win10" -> "Windows 10";
            case "other" -> "Outro / Desconhecido";
            default -> osType == null || osType.isBlank() ? "—" : osType;
        };
    }

    private String extrairDriverNet(String net0) {
        if (net0 == null || net0.isBlank()) return "";
        String primeiro = net0.split(",")[0];
        String[] kv = primeiro.split("=", 2);
        if (kv.length == 0) return "";
        return switch (kv[0].trim().toLowerCase()) {
            case "virtio" -> "VirtIO";
            case "e1000" -> "Intel E1000";
            case "rtl8139" -> "RTL8139";
            default -> kv[0].trim();
        };
    }

    private String extrairMacNet(String net0) {
        if (net0 == null || net0.isBlank()) return "";
        String primeiro = net0.split(",")[0];
        String[] kv = primeiro.split("=", 2);
        return kv.length == 2 ? kv[1].trim() : "";
    }

    private String extrairValorParametro(String config, String chave) {
        if (config == null || config.isBlank()) return "";
        String prefixo = chave.toLowerCase() + "=";
        for (String parte : config.split(",")) {
            String p = parte.trim();
            if (p.toLowerCase().startsWith(prefixo)) {
                return p.substring(prefixo.length()).trim();
            }
        }
        return "";
    }

    private Integer parseIntSeguro(String valor) {
        try {
            return Integer.parseInt(valor);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Optional<VmDbDetalhes> sincronizarBancoSeguro(VmSyncPayload payload, int usuarioLogadoId) {
        try {
            return Optional.ofNullable(detailsDAO.sincronizarVm(payload, usuarioLogadoId));
        } catch (SQLException e) {
            System.err.println("Aviso: falha ao sincronizar VM " + payload.vmid() + " no banco: " + e.getMessage());
            return buscarDbSeguro(payload.vmid());
        }
    }

    private Optional<VmDbDetalhes> buscarDbSeguro(int vmid) {
        try {
            return detailsDAO.buscarPorVmid(vmid);
        } catch (SQLException e) {
            System.err.println("Aviso: falha ao carregar detalhes locais da VM " + vmid + ": " + e.getMessage());
            return Optional.empty();
        }
    }

    private List<VmAtividadeItem> buscarHistoricoSeguro(int vmDbId) {
        try {
            return detailsDAO.buscarHistorico(vmDbId);
        } catch (SQLException e) {
            System.err.println("Aviso: falha ao carregar histórico da VM id=" + vmDbId + ": " + e.getMessage());
            return List.of();
        }
    }

    private void atualizarLogSeguro(int logId, String status, int duracaoSeg, String detalhesLog) {
        try {
            detailsDAO.atualizarLog(logId, status, duracaoSeg, detalhesLog);
        } catch (SQLException e) {
            System.err.println("Aviso: falha ao atualizar log id=" + logId + ": " + e.getMessage());
        }
    }

    private void atualizarStatusVmSeguro(int vmDbId, String status) {
        try {
            detailsDAO.atualizarStatusVm(vmDbId, status);
        } catch (SQLException e) {
            System.err.println("Aviso: falha ao atualizar status da VM id=" + vmDbId + ": " + e.getMessage());
        }
    }

    private static String getString(JsonObject obj, String key, String defaultValue) {
        JsonElement el = obj.get(key);
        return (el != null && !el.isJsonNull()) ? el.getAsString() : defaultValue;
    }

    private static int getInt(JsonObject obj, String key, int defaultValue) {
        JsonElement el = obj.get(key);
        return (el != null && !el.isJsonNull()) ? el.getAsInt() : defaultValue;
    }

    private static long getLong(JsonObject obj, String key, long defaultValue) {
        JsonElement el = obj.get(key);
        return (el != null && !el.isJsonNull()) ? el.getAsLong() : defaultValue;
    }
}