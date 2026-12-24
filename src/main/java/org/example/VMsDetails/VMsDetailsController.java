package org.example.VMsDetails;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import org.example.VMs.VmItem;
import org.example.VMs.VmService;
import org.example.VMsDetails.VmDetails.VmAtividadeItem;

import java.net.URL;
import java.util.List;
import java.util.Optional;

public class VMsDetailsController {

    private static final int INTERVALO_REFRESH_SEGUNDOS = 5;

    @FXML private Button btnVoltar;
    @FXML private Text lblTituloVm;
    @FXML private Text lblSubtituloVm;

    @FXML private Button btnIniciar;
    @FXML private Button btnReiniciar;
    @FXML private Button btnDesligar;
    @FXML private Button btnExcluir;
    @FXML private Button btnAbrirConsole;

    @FXML private Label lblInfoNome;
    @FXML private Label lblInfoVmid;
    @FXML private Label lblInfoSo;
    @FXML private Label lblInfoTemplate;
    @FXML private Label lblInfoNode;
    @FXML private Label lblInfoIp;
    @FXML private Label lblInfoCriadaEm;
    @FXML private Label lblInfoUsuario;

    @FXML private Label lblRedeInterface;
    @FXML private Label lblRedeBridge;
    @FXML private Label lblRedeIp;
    @FXML private Label lblRedeGateway;
    @FXML private Label lblRedeMac;
    @FXML private Label lblRedeConfig;

    @FXML private Label lblCpuPct;
    @FXML private Label lblCpuDetalhe;
    @FXML private ProgressBar pbCpu;

    @FXML private Label lblRamPct;
    @FXML private Label lblRamDetalhe;
    @FXML private ProgressBar pbRam;

    @FXML private Label lblStoragePct;
    @FXML private Label lblStorageDetalhe;
    @FXML private ProgressBar pbStorage;

    @FXML private VBox painelLateral;
    @FXML private VBox boxHistorico;

    private final VmDetailsService detailsService = new VmDetailsService();

    private String nodeAtual;
    private int vmidAtual = -1;
    private int usuarioLogadoId = -1;
    private VmDetails detalhesAtuais;

    private boolean atualizacaoEmAndamento = false;
    private boolean refreshPendente = false;
    private boolean acaoEmAndamento = false;
    private Timeline autoRefreshTimeline;

    private Runnable onVoltarAction;
    private Runnable onVmExcluidaAction;

    @FXML
    public void initialize() {
        configurarBotoes();
        configurarCicloDeVida();
        atualizarEstadoBotoes();
    }

    public void setOnVoltarAction(Runnable onVoltarAction) {
        this.onVoltarAction = onVoltarAction;
    }

    public void setOnVmExcluidaAction(Runnable onVmExcluidaAction) {
        this.onVmExcluidaAction = onVmExcluidaAction;
    }

    public void carregarVm(VmItem vm, int usuarioId) {
        if (vm == null) {
            return;
        }
        this.usuarioLogadoId = usuarioId;
        this.nodeAtual = vm.node();
        this.vmidAtual = vm.vmid();
        this.detalhesAtuais = null;
        this.refreshPendente = false;

        lblTituloVm.setText(vm.nome());
        lblSubtituloVm.setText("VMID " + vm.vmid() + " · nó " + vm.node() + " · carregando...");

        if (nodeAtual == null || nodeAtual.isBlank() || "—".equals(nodeAtual)) {
            lblSubtituloVm.setText("VMID " + vm.vmid() + " · aguardando alocação no cluster");
            carregarDetalhesLocais();
            return;
        }

        atualizarDetalhes(false);
        iniciarAutoRefresh();
    }

    private void configurarBotoes() {
        btnVoltar.setOnAction(e -> {
            pararAutoRefresh();
            if (onVoltarAction != null) {
                onVoltarAction.run();
            }
        });

        btnIniciar.setOnAction(e -> executarAcao(VmService.AcaoEnergia.INICIAR));
        btnReiniciar.setOnAction(e -> executarAcao(VmService.AcaoEnergia.REINICIAR));
        btnDesligar.setOnAction(e -> executarAcao(VmService.AcaoEnergia.PARAR));
        btnExcluir.setOnAction(e -> confirmarExclusao());
        btnAbrirConsole.setOnAction(e -> abrirConsole());
    }

    private void configurarCicloDeVida() {
        lblTituloVm.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null) {
                pararAutoRefresh();
            }
        });
    }

    private void iniciarAutoRefresh() {
        pararAutoRefresh();
        autoRefreshTimeline = new Timeline(
                new KeyFrame(Duration.seconds(INTERVALO_REFRESH_SEGUNDOS), e -> atualizarDetalhes(true))
        );
        autoRefreshTimeline.setCycleCount(Timeline.INDEFINITE);
        autoRefreshTimeline.play();
    }

    private void pararAutoRefresh() {
        if (autoRefreshTimeline != null) {
            autoRefreshTimeline.stop();
            autoRefreshTimeline = null;
        }
    }

    private void carregarDetalhesLocais() {
        Task<Optional<VmDetails>> task = new Task<>() {
            @Override
            protected Optional<VmDetails> call() {
                return detailsService.carregarDetalhesApenasBanco(vmidAtual);
            }
        };

        task.setOnSucceeded(e -> {
            Optional<VmDetails> opt = task.getValue();
            if (opt.isPresent()) {
                detalhesAtuais = opt.get();
                preencherInterface(detalhesAtuais);
            }
            atualizarEstadoBotoes();
        });

        task.setOnFailed(e -> atualizarEstadoBotoes());

        Thread thread = new Thread(task, "vm-details-local-" + vmidAtual);
        thread.setDaemon(true);
        thread.start();
    }

    private void atualizarDetalhes(boolean silencioso) {
        if (vmidAtual <= 0 || nodeAtual == null || nodeAtual.isBlank() || "—".equals(nodeAtual)) {
            return;
        }
        if (atualizacaoEmAndamento) {
            refreshPendente = true;
            return;
        }
        atualizacaoEmAndamento = true;
        refreshPendente = false;

        int vmidConsulta = vmidAtual;
        String nodeConsulta = nodeAtual;
        int usuarioConsulta = usuarioLogadoId;

        Task<VmDetails> task = new Task<>() {
            @Override
            protected VmDetails call() throws Exception {
                return detailsService.carregarDetalhes(nodeConsulta, vmidConsulta, usuarioConsulta);
            }
        };

        task.setOnSucceeded(e -> {
            if (vmidConsulta == vmidAtual) {
                detalhesAtuais = task.getValue();
                preencherInterface(detalhesAtuais);
                atualizarEstadoBotoes();
            }
            atualizacaoEmAndamento = false;
            if (refreshPendente) {
                refreshPendente = false;
                atualizarDetalhes(true);
            }
        });

        task.setOnFailed(e -> {
            atualizacaoEmAndamento = false;
            if (!silencioso) {
                Throwable ex = task.getException();
                exibirErro("Erro ao carregar detalhes da VM",
                        ex != null ? ex.getMessage() : "Falha ao consultar o Proxmox.");
            }
            if (refreshPendente) {
                refreshPendente = false;
                atualizarDetalhes(true);
            }
        });

        Thread thread = new Thread(task, "vm-details-loader-" + vmidConsulta);
        thread.setDaemon(true);
        thread.start();
    }

    private void preencherInterface(VmDetails d) {
        lblTituloVm.setText(d.nome());
        lblSubtituloVm.setText(String.format("VMID %d · %s · nó %s · %s",
                d.vmid(), d.sistemaOperacional(), d.node(), d.getUptimeFormatado()));

        lblInfoNome.setText(d.nome());
        lblInfoVmid.setText(String.valueOf(d.vmid()));
        lblInfoSo.setText(d.sistemaOperacional());
        lblInfoTemplate.setText(d.templateOrigem());
        lblInfoNode.setText(d.node());
        lblInfoIp.setText(d.enderecoIp());
        lblInfoCriadaEm.setText(d.criadaEm());
        lblInfoUsuario.setText(d.usuarioInicial());

        lblRedeInterface.setText(d.interfaceRede());
        lblRedeBridge.setText(d.bridge());
        lblRedeIp.setText(d.ipComCidr());
        lblRedeGateway.setText(d.gateway());
        lblRedeMac.setText(d.macAddress());
        lblRedeConfig.setText(d.configuracaoRede());

        double propCpu = d.isOnline() ? Math.max(0.0, Math.min(1.0, d.cpuPercentual() / 100.0)) : 0.0;
        lblCpuPct.setText(String.format("%.0f%%", propCpu * 100));
        lblCpuDetalhe.setText(d.vcpus() + " vCPU(s) alocada(s)");
        animarProgressBar(pbCpu, propCpu, null);

        double propRam = d.memoriaTotalGb() > 0 ? d.memoriaUsadaGb() / d.memoriaTotalGb() : 0.0;
        lblRamPct.setText(String.format("%.0f%%", Math.max(0.0, Math.min(1.0, propRam)) * 100));
        lblRamDetalhe.setText(String.format("%.1f GB de %.1f GB", d.memoriaUsadaGb(), d.memoriaTotalGb()));
        animarProgressBar(pbRam, propRam, null);

        if (d.discoUsoDisponivel() && d.discoTotalGb() > 0) {
            double propStorage = d.discoUsadoGb() / d.discoTotalGb();
            lblStoragePct.setText(String.format("%.0f%%", Math.max(0.0, Math.min(1.0, propStorage)) * 100));
            lblStorageDetalhe.setText(String.format("%s de %s",
                    formatarGb(d.discoUsadoGb()), formatarGb(d.discoTotalGb())));
            animarProgressBar(pbStorage, propStorage, null);
        } else {
            lblStoragePct.setText("—");
            lblStorageDetalhe.setText(formatarGb(d.discoTotalGb()) + " alocados (uso interno indisponível)");
            animarProgressBar(pbStorage, 0.0, "bar-neutral");
        }

        renderizarHistorico(d.historico());
    }

    private void renderizarHistorico(List<VmAtividadeItem> itens) {
        boxHistorico.getChildren().clear();

        if (itens == null || itens.isEmpty()) {
            Label vazio = new Label("Nenhuma atividade registrada para esta VM.");
            vazio.setTextFill(Color.web("#0F172A"));
            vazio.setStyle("-fx-text-fill: #0F172A;");
            vazio.setWrapText(true);
            boxHistorico.getChildren().add(vazio);
            return;
        }

        for (VmAtividadeItem item : itens) {
            VBox bloco = new VBox(4.0);
            bloco.setPadding(new Insets(10, 12, 10, 12));
            bloco.setCursor(Cursor.HAND);

            String estiloPadrao = "-fx-background-color: #F8FAFC; -fx-background-radius: 6; -fx-border-color: #E2E8F0; -fx-border-radius: 6;";
            String estiloHover = "-fx-background-color: #EFF6FF; -fx-background-radius: 6; -fx-border-color: #BFDBFE; -fx-border-radius: 6;";
            bloco.setStyle(estiloPadrao);
            bloco.setOnMouseEntered(e -> bloco.setStyle(estiloHover));
            bloco.setOnMouseExited(e -> bloco.setStyle(estiloPadrao));
            bloco.setOnMouseClicked(e -> abrirDetalhesAtividade(item));

            String corStatus = "#15803D";
            if ("FALHA".equalsIgnoreCase(item.status())) {
                corStatus = "#B91C1C";
            } else if ("EM_ANDAMENTO".equalsIgnoreCase(item.status())) {
                corStatus = "#B45309";
            }

            Circle dot = new Circle(3.5, Color.web(corStatus));
            Label titulo = new Label(item.titulo());
            titulo.setFont(Font.font("System", FontWeight.BOLD, 13.0));
            titulo.setWrapText(true);
            titulo.setTextFill(Color.web("#000000"));
            titulo.setStyle("-fx-text-fill: #000000;");

            HBox cabecalho = new HBox(7.0, dot, titulo);
            cabecalho.setAlignment(Pos.CENTER_LEFT);

            Label subtitulo = new Label(item.subtitulo());
            subtitulo.setTextFill(Color.web("#111827"));
            subtitulo.setStyle("-fx-text-fill: #111827;");
            subtitulo.setWrapText(true);

            bloco.getChildren().addAll(cabecalho, subtitulo);

            if (item.detalhesLog() != null && !item.detalhesLog().isBlank()) {
                Label acaoVer = new Label("Clique para ver o log");
                acaoVer.setFont(Font.font("System", 11.0));
                acaoVer.setTextFill(Color.web("#1D4ED8"));
                acaoVer.setStyle("-fx-text-fill: #1D4ED8;");
                bloco.getChildren().add(acaoVer);
            }

            boxHistorico.getChildren().add(bloco);
        }
    }



    private void abrirDetalhesAtividade(VmAtividadeItem item) {

        Dialog<Void> dialog = new Dialog<>();

        dialog.setTitle("STJERNESTØV CLOUD");
        dialog.setHeaderText(null);

        DialogPane pane = dialog.getDialogPane();

        pane.getStylesheets().add(
                getClass().getResource(
                        "/estilo.css"
                ).toExternalForm()
        );

        URL logoUrl = getClass().getResource("/Imagens/logo.png");

        if (logoUrl != null) {
            Stage stage = (Stage) pane.getScene().getWindow();

            stage.getIcons().add(
                    new Image(logoUrl.toExternalForm())
            );
        }

        pane.getStyleClass().add("activity-dialog");

        pane.setPrefWidth(620);
        pane.setPrefHeight(630);

        ButtonType btnFechar = new ButtonType(
                "Fechar",
                ButtonBar.ButtonData.CANCEL_CLOSE
        );

        pane.getButtonTypes().add(btnFechar);

        Label identificacao = new Label(
                "STJERNESTØV CLOUD  /  HISTÓRICO DE ATIVIDADES"
        );
        identificacao.getStyleClass().add("activity-identification");

        Label titulo = new Label(textoSeguro(item.titulo()));
        titulo.getStyleClass().add("activity-title");
        titulo.setWrapText(true);

        Label subtitulo = new Label(
                "Detalhes e registro técnico da operação."
        );
        subtitulo.getStyleClass().add("activity-subtitle");

        VBox cabecalho = new VBox(7, identificacao, titulo, subtitulo);
        cabecalho.setPadding(new Insets(0, 0, 18, 0));

        Label status = new Label(formatarStatus(item.status()));
        status.getStyleClass().addAll(
                "status-badge",
                obterClasseStatus(item.status())
        );

        HBox linhaStatus = new HBox(
                8,
                criarLabelChave("STATUS"),
                status
        );

        linhaStatus.setAlignment(Pos.CENTER_LEFT);

        GridPane grid = new GridPane();
        grid.setHgap(30);
        grid.setVgap(20);

        ColumnConstraints col1 = new ColumnConstraints();
        col1.setPercentWidth(50);

        ColumnConstraints col2 = new ColumnConstraints();
        col2.setPercentWidth(50);

        grid.getColumnConstraints().addAll(col1, col2);

        adicionarInformacao(grid, "AÇÃO", textoSeguro(item.acao()), 0, 0);
        adicionarInformacao(grid, "USUÁRIO", textoSeguro(item.usuario()), 1, 0);
        adicionarInformacao(grid, "EXECUTADO EM", textoSeguro(item.dataHora()), 0, 1);
        adicionarInformacao(grid, "DURAÇÃO", textoSeguro(item.duracao()), 1, 1);

        VBox secaoInformacoes = new VBox(
                16,
                criarTituloSecao("Informações da operação"),
                linhaStatus,
                grid
        );

        secaoInformacoes.getStyleClass().add("activity-section");

        Label tituloLog = criarTituloSecao("Detalhes técnicos");

        String textoLog = item.detalhesLog() != null
                && !item.detalhesLog().isBlank()
                ? item.detalhesLog()
                : "Sem detalhes adicionais registrados para esta atividade.";

        TextArea areaLog = new TextArea(textoLog);
        areaLog.setEditable(false);
        areaLog.setWrapText(true);
        areaLog.setPrefRowCount(9);
        areaLog.getStyleClass().add("activity-log");

        Button btnCopiar = new Button("Copiar log");
        btnCopiar.getStyleClass().add("activity-copy-button");

        btnCopiar.setOnAction(event -> {

            ClipboardContent conteudo = new ClipboardContent();
            conteudo.putString(areaLog.getText());

            Clipboard.getSystemClipboard().setContent(conteudo);

            btnCopiar.setText("Copiado!");
        });

        Region espaco = new Region();
        HBox.setHgrow(espaco, Priority.ALWAYS);

        HBox linhaLog = new HBox(tituloLog, espaco, btnCopiar);
        linhaLog.setAlignment(Pos.CENTER_LEFT);

        VBox secaoLog = new VBox(12, linhaLog, areaLog);
        secaoLog.getStyleClass().add("activity-section");

        VBox conteudo = new VBox(
                16,
                cabecalho,
                secaoInformacoes,
                secaoLog
        );

        conteudo.getStyleClass().add("activity-content");

        ScrollPane scroll = new ScrollPane(conteudo);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("activity-scroll");

        pane.setContent(scroll);
        Button botaoFechar = (Button) pane.lookupButton(btnFechar);
        botaoFechar.getStyleClass().add("activity-close-button");

        dialog.showAndWait();
    }

    private void adicionarInformacao(
            GridPane grid,
            String titulo,
            String valor,
            int coluna,
            int linha) {

        Label lblTitulo = criarLabelChave(titulo);

        Label lblValor = new Label(valor);
        lblValor.setWrapText(true);
        lblValor.getStyleClass().add("activity-field-value");

        VBox campo = new VBox(6, lblTitulo, lblValor);

        grid.add(campo, coluna, linha);
    }

    private Label criarTituloSecao(String texto) {

        Label label = new Label(texto);
        label.getStyleClass().add("activity-section-title");

        return label;
    }

    private Label criarLabelChave(String texto) {

        Label label = new Label(texto);
        label.getStyleClass().add("activity-field-title");

        return label;
    }

    private String textoSeguro(String texto) {

        return texto == null || texto.isBlank()
                ? "Não informado"
                : texto;
    }

    private String formatarStatus(String status) {

        if (status == null) {
            return "DESCONHECIDO";
        }

        return status.replace("_", " ").toUpperCase();
    }

    private String obterClasseStatus(String status) {

        if (status == null) {
            return "status-neutral";
        }

        return switch (status.toUpperCase()) {
            case "FALHA" -> "status-error";
            case "EM_ANDAMENTO" -> "status-warning";
            case "CONCLUIDO", "SUCESSO" -> "status-success";
            default -> "status-info";
        };
    }


    private void atualizarEstadoBotoes() {
        boolean semDados = detalhesAtuais == null;
        boolean semNo = semDados
                || detalhesAtuais.node() == null
                || detalhesAtuais.node().isBlank()
                || "—".equals(detalhesAtuais.node());
        boolean ocupado = semNo || acaoEmAndamento || detalhesAtuais.isProvisionando();
        boolean online = !semDados && detalhesAtuais.isOnline();

        btnIniciar.setDisable(ocupado || online);
        btnReiniciar.setDisable(ocupado || !online);
        btnDesligar.setDisable(ocupado || !online);
        btnExcluir.setDisable(ocupado || online);
        btnAbrirConsole.setDisable(semNo || acaoEmAndamento || !online);
    }

    private void executarAcao(VmService.AcaoEnergia acao) {
        if (detalhesAtuais == null || acaoEmAndamento) {
            return;
        }
        acaoEmAndamento = true;
        atualizarEstadoBotoes();

        VmDetails alvo = detalhesAtuais;
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return detailsService.executarAcaoEnergia(alvo, acao, usuarioLogadoId);
            }
        };

        task.setOnSucceeded(e -> {
            acaoEmAndamento = false;
            atualizarDetalhes(true);
            atualizarEstadoBotoes();
        });

        task.setOnFailed(e -> {
            acaoEmAndamento = false;
            atualizarDetalhes(true);
            atualizarEstadoBotoes();
            Throwable ex = task.getException();
            exibirErro("Falha ao executar ação",
                    ex != null ? ex.getMessage() : "Erro ao comunicar com o Proxmox.");
        });

        Thread thread = new Thread(task, "vm-details-action-" + alvo.vmid());
        thread.setDaemon(true);
        thread.start();
    }

    private void confirmarExclusao() {
        if (detalhesAtuais == null || acaoEmAndamento) {
            return;
        }
        if (detalhesAtuais.isOnline()) {
            exibirErro("Ação não permitida", "Desligue a máquina virtual antes de excluí-la.");
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("STJERNESTØV CLOUD");
        confirm.setHeaderText("Excluir " + detalhesAtuais.nome() + " (VMID " + detalhesAtuais.vmid() + ")?");
        confirm.setContentText("A máquina virtual e seus discos serão removidos permanentemente do Proxmox e do histórico local.");

        Optional<ButtonType> resposta = confirm.showAndWait();
        if (resposta.isEmpty() || resposta.get() != ButtonType.OK) {
            return;
        }

        acaoEmAndamento = true;
        pararAutoRefresh();
        atualizarEstadoBotoes();

        VmDetails alvo = detalhesAtuais;
        Task<Void> task = new Task<>() {
            @Override
            protected Void call() throws Exception {
                detailsService.excluirVm(alvo);
                return null;
            }
        };

        task.setOnSucceeded(e -> {
            acaoEmAndamento = false;
            if (onVmExcluidaAction != null) {
                onVmExcluidaAction.run();
            } else if (onVoltarAction != null) {
                onVoltarAction.run();
            }
        });

        task.setOnFailed(e -> {
            acaoEmAndamento = false;
            iniciarAutoRefresh();
            atualizarEstadoBotoes();
            Throwable ex = task.getException();
            exibirErro("Falha ao excluir VM",
                    ex != null ? ex.getMessage() : "Erro ao remover a VM.");
        });

        Thread thread = new Thread(task, "vm-delete-" + alvo.vmid());
        thread.setDaemon(true);
        thread.start();
    }

    private void abrirConsole() {
        if (detalhesAtuais == null) {
            return;
        }
        try {
            detailsService.abrirConsole(detalhesAtuais);
        } catch (Exception ex) {
            exibirErro("Falha ao abrir console", ex.getMessage());
        }
    }

    private void animarProgressBar(ProgressBar barra, double proporcao, String classeCorFixa) {
        if (barra == null) {
            return;
        }
        double alvo = Double.isNaN(proporcao) || Double.isInfinite(proporcao)
                ? 0.0
                : Math.max(0.0, Math.min(1.0, proporcao));

        barra.getStyleClass().removeAll("bar-success", "bar-neutral", "bar-warning", "bar-danger");
        if (classeCorFixa != null) {
            barra.getStyleClass().add(classeCorFixa);
        } else if (alvo >= 0.85) {
            barra.getStyleClass().add("bar-danger");
        } else if (alvo >= 0.70) {
            barra.getStyleClass().add("bar-warning");
        }

        double atual = barra.getProgress() < 0 ? 0.0 : barra.getProgress();
        Timeline timeline = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(barra.progressProperty(), atual)),
                new KeyFrame(Duration.millis(400), new KeyValue(barra.progressProperty(), alvo, Interpolator.EASE_BOTH))
        );
        timeline.play();
    }

    private String formatarGb(double gb) {
        if (gb >= 1024.0) {
            return String.format("%.1f TB", gb / 1024.0);
        }
        return String.format("%.0f GB", gb);
    }

    private void exibirErro(String titulo, String mensagem) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("STJERNESTØV CLOUD");
        alert.setHeaderText(titulo);
        alert.setContentText(mensagem);
        alert.showAndWait();
    }
}