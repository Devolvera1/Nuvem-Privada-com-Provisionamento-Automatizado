package org.example.Services;

import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

public class EmailService {

    private final String host;
    private final String port;
    private final String username;
    private final String password;
    private final String fromAddress;

    public EmailService() {
        this.host = resolve("MAIL_HOST", "mail.host", "smtp.gmail.com");
        this.port = resolve("MAIL_PORT", "mail.port", "587");
        this.username = resolve("MAIL_USER", "mail.user", "");
        this.password = resolve("MAIL_PASSWORD", "mail.password", "");
        this.fromAddress = resolve("MAIL_FROM", "mail.from", this.username);
    }

    public void enviarCodigoRecuperacao(String destinatarioEmail, String usernameUsuario, String codigo)
            throws MessagingException, UnsupportedEncodingException {
        String assunto = "STJERNESTØV CLOUD — Código de recuperação de senha";

        String corpoTexto = """
                Olá, %s!

                Foi solicitada a recuperação de senha para a sua conta no STJERNESTØV CLOUD.

                Seu código de verificação (válido por 15 minutos): %s

                Se você não fez esta solicitação, ignore este e-mail.
                """.formatted(usernameUsuario, codigo);

        String corpoHtml = montarHtmlCodigoSeguranca(
                "Segurança & Autenticação",
                "Recuperação de Senha",
                usernameUsuario,
                "Recebemos um pedido para redefinir a sua senha. Use o código abaixo para continuar:",
                codigo,
                "15 minutos",
                "#818CF8",
                "Se você não fez esta solicitação, ignore este e-mail. Nenhuma alteração foi realizada na sua conta."
        );

        enviarEmailMultipart(destinatarioEmail, assunto, corpoTexto, corpoHtml);
    }

    public void enviarCodigoMfa(String destinatarioEmail, String usernameUsuario, String codigo)
            throws MessagingException, UnsupportedEncodingException {
        String assunto = "STJERNESTØV CLOUD — Código de verificação de login (MFA)";

        String corpoTexto = """
                Olá, %s!

                Foi detectada uma tentativa de login na sua conta no STJERNESTØV CLOUD.

                Seu código MFA de acesso (válido por 10 minutos): %s

                Se você não reconhece este acesso, redefina sua senha imediatamente.
                """.formatted(usernameUsuario, codigo);

        String corpoHtml = montarHtmlCodigoSeguranca(
                "Autenticação Multifator (MFA)",
                "Verificação de Login",
                usernameUsuario,
                "Detectamos uma tentativa de acesso à sua conta no <strong>STJERNESTØV CLOUD</strong>. Insira o código abaixo no aplicativo para liberar sua sessão:",
                codigo,
                "10 minutos",
                "#D29922",
                "<strong>Não reconhece este acesso?</strong> Alguém pode estar tentando entrar na sua conta. Redefina sua senha imediatamente."
        );

        enviarEmailMultipart(destinatarioEmail, assunto, corpoTexto, corpoHtml);
    }


    private String montarHtmlCodigoSeguranca(
            String categoria,
            String titulo,
            String username,
            String mensagemPrincipal,
            String codigo,
            String validade,
            String corBordaAviso,
            String textoAviso) {

        return """
            <!DOCTYPE html>
            <html lang="pt-BR">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <meta name="color-scheme" content="light">
                <title>STJERNESTØV CLOUD</title>
            </head>

            <body style="
                margin: 0;
                padding: 0;
                background-color: #F5F7FA;
                font-family: Arial, Helvetica, sans-serif;
                color: #334155;
                -webkit-text-size-adjust: 100%%;
            ">

            <table role="presentation" width="100%%" cellpadding="0"
                   cellspacing="0" border="0"
                   style="background-color: #F5F7FA; padding: 32px 12px;">
                <tr>
                    <td align="center">

                        <table role="presentation" width="560" cellpadding="0"
                               cellspacing="0" border="0"
                               style="
                                   width: 100%%;
                                   max-width: 560px;
                                   background-color: #FFFFFF;
                                   border: 1px solid #E2E8F0;
                                   border-radius: 8px;
                               ">

                            <!-- Cabeçalho -->
                            <tr>
                                <td style="
                                    padding: 25px 32px;
                                    border-bottom: 1px solid #E2E8F0;
                                ">
                                    <div style="
                                        font-size: 18px;
                                        font-weight: 700;
                                        letter-spacing: 0.5px;
                                        color: #14233B;
                                    ">
                                        STJERNEST<span style="color: #2563EB;">Ø</span>V
                                        <span style="
                                            font-weight: 400;
                                            color: #64748B;
                                        "> CLOUD</span>
                                    </div>
                                </td>
                            </tr>

                            <!-- Conteúdo -->
                            <tr>
                                <td style="padding: 32px;">

                                    <p style="
                                        margin: 0 0 12px;
                                        font-size: 12px;
                                        font-weight: 600;
                                        letter-spacing: 0.7px;
                                        color: #2563EB;
                                        text-transform: uppercase;
                                    ">
                                        %s
                                    </p>

                                    <h1 style="
                                        margin: 0 0 20px;
                                        font-size: 23px;
                                        line-height: 1.35;
                                        font-weight: 600;
                                        color: #14233B;
                                    ">
                                        %s
                                    </h1>

                                    <p style="
                                        margin: 0 0 14px;
                                        font-size: 14px;
                                        line-height: 1.7;
                                        color: #334155;
                                    ">
                                        Olá, <strong style="color: #14233B;">%s</strong>.
                                    </p>

                                    <p style="
                                        margin: 0 0 26px;
                                        font-size: 14px;
                                        line-height: 1.7;
                                        color: #64748B;
                                    ">
                                        %s
                                    </p>

                                    <!-- Código -->
                                    <table role="presentation" width="100%%"
                                           cellpadding="0" cellspacing="0"
                                           border="0"
                                           style="margin-bottom: 22px;">
                                        <tr>
                                            <td align="center" style="
                                                padding: 24px 16px;
                                                background-color: #F5F7FA;
                                                border: 1px solid #E2E8F0;
                                                border-radius: 6px;
                                            ">
                                                <div style="
                                                    margin-bottom: 10px;
                                                    font-size: 11px;
                                                    font-weight: 600;
                                                    letter-spacing: 1px;
                                                    color: #64748B;
                                                ">
                                                    CÓDIGO DE VERIFICAÇÃO
                                                </div>

                                                <div style="
                                                    font-family: 'Courier New', monospace;
                                                    font-size: 30px;
                                                    font-weight: 700;
                                                    letter-spacing: 7px;
                                                    color: #2563EB;
                                                    overflow-wrap: anywhere;
                                                ">
                                                    %s
                                                </div>
                                            </td>
                                        </tr>
                                    </table>

                                    <p style="
                                        margin: 0 0 24px;
                                        font-size: 13px;
                                        line-height: 1.6;
                                        color: #64748B;
                                    ">
                                        Este código é válido por
                                        <strong style="color: #14233B;">%s</strong>.
                                    </p>

                                    <!-- Aviso -->
                                    <table role="presentation" width="100%%"
                                           cellpadding="0" cellspacing="0"
                                           border="0">
                                        <tr>
                                            <td style="
                                                padding: 13px 16px;
                                                background-color: #F8FAFC;
                                                border-left: 3px solid %s;
                                                font-size: 12px;
                                                line-height: 1.6;
                                                color: #475569;
                                            ">
                                                %s
                                            </td>
                                        </tr>
                                    </table>

                                </td>
                            </tr>

                            <!-- Rodapé -->
                            <tr>
                                <td style="
                                    padding: 20px 32px;
                                    background-color: #F8FAFC;
                                    border-top: 1px solid #E2E8F0;
                                ">
                                    <p style="
                                        margin: 0 0 6px;
                                        font-size: 12px;
                                        font-weight: 600;
                                        color: #14233B;
                                    ">
                                        STJERNESTØV CLOUD
                                    </p>

                                    <p style="
                                        margin: 0;
                                        font-size: 11px;
                                        line-height: 1.6;
                                        color: #94A3B8;
                                    ">
                                        Arquitetura de Nuvem Privada IaaS<br>
                                        Mensagem automática. Não responda a este e-mail.
                                    </p>
                                </td>
                            </tr>

                        </table>

                    </td>
                </tr>
            </table>

            </body>
            </html>
            """.formatted(
                escaparHtml(categoria),
                escaparHtml(titulo),
                escaparHtml(username),
                mensagemPrincipal,
                escaparHtml(codigo),
                escaparHtml(validade),
                corBordaAviso,
                textoAviso
        );
    }


    private void enviarEmailMultipart(String destinatarioEmail, String assunto, String corpoTexto, String corpoHtml)
            throws MessagingException, UnsupportedEncodingException {
        if (destinatarioEmail == null || destinatarioEmail.isBlank()) {
            throw new MessagingException("Usuário sem e-mail cadastrado.");
        }

        Session session = criarSessaoSmtp();

        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(fromAddress, "STJERNESTØV CLOUD", StandardCharsets.UTF_8.name()));
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(destinatarioEmail.trim(), false));
        message.setSubject(assunto, StandardCharsets.UTF_8.name());

        MimeBodyPart textPart = new MimeBodyPart();
        textPart.setText(corpoTexto, StandardCharsets.UTF_8.name());

        MimeBodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(corpoHtml, "text/html; charset=UTF-8");

        Multipart multipart = new MimeMultipart("alternative");
        multipart.addBodyPart(textPart);
        multipart.addBodyPart(htmlPart);

        message.setContent(multipart);
        Transport.send(message);
    }

    private Session criarSessaoSmtp() throws MessagingException {
        if (username.isBlank() || password.isBlank()) {
            throw new MessagingException("Credenciais SMTP não configuradas (MAIL_USER / MAIL_PASSWORD).");
        }

        Properties props = new Properties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", port);
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "10000");

        return Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(username, password);
            }
        });
    }

    private String escaparHtml(String valor) {
        if (valor == null) return "";
        return valor.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private String resolve(String envKey, String propKey, String defaultValue) {
        String prop = System.getProperty(propKey);
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        return defaultValue;
    }
}