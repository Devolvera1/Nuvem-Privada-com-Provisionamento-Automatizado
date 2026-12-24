package org.example.VMs;

import org.example.Database.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.HashMap;
import java.util.Map;

public class VmDAO {

    public record VmMetadados(
            int id,
            int vmidProxmox,
            String hostname,
            int vcpus,
            int memoriaRamGb,
            int discoGb,
            String enderecoIp,
            String usuarioSo,
            String statusBanco,
            String vlanNome,
            Integer vlanTag
    ) {
    }

    public Map<Integer, VmMetadados> carregarMetadadosPorVmid() throws SQLException {
        String sql = """
                SELECT
                    vm.id,
                    vm.vmid_proxmox,
                    vm.hostname,
                    vm.vcpus,
                    vm.memoria_ram_gb,
                    vm.disco_gb,
                    vm.endereco_ip,
                    vm.usuario_so,
                    vm.status,
                    v.nome AS vlan_nome,
                    v.tag_vlan
                FROM maquinas_virtuais vm
                LEFT JOIN vlans v ON vm.vlan_id = v.id
                """;

        Map<Integer, VmMetadados> mapa = new HashMap<>();

        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                int vmid = rs.getInt("vmid_proxmox");
                int tagVal = rs.getInt("tag_vlan");
                Integer tagVlan = rs.wasNull() ? null : tagVal;

                mapa.put(vmid, new VmMetadados(
                        rs.getInt("id"),
                        vmid,
                        rs.getString("hostname"),
                        rs.getInt("vcpus"),
                        rs.getInt("memoria_ram_gb"),
                        rs.getInt("disco_gb"),
                        rs.getString("endereco_ip"),
                        rs.getString("usuario_so"),
                        rs.getString("status"),
                        rs.getString("vlan_nome"),
                        tagVlan
                ));
            }
        }

        return mapa;
    }

    public void atualizarStatus(int vmDbId, String novoStatus) throws SQLException {
        String sql = "UPDATE maquinas_virtuais SET status = ? WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, novoStatus);
            stmt.setInt(2, vmDbId);
            stmt.executeUpdate();
        }
    }

    public void atualizarIp(int vmDbId, String enderecoIp) throws SQLException {
        String sql = "UPDATE maquinas_virtuais SET endereco_ip = ? WHERE id = ?";
        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, enderecoIp);
            stmt.setInt(2, vmDbId);
            stmt.executeUpdate();
        }
    }

    public int inserirLog(int vmDbId, int usuarioId, String acao, String status, Integer duracaoSegundos, String detalhesLog)
            throws SQLException {
        String sql = """
                INSERT INTO logs_provisionamento (vm_id, usuario_id, acao, status, duracao_segundos, detalhes_log)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setInt(1, vmDbId);
            stmt.setInt(2, usuarioId);
            stmt.setString(3, acao);
            stmt.setString(4, status);
            if (duracaoSegundos != null) {
                stmt.setInt(5, duracaoSegundos);
            } else {
                stmt.setNull(5, Types.INTEGER);
            }
            stmt.setString(6, detalhesLog);
            stmt.executeUpdate();

            try (ResultSet keys = stmt.getGeneratedKeys()) {
                return keys.next() ? keys.getInt(1) : -1;
            }
        }
    }

    public void finalizarLog(int logId, String status, int duracaoSegundos, String detalhesLog) throws SQLException {
        String sql = """
                UPDATE logs_provisionamento
                SET status = ?, duracao_segundos = ?, detalhes_log = ?
                WHERE id = ?
                """;

        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, status);
            stmt.setInt(2, duracaoSegundos);
            stmt.setString(3, detalhesLog);
            stmt.setInt(4, logId);
            stmt.executeUpdate();
        }
    }

    public int resolverUsuarioPadraoId() throws SQLException {
        String sql = "SELECT id FROM usuarios WHERE status = 'ATIVO' ORDER BY id ASC LIMIT 1";
        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1);
            }
            throw new SQLException("Nenhum usuário ativo encontrado na tabela usuarios.");
        }
    }
}