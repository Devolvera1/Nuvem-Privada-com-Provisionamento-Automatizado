package org.example.PaginaPrincipal;

import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.AnchorPane;
import org.example.VMs.VMsController;
import org.example.VMs.VmItem;
import org.example.VMsDetails.VMsDetailsController;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

public class PaginaPrincipalController {

    private static final String ACTIVE_CLASS = "nav-button-active";
    private static final String FXML_VMS = "/VMs.fxml";
    private static final String FXML_VMS_DETAILS = "/VMsDetails.fxml";

    @FXML private Button btnDashboard;
    @FXML private Button btnVMs;
    @FXML private Button btnTemplates;
    @FXML private Button btnSsh;
    @FXML private Button btnConfiguracoes;
    @FXML private Button btnSair;

    @FXML private Label lblTituloPagina;
    @FXML private Label lblSidebarUsuario;
    @FXML private Label lblSidebarAvatar;
    @FXML private Label lblTopUsuario;
    @FXML private Label lblTopEmail;
    @FXML private Label lblTopAvatar;
    @FXML private Label lblStatusProxmox;

    @FXML private AnchorPane conteudoCentral;

    private List<Button> botoesNavegacao;
    private int usuarioLogadoId = -1;
    private String usuarioLogadoNome = "";

    @FXML
    public void initialize() {
        botoesNavegacao = Stream.of(
                btnDashboard,
                btnVMs,
                btnTemplates,
                btnSsh,
                btnConfiguracoes
        ).filter(Objects::nonNull).toList();

        abrirDashboard(null);
    }

    @FXML
    private void abrirDashboard(ActionEvent event) {
        navegarPara(btnDashboard, "Dashboard", "/Dashboard.fxml");
    }

    @FXML
    private void abrirVMs(ActionEvent event) {
        ativarBotao(btnVMs);
        if (lblTituloPagina != null) {
            lblTituloPagina.setText("Máquinas Virtuais");
        }
        VMsController controller = carregarTela(FXML_VMS);
        if (controller != null) {
            if (usuarioLogadoId > 0 || !usuarioLogadoNome.isBlank()) {
                controller.setUsuarioLogado(usuarioLogadoId, usuarioLogadoNome);
            }
            controller.setOnDetalhesVmAction(this::abrirDetalhesVm);
        }
    }

    private void abrirDetalhesVm(VmItem vm) {
        ativarBotao(btnVMs);
        if (lblTituloPagina != null) {
            lblTituloPagina.setText("Detalhes da VM");
        }
        VMsDetailsController controller = carregarTela(FXML_VMS_DETAILS);
        if (controller != null) {
            controller.setOnVoltarAction(() -> abrirVMs(null));
            controller.setOnVmExcluidaAction(() -> abrirVMs(null));
            controller.carregarVm(vm, usuarioLogadoId);
        }
    }

    @FXML
    private void abrirTemplates(ActionEvent event) {
        navegarPara(btnTemplates, "Templates", "/Templates.fxml");
    }

    @FXML
    private void abrirSsh(ActionEvent event) {
        navegarPara(btnSsh, "SSH", "/Ssh.fxml");
    }

    @FXML
    private void abrirConfiguracoes(ActionEvent event) {
        navegarPara(btnConfiguracoes, "Configurações", "/Configuracoes.fxml");
    }

    private void navegarPara(Button botao, String titulo, String caminhoFxml) {
        ativarBotao(botao);
        if (lblTituloPagina != null) {
            lblTituloPagina.setText(titulo);
        }
        carregarTela(caminhoFxml);
    }

    @FXML
    private void sairSessao(ActionEvent event) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(getClass().getResource("/Login.fxml"), "FXML não encontrado: /Login.fxml")
            );
            Parent root = loader.load();
            Scene cenaAtual = ((Node) event.getSource()).getScene();
            cenaAtual.setRoot(root);
        } catch (IOException e) {
            e.printStackTrace();
            System.err.println("Erro ao tentar voltar para a tela de Login.");
        }
    }

    private void ativarBotao(Button botaoSelecionado) {
        if (botoesNavegacao == null || botaoSelecionado == null) {
            return;
        }
        for (Button botao : botoesNavegacao) {
            botao.getStyleClass().remove(ACTIVE_CLASS);
        }
        if (!botaoSelecionado.getStyleClass().contains(ACTIVE_CLASS)) {
            botaoSelecionado.getStyleClass().add(ACTIVE_CLASS);
        }
    }

    private <T> T carregarTela(String caminhoFxml) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(getClass().getResource(caminhoFxml), "FXML não encontrado: " + caminhoFxml)
            );
            Node view = loader.load();

            AnchorPane.setTopAnchor(view, 0.0);
            AnchorPane.setRightAnchor(view, 0.0);
            AnchorPane.setBottomAnchor(view, 0.0);
            AnchorPane.setLeftAnchor(view, 0.0);

            if (conteudoCentral != null) {
                conteudoCentral.getChildren().setAll(view);
            }
            return loader.getController();
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    public void atualizarSessaoUsuario(String nome, String email) {
        atualizarSessaoUsuario(this.usuarioLogadoId, nome, email);
    }

    public void atualizarSessaoUsuario(int usuarioId, String nome, String email) {
        this.usuarioLogadoId = usuarioId;
        String nomeExibicao = (nome != null && !nome.isBlank()) ? nome.trim() : "Usuário";
        this.usuarioLogadoNome = nomeExibicao;
        String emailExibicao = (email != null) ? email.trim() : "";
        String iniciais = extrairIniciais(nomeExibicao);
        if (iniciais.isEmpty()) {
            iniciais = "U";
        }

        if (lblSidebarUsuario != null) lblSidebarUsuario.setText(nomeExibicao);
        if (lblTopUsuario != null) {
            lblTopUsuario.setText(nomeExibicao);
            lblTopUsuario.setVisible(true);
        }
        if (lblTopEmail != null) lblTopEmail.setText(emailExibicao);
        atualizarAvatares(iniciais);
    }

    private void atualizarAvatares(String iniciais) {
        boolean temIniciais = iniciais != null && !iniciais.isBlank();
        if (lblSidebarAvatar != null) {
            lblSidebarAvatar.setText(temIniciais ? iniciais : "");
            lblSidebarAvatar.setVisible(temIniciais);
        }
        if (lblTopAvatar != null) {
            lblTopAvatar.setText(temIniciais ? iniciais : "");
            lblTopAvatar.setVisible(temIniciais);
        }
    }

    private String extrairIniciais(String nomeCompleto) {
        if (nomeCompleto == null || nomeCompleto.isBlank()) {
            return "";
        }

        String[] partes = nomeCompleto.trim().split("\\s+");
        if (partes.length == 1) {
            return partes[0].substring(0, 1).toUpperCase();
        }
        String primeiraLetra = partes[0].substring(0, 1);
        String ultimaLetra = partes[partes.length - 1].substring(0, 1);
        return (primeiraLetra + ultimaLetra).toUpperCase();
    }
}