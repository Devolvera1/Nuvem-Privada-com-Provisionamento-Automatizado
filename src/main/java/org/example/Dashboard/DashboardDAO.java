package org.example.Dashboard;

import org.example.Database.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class DashboardDAO {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public int contarVmsProvisionando() throws SQLException {
        String sql = "SELECT COUNT(*) FROM maquinas_virtuais WHERE status IN ('PROVISIONANDO', 'RECRIANDO')";

        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public List<AtividadeRecente> carregarAtividadesRecentes() throws SQLException {
        String sql = """
                SELECT
                    lp.acao,
                    vm.hostname,
                    u.username,
                    lp.data_execucao,
                    lp.status
                FROM logs_provisionamento lp
                INNER JOIN maquinas_virtuais vm ON lp.vm_id = vm.id
                INNER JOIN usuarios u ON lp.usuario_id = u.id
                ORDER BY lp.data_execucao DESC, lp.id DESC
                LIMIT 20
                """;

        List<AtividadeRecente> lista = new ArrayList<>();

        try (Connection conn = Database.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                String evento = formatarAcao(rs.getString("acao"));
                String vm = rs.getString("hostname");
                String usuario = rs.getString("username");
                Timestamp ts = rs.getTimestamp("data_execucao");
                String quando = ts != null ? ts.toLocalDateTime().format(FORMATTER) : "-";
                String resultado = formatarStatus(rs.getString("status"));

                lista.add(new AtividadeRecente(evento, vm, usuario, quando, resultado));
            }
        }

        return lista;
    }

    private String formatarAcao(String acao) {
        if (acao == null) return "-";
        return switch (acao) {
            case "CRIAR" -> "Criação de VM";
            case "RECRIAR" -> "Recriação de VM";
            case "INICIAR" -> "Inicialização";
            case "PARAR" -> "Desligamento";
            case "REINICIAR" -> "Reinicialização";
            case "EXCLUIR" -> "Exclusão de VM";
            default -> acao;
        };
    }

    private String formatarStatus(String status) {
        if (status == null) return "-";
        return switch (status) {
            case "SUCESSO" -> "Sucesso";
            case "EM_ANDAMENTO" -> "Em andamento";
            case "FALHA" -> "Falha";
            default -> status;
        };
    }
}