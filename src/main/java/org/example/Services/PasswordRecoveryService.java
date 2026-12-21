package org.example.Services;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;

import org.example.Database.Database;
import org.mindrot.jbcrypt.BCrypt;

public class PasswordRecoveryService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private final EmailService emailService = new EmailService();

    public boolean iniciarLoginMfa(String identifier, String plainPassword) throws Exception {
        String normalized = identifier.trim();
        String sql = """
                SELECT id, username, email, senha, status
                FROM usuarios
                WHERE (username = ? OR email = ?)
                LIMIT 1
                """;

        try (Connection conn = Database.getConnection()) {
            UsuarioAuthRecord auth;
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, normalized);
                stmt.setString(2, normalized);

                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) {
                        return false;
                    }
                    if (!"ATIVO".equalsIgnoreCase(rs.getString("status"))) {
                        return false;
                    }
                    auth = new UsuarioAuthRecord(
                            rs.getInt("id"),
                            rs.getString("username"),
                            rs.getString("email"),
                            rs.getString("senha")
                    );
                }
            }

            if (!BCrypt.checkpw(plainPassword, auth.senhaHash())) {
                return false;
            }

            if (auth.email() == null || auth.email().isBlank()) {
                throw new IllegalStateException("Usuário sem e-mail cadastrado para receber o código MFA.");
            }

            conn.setAutoCommit(false);
            try {
                invalidarCodigosMfaAntigos(conn, auth.id());

                String codigo = gerarCodigoSeisDigitos();
                String codigoHash = sha256(codigo);
                Timestamp expiraEm = Timestamp.from(Instant.now().plus(10, ChronoUnit.MINUTES));

                inserirCodigoMfa(conn, auth.id(), codigoHash, expiraEm);
                conn.commit();

                emailService.enviarCodigoMfa(auth.email(), auth.username(), codigo);
                System.out.println("[MFA LOGIN] Usuário: " + auth.username()
                        + " (" + auth.email() + ") | Código (10 min): " + codigo);
                return true;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public SessaoUsuario confirmarLoginMfa(String identifier, String codigo) throws Exception {
        String normalized = identifier.trim();
        String codigoHash = sha256(codigo.trim());

        try (Connection conn = Database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                UsuarioRecord usuario = buscarUsuarioAtivo(conn, normalized);
                if (usuario == null) {
                    conn.commit();
                    return null;
                }

                Integer mfaId = buscarCodigoMfaValido(conn, usuario.id(), codigoHash);
                if (mfaId == null) {
                    conn.commit();
                    return null;
                }

                marcarCodigoMfaComoUsado(conn, mfaId);
                atualizarUltimoAcesso(conn, usuario.id());
                conn.commit();

                String emailReal = usuario.email() != null ? usuario.email().trim() : "";
                return new SessaoUsuario(usuario.username(), emailReal);
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public void solicitarCodigo(String identifier) throws Exception {
        String normalized = identifier.trim();

        try (Connection conn = Database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                UsuarioRecord usuario = buscarUsuarioAtivo(conn, normalized);
                if (usuario != null) {
                    invalidarTokensAntigos(conn, usuario.id());

                    String codigo = gerarCodigoSeisDigitos();
                    String tokenHash = sha256(codigo);
                    Timestamp expiraEm = Timestamp.from(Instant.now().plus(15, ChronoUnit.MINUTES));

                    inserirToken(conn, usuario.id(), tokenHash, expiraEm);
                    conn.commit();

                    if (usuario.email() != null && !usuario.email().isBlank()) {
                        emailService.enviarCodigoRecuperacao(usuario.email(), usuario.username(), codigo);
                    }

                    System.out.println("[RECUPERAÇÃO] Usuário: " + usuario.username()
                            + " (" + usuario.email() + ") | Código (15 min): " + codigo);
                } else {
                    conn.commit();
                }
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public void redefinirSenha(String identifier, String codigo, String novaSenha) throws Exception {
        String normalized = identifier.trim();
        String codigoHash = sha256(codigo.trim());
        String novoHashBCrypt = BCrypt.hashpw(novaSenha, BCrypt.gensalt(12));

        try (Connection conn = Database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                UsuarioRecord usuario = buscarUsuarioAtivo(conn, normalized);
                if (usuario == null) {
                    throw new IllegalArgumentException("Código inválido ou expirado.");
                }

                Integer tokenId = buscarTokenValido(conn, usuario.id(), codigoHash);
                if (tokenId == null) {
                    throw new IllegalArgumentException("Código inválido ou expirado.");
                }

                atualizarSenhaUsuario(conn, usuario.id(), novoHashBCrypt);
                marcarTokenComoUsado(conn, tokenId);

                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    private UsuarioRecord buscarUsuarioAtivo(Connection conn, String identifier) throws SQLException {
        String sql = """
                SELECT id, username, email
                FROM usuarios
                WHERE (username = ? OR email = ?)
                  AND status = 'ATIVO'
                LIMIT 1
                """;
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, identifier);
            stmt.setString(2, identifier);

            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new UsuarioRecord(
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getString("email")
                );
            }
        }
    }

    private void atualizarUltimoAcesso(Connection conn, int usuarioId) throws SQLException {
        String sql = "UPDATE usuarios SET ultimo_acesso = CURRENT_TIMESTAMP WHERE id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, usuarioId);
            stmt.executeUpdate();
        }
    }

    private void invalidarCodigosMfaAntigos(Connection conn, int usuarioId) throws SQLException {
        String sql = "UPDATE codigos_mfa_login SET usado = TRUE WHERE usuario_id = ? AND usado = FALSE";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, usuarioId);
            stmt.executeUpdate();
        }
    }

    private void inserirCodigoMfa(Connection conn, int usuarioId, String codigoHash, Timestamp expiraEm)
            throws SQLException {
        String sql = """
                INSERT INTO codigos_mfa_login (usuario_id, codigo_hash, expires_at, usado)
                VALUES (?, ?, ?, FALSE)
                """;
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, usuarioId);
            stmt.setString(2, codigoHash);
            stmt.setTimestamp(3, expiraEm);
            stmt.executeUpdate();
        }
    }

    private Integer buscarCodigoMfaValido(Connection conn, int usuarioId, String codigoHash) throws SQLException {
        String sql = """
                SELECT id
                FROM codigos_mfa_login
                WHERE usuario_id = ?
                  AND codigo_hash = ?
                  AND usado = FALSE
                  AND expires_at > CURRENT_TIMESTAMP
                ORDER BY id DESC
                LIMIT 1
                """;
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, usuarioId);
            stmt.setString(2, codigoHash);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getInt("id") : null;
            }
        }
    }

    private void marcarCodigoMfaComoUsado(Connection conn, int mfaId) throws SQLException {
        String sql = "UPDATE codigos_mfa_login SET usado = TRUE WHERE id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, mfaId);
            stmt.executeUpdate();
        }
    }

    private void invalidarTokensAntigos(Connection conn, int usuarioId) throws SQLException {
        String sql = "UPDATE tokens_recuperacao_senha SET usado = TRUE WHERE usuario_id = ? AND usado = FALSE";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, usuarioId);
            stmt.executeUpdate();
        }
    }

    private void inserirToken(Connection conn, int usuarioId, String tokenHash, Timestamp expiraEm)
            throws SQLException {
        String sql = """
                INSERT INTO tokens_recuperacao_senha (usuario_id, token_hash, expires_at, usado)
                VALUES (?, ?, ?, FALSE)
                """;
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, usuarioId);
            stmt.setString(2, tokenHash);
            stmt.setTimestamp(3, expiraEm);
            stmt.executeUpdate();
        }
    }

    private Integer buscarTokenValido(Connection conn, int usuarioId, String codigoHash) throws SQLException {
        String sql = """
                SELECT id
                FROM tokens_recuperacao_senha
                WHERE usuario_id = ?
                  AND token_hash = ?
                  AND usado = FALSE
                  AND expires_at > CURRENT_TIMESTAMP
                ORDER BY id DESC
                LIMIT 1
                """;
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, usuarioId);
            stmt.setString(2, codigoHash);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getInt("id") : null;
            }
        }
    }

    private void atualizarSenhaUsuario(Connection conn, int usuarioId, String novoHashBCrypt) throws SQLException {
        String sql = "UPDATE usuarios SET senha = ? WHERE id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, novoHashBCrypt);
            stmt.setInt(2, usuarioId);
            stmt.executeUpdate();
        }
    }

    private void marcarTokenComoUsado(Connection conn, int tokenId) throws SQLException {
        String sql = "UPDATE tokens_recuperacao_senha SET usado = TRUE WHERE id = ?";
        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, tokenId);
            stmt.executeUpdate();
        }
    }

    private String gerarCodigoSeisDigitos() {
        int codigo = 100000 + SECURE_RANDOM.nextInt(900000);
        return String.valueOf(codigo);
    }

    private String sha256(String value) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
    }

    private record UsuarioRecord(int id, String username, String email) {}
    private record UsuarioAuthRecord(int id, String username, String email, String senhaHash) {}
}