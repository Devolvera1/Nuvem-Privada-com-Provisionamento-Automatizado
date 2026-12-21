package org.example.Login;

import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.example.PaginaPrincipal.PaginaPrincipal;
import org.example.Services.PasswordRecoveryService;
import org.example.Services.SessaoUsuario;

import java.util.prefs.Preferences;

public class LoginController {

    private static final String COLOR_ERROR = "#B91C1C";
    private static final String COLOR_SUCCESS = "#15803D";
    private static final String COLOR_INFO = "#475569";

    private final PasswordRecoveryService service = new PasswordRecoveryService();
    @FXML
    private VBox loginFormBox;
    @FXML
    private VBox mfaFormBox;
    @FXML
    private VBox requestCodeBox;
    @FXML
    private VBox resetPasswordBox;
    @FXML
    private TextField usernameField;
    @FXML
    private PasswordField passwordField;
    @FXML
    private CheckBox rememberMeCheckbox;
    @FXML
    private Hyperlink forgotPasswordLink;
    @FXML
    private Label loginFeedbackLabel;
    @FXML
    private Button loginButton;
    @FXML
    private TextField mfaCodeField;
    @FXML
    private Hyperlink resendMfaLink;
    @FXML
    private Label mfaFeedbackLabel;
    @FXML
    private Button verifyMfaButton;
    @FXML
    private TextField recoveryIdentifierField;
    @FXML
    private Label requestFeedbackLabel;
    @FXML
    private Button sendCodeButton;
    @FXML
    private TextField resetIdentifierField;
    @FXML
    private TextField codeField;
    @FXML
    private PasswordField newPasswordField;
    @FXML
    private PasswordField confirmPasswordField;
    @FXML
    private Label resetFeedbackLabel;
    @FXML
    private Button confirmResetButton;

    private String pendingMfaIdentifier;
    private String pendingMfaPassword;

    @FXML
    public void initialize() {
        loadSavedUser();
    }

    @FXML
    private void showLoginView() {
        pendingMfaIdentifier = null;
        pendingMfaPassword = null;
        clearAllFeedback();
        setPane(loginFormBox);
        updateDefaultButton(loginButton);
    }

    @FXML
    private void showRequestCodeView() {
        pendingMfaIdentifier = null;
        pendingMfaPassword = null;
        clearAllFeedback();
        if (recoveryIdentifierField.getText().isBlank() && !usernameField.getText().isBlank()) {
            recoveryIdentifierField.setText(usernameField.getText().trim());
        }
        setPane(requestCodeBox);
        updateDefaultButton(sendCodeButton);
    }

    @FXML
    private void showResetPasswordView() {
        clearAllFeedback();
        if (resetIdentifierField.getText().isBlank() && !recoveryIdentifierField.getText().isBlank()) {
            resetIdentifierField.setText(recoveryIdentifierField.getText().trim());
        }
        codeField.clear();
        newPasswordField.clear();
        confirmPasswordField.clear();
        setPane(resetPasswordBox);
        updateDefaultButton(confirmResetButton);
    }

    private void loadSavedUser() {
        Preferences prefs = Preferences.userNodeForPackage(LoginController.class);
        String savedUser = prefs.get("saved_username", "");

        if (!savedUser.isEmpty()) {
            usernameField.setText(savedUser);
            if (rememberMeCheckbox != null) {
                rememberMeCheckbox.setSelected(true);
            }
        }
    }


    @FXML
    private void onLogin() {
        String identifier = usernameField.getText().trim();
        String password = passwordField.getText();

        if (identifier.isEmpty() || password.isEmpty()) {
            showFeedback(loginFeedbackLabel, "Informe usuário/e-mail e senha.", COLOR_ERROR);
            return;
        }

        loginButton.setDisable(true);
        showFeedback(loginFeedbackLabel, "Validando credenciais e enviando código MFA...", COLOR_INFO);

        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() throws Exception {
                return service.iniciarLoginMfa(identifier, password);
            }
        };
        Preferences prefs = Preferences.userNodeForPackage(LoginController.class);
        if (rememberMeCheckbox != null && rememberMeCheckbox.isSelected()) {
            prefs.put("saved_username", identifier);
        } else {
            prefs.remove("saved_username");
        }

        task.setOnSucceeded(e -> {
            loginButton.setDisable(false);
            if (Boolean.TRUE.equals(task.getValue())) {
                pendingMfaIdentifier = identifier;
                pendingMfaPassword = password;
                mfaCodeField.clear();
                clearAllFeedback();
                setPane(mfaFormBox);
                updateDefaultButton(verifyMfaButton);
                mfaCodeField.requestFocus();
                showFeedback(
                        mfaFeedbackLabel,
                        "Código MFA de 6 dígitos enviado para o seu e-mail (válido por 10 min).",
                        COLOR_SUCCESS
                );
            } else {
                showFeedback(loginFeedbackLabel, "Credenciais inválidas ou usuário inativo.", COLOR_ERROR);
            }
        });

        task.setOnFailed(e -> {
            loginButton.setDisable(false);
            showFeedback(loginFeedbackLabel, "Falha no login/MFA: " + getErrorMessage(task.getException()), COLOR_ERROR);
        });

        runBackground(task);
    }

    private void abrirTelaPrincipal(String usuario, String email) {
        try {
            Stage stage = (Stage) verifyMfaButton.getScene().getWindow();
            PaginaPrincipal.abrirDashboard(stage, usuario, email);
        } catch (Exception ex) {
            showFeedback(
                    mfaFeedbackLabel,
                    "Erro ao abrir a próxima tela: " + getErrorMessage(ex),
                    COLOR_ERROR
            );
        }
    }

    @FXML
    private void onVerifyMfa() {
        String codigo = mfaCodeField.getText().trim();
        if (pendingMfaIdentifier == null || pendingMfaIdentifier.isBlank()) {
            showLoginView();
            showFeedback(loginFeedbackLabel, "Sessão MFA expirada. Faça login novamente.", COLOR_ERROR);
            return;
        }
        if (codigo.isEmpty()) {
            showFeedback(mfaFeedbackLabel, "Digite o código MFA de 6 dígitos.", COLOR_ERROR);
            return;
        }

        verifyMfaButton.setDisable(true);
        showFeedback(mfaFeedbackLabel, "Verificando código...", COLOR_INFO);

        String usuarioAtual = pendingMfaIdentifier;
        Task<SessaoUsuario> task = new Task<>() {
            @Override
            protected SessaoUsuario call() throws Exception {
                return service.confirmarLoginMfa(usuarioAtual, codigo);
            }
        };

        task.setOnSucceeded(e -> {
            verifyMfaButton.setDisable(false);
            SessaoUsuario sessao = task.getValue();
            if (sessao != null) {
                pendingMfaIdentifier = null;
                pendingMfaPassword = null;
                passwordField.clear();
                showFeedback(mfaFeedbackLabel, "Login MFA confirmado! Redirecionando...", COLOR_SUCCESS);

                abrirTelaPrincipal(sessao.username(), sessao.email());
            } else {
                showFeedback(mfaFeedbackLabel, "Código MFA inválido ou expirado.", COLOR_ERROR);
            }
        });

        task.setOnFailed(e -> {
            verifyMfaButton.setDisable(false);
            showFeedback(mfaFeedbackLabel, "Erro ao validar MFA: " + getErrorMessage(task.getException()), COLOR_ERROR);
        });

        runBackground(task);
    }


    @FXML
    private void onResendMfaCode() {
        if (pendingMfaIdentifier == null || pendingMfaPassword == null) {
            showLoginView();
            return;
        }

        resendMfaLink.setDisable(true);
        verifyMfaButton.setDisable(true);
        showFeedback(mfaFeedbackLabel, "Reenviando código MFA...", COLOR_INFO);

        String usuarioAtual = pendingMfaIdentifier;
        String senhaAtual = pendingMfaPassword;

        Task<Boolean> task = new Task<>() {
            @Override
            protected Boolean call() throws Exception {
                return service.iniciarLoginMfa(usuarioAtual, senhaAtual);
            }
        };

        task.setOnSucceeded(e -> {
            resendMfaLink.setDisable(false);
            verifyMfaButton.setDisable(false);
            mfaCodeField.clear();
            mfaCodeField.requestFocus();
            showFeedback(mfaFeedbackLabel, "Novo código MFA enviado para o seu e-mail.", COLOR_SUCCESS);
        });

        task.setOnFailed(e -> {
            resendMfaLink.setDisable(false);
            verifyMfaButton.setDisable(false);
            showFeedback(mfaFeedbackLabel, "Erro ao reenviar código: " + getErrorMessage(task.getException()), COLOR_ERROR);
        });

        runBackground(task);
    }

    @FXML
    private void onSendCode() {
        String identifier = recoveryIdentifierField.getText().trim();
        if (identifier.isEmpty()) {
            showFeedback(requestFeedbackLabel, "Informe seu e-mail ou usuário cadastrado.", COLOR_ERROR);
            return;
        }

        sendCodeButton.setDisable(true);
        showFeedback(requestFeedbackLabel, "Gerando e enviando código de recuperação...", COLOR_INFO);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                service.solicitarCodigo(identifier);
                return null;
            }
        };

        task.setOnSucceeded(e -> {
            sendCodeButton.setDisable(false);
            resetIdentifierField.setText(identifier);
            showFeedback(
                    requestFeedbackLabel,
                    "Se o cadastro existir, enviamos um código de 6 dígitos para o e-mail cadastrado.",
                    COLOR_SUCCESS
            );
        });

        task.setOnFailed(e -> {
            sendCodeButton.setDisable(false);
            showFeedback(requestFeedbackLabel, "Erro ao processar solicitação: " + getErrorMessage(task.getException()), COLOR_ERROR);
        });

        runBackground(task);
    }

    @FXML
    private void onConfirmReset() {
        String identifier = resetIdentifierField.getText().trim();
        String code = codeField.getText().trim();
        String newPassword = newPasswordField.getText();
        String confirmPassword = confirmPasswordField.getText();

        if (identifier.isEmpty() || code.isEmpty() || newPassword.isEmpty() || confirmPassword.isEmpty()) {
            showFeedback(resetFeedbackLabel, "Preencha todos os campos.", COLOR_ERROR);
            return;
        }
        if (newPassword.length() < 8) {
            showFeedback(resetFeedbackLabel, "A nova senha deve ter pelo menos 8 caracteres.", COLOR_ERROR);
            return;
        }
        if (!newPassword.equals(confirmPassword)) {
            showFeedback(resetFeedbackLabel, "A confirmação de senha não confere.", COLOR_ERROR);
            return;
        }

        confirmResetButton.setDisable(true);
        showFeedback(resetFeedbackLabel, "Atualizando senha...", COLOR_INFO);

        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                service.redefinirSenha(identifier, code, newPassword);
                return null;
            }
        };

        task.setOnSucceeded(e -> {
            confirmResetButton.setDisable(false);

            showLoginView();
            usernameField.setText(identifier);
            passwordField.clear();
            passwordField.requestFocus();
            showFeedback(
                    loginFeedbackLabel,
                    "Senha alterada com sucesso! Digite sua nova senha para entrar.",
                    COLOR_SUCCESS
            );
        });

        task.setOnFailed(e -> {
            confirmResetButton.setDisable(false);
            showFeedback(resetFeedbackLabel, getErrorMessage(task.getException()), COLOR_ERROR);
        });

        runBackground(task);
    }

    private void setPane(VBox activePane) {
        toggleNode(loginFormBox, activePane == loginFormBox);
        toggleNode(mfaFormBox, activePane == mfaFormBox);
        toggleNode(requestCodeBox, activePane == requestCodeBox);
        toggleNode(resetPasswordBox, activePane == resetPasswordBox);
    }

    private void toggleNode(VBox node, boolean active) {
        node.setVisible(active);
        node.setManaged(active);
    }

    private void updateDefaultButton(Button activeDefault) {
        loginButton.setDefaultButton(activeDefault == loginButton);
        verifyMfaButton.setDefaultButton(activeDefault == verifyMfaButton);
        sendCodeButton.setDefaultButton(activeDefault == sendCodeButton);
        confirmResetButton.setDefaultButton(activeDefault == confirmResetButton);
    }

    private void showFeedback(Label label, String message, String colorHex) {
        label.setText(message);
        label.setStyle("-fx-text-fill: " + colorHex + "; -fx-font-size: 12px;");
        label.setVisible(true);
        label.setManaged(true);
    }

    private void clearAllFeedback() {
        hideLabel(loginFeedbackLabel);
        hideLabel(mfaFeedbackLabel);
        hideLabel(requestFeedbackLabel);
        hideLabel(resetFeedbackLabel);
    }

    private void hideLabel(Label label) {
        label.setText("");
        label.setVisible(false);
        label.setManaged(false);
    }

    private String getErrorMessage(Throwable ex) {
        if (ex == null) {
            return "erro desconhecido";
        }
        return ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
    }

    private void runBackground(Task<?> task) {
        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    }
}