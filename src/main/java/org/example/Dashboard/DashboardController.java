package org.example.Dashboard;

import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.util.Duration;

public class DashboardController {

    @FXML private Button btnAtualizar;
    @FXML private Button btnNovaVm;

    @FXML private Label lblTotalVms;
    @FXML private Label lblResumoVms;

    @FXML private Label lblAtivas;
    @FXML private Label lblPctAtivas;
    @FXML private ProgressBar pbAtivas;

    @FXML private Label lblDesligadas;
    @FXML private Label lblPctDesligadas;
    @FXML private ProgressBar pbDesligadas;

    @FXML private Label lblNosCluster;
    @FXML private Label lblStatusNos;
    @FXML private ProgressBar pbNosCluster;

    @FXML private Label lblCpuPct;
    @FXML private Label lblCpuDetalhe;
    @FXML private ProgressBar pbCpu;

    @FXML private Label lblRamPct;
    @FXML private Label lblRamDetalhe;
    @FXML private ProgressBar pbRam;

    @FXML private Label lblStoragePct;
    @FXML private Label lblStorageDetalhe;
    @FXML private ProgressBar pbStorage;

    @FXML private TableView<AtividadeRecente> tblAtividades;
    @FXML private TableColumn<AtividadeRecente, String> colEvento;
    @FXML private TableColumn<AtividadeRecente, String> colVm;
    @FXML private TableColumn<AtividadeRecente, String> colUsuario;
    @FXML private TableColumn<AtividadeRecente, String> colQuando;
    @FXML private TableColumn<AtividadeRecente, String> colResultado;

    private final DashboardService dashboardService = new DashboardService();


    private Timeline autoRefreshTimeline;
    private boolean atualizacaoEmAndamento = false;
    private static final int INTERVALO_ATUALIZACAO_SEGUNDOS = 1;

    @FXML
    public void initialize() {
        configurarTabela();
        configurarAcoes();
        atualizarDashboard(false);
        iniciarAutoRefresh();
    }


    private void iniciarAutoRefresh() {
        autoRefreshTimeline = new Timeline(
                new KeyFrame(Duration.seconds(INTERVALO_ATUALIZACAO_SEGUNDOS), event -> atualizarDashboard(true))
        );
        autoRefreshTimeline.setCycleCount(Timeline.INDEFINITE);
        autoRefreshTimeline.play();

        tblAtividades.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null && autoRefreshTimeline != null) {
                autoRefreshTimeline.stop();
            }
        });
    }

    public void atualizarDashboard() {
        atualizarDashboard(false);
    }

    private void atualizarDashboard(boolean silencioso) {
        if (atualizacaoEmAndamento) {
            return;
        }

        atualizacaoEmAndamento = true;
        if (!silencioso) {
            btnAtualizar.setDisable(true);
            btnAtualizar.setText("Atualizando...");
        }

        Task<DashboardResumo> task = new Task<>() {
            @Override
            protected DashboardResumo call() throws Exception {
                return dashboardService.obterResumoConsolidado();
            }
        };

        task.setOnSucceeded(event -> {
            preencherInterface(task.getValue());
            finalizarCicloAtualizacao(silencioso);
        });

        task.setOnFailed(event -> {
            finalizarCicloAtualizacao(silencioso);
            if (!silencioso) {
                Throwable ex = task.getException();
                exibirErro("Erro ao carregar dados do cluster",
                        ex != null ? ex.getMessage() : "Falha desconhecida ao consultar o banco.");
            } else {
                lblStatusNos.setText("Falha na sincronização");
            }
        });

        Thread thread = new Thread(task, "dashboard-loader");
        thread.setDaemon(true);
        thread.start();
    }

    private void finalizarCicloAtualizacao(boolean silencioso) {
        atualizacaoEmAndamento = false;
        if (!silencioso) {
            btnAtualizar.setDisable(false);
            btnAtualizar.setText("Atualizar");
        }
    }
    private void configurarTabela() {
        colEvento.setCellValueFactory(new PropertyValueFactory<>("evento"));
        colVm.setCellValueFactory(new PropertyValueFactory<>("vm"));
        colUsuario.setCellValueFactory(new PropertyValueFactory<>("usuario"));
        colQuando.setCellValueFactory(new PropertyValueFactory<>("quando"));
        colResultado.setCellValueFactory(new PropertyValueFactory<>("resultado"));

        tblAtividades.setPlaceholder(new Label("Nenhuma atividade registrada no cluster."));

        colResultado.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(item);
                switch (item) {
                    case "Sucesso" -> setStyle("-fx-text-fill: #3FB950; -fx-font-weight: bold;");
                    case "Em andamento" -> setStyle("-fx-text-fill: #D29922; -fx-font-weight: bold;");
                    case "Falha" -> setStyle("-fx-text-fill: #F85149; -fx-font-weight: bold;");
                    default -> setStyle("");
                }
            }
        });
    }

    private void configurarAcoes() {
        btnNovaVm.setOnAction(event -> abrirAssistenteNovaVm());
    }



    private void preencherInterface(DashboardResumo r) {
        int totalVms = r.getTotalVms();

        lblTotalVms.setText(String.valueOf(totalVms));
        lblResumoVms.setText(String.format("%d ativas · %d desligadas · %d provisionando",
                r.getVmsAtivas(), r.getVmsDesligadas(), r.getVmsProvisionando()));

        double propAtivas = totalVms > 0 ? (double) r.getVmsAtivas() / totalVms : 0.0;
        lblAtivas.setText(String.valueOf(r.getVmsAtivas()));
        lblPctAtivas.setText(String.format("%.0f%% do total", propAtivas * 100));
        atualizarProgressBar(pbAtivas, propAtivas, "bar-success");

        double propDesligadas = totalVms > 0 ? (double) r.getVmsDesligadas() / totalVms : 0.0;
        lblDesligadas.setText(String.valueOf(r.getVmsDesligadas()));
        lblPctDesligadas.setText(String.format("%.0f%% do total", propDesligadas * 100));
        atualizarProgressBar(pbDesligadas, propDesligadas, "bar-neutral");

        int totalNos = r.getTotalNos();
        double propNos = totalNos > 0 ? (double) r.getNosOnline() / totalNos : 0.0;
        lblNosCluster.setText(r.getNosOnline() + " / " + totalNos);

        if (totalNos == 0) {
            lblStatusNos.setText("Nenhum nó cadastrado");
            atualizarProgressBar(pbNosCluster, 0.0, "bar-neutral");
        } else if (r.getNosOnline() == totalNos) {
            lblStatusNos.setText("Todos online");
            atualizarProgressBar(pbNosCluster, propNos, "bar-success");
        } else {
            int indisponiveis = totalNos - r.getNosOnline();
            lblStatusNos.setText(indisponiveis + " nó(s) indisponível(is)");
            atualizarProgressBar(pbNosCluster, propNos, "bar-warning");
        }

        double propCpu = r.getVcpusTotais() > 0 ? (double) r.getVcpusAlocadas() / r.getVcpusTotais() : 0.0;
        lblCpuPct.setText(String.format("%.0f%%", propCpu * 100));
        lblCpuDetalhe.setText(String.format("%d de %d vCPUs alocadas", r.getVcpusAlocadas(), r.getVcpusTotais()));
        atualizarProgressBar(pbCpu, propCpu, null);

        double propRam = r.getRamTotalGb() > 0 ? (double) r.getRamAlocadaGb() / r.getRamTotalGb() : 0.0;
        lblRamPct.setText(String.format("%.0f%%", propRam * 100));
        lblRamDetalhe.setText(String.format("%d GB de %d GB", r.getRamAlocadaGb(), r.getRamTotalGb()));
        atualizarProgressBar(pbRam, propRam, null);

        double propStorage = r.getStorageTotalGb() > 0 ? (double) r.getStorageAlocadoGb() / r.getStorageTotalGb() : 0.0;
        lblStoragePct.setText(String.format("%.0f%%", propStorage * 100));
        lblStorageDetalhe.setText(String.format("%s de %s",
                formatarCapacidadeGb(r.getStorageAlocadoGb()),
                formatarCapacidadeGb(r.getStorageTotalGb())));
        atualizarProgressBar(pbStorage, propStorage, null);

        tblAtividades.setItems(FXCollections.observableArrayList(r.getAtividades()));
    }

    private void atualizarProgressBar(ProgressBar barra, double proporcao, String classeCorFixa) {
        if (barra == null) return;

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
                new KeyFrame(Duration.millis(450), new KeyValue(barra.progressProperty(), alvo, Interpolator.EASE_BOTH))
        );
        timeline.play();
    }

    private String formatarCapacidadeGb(int gb) {
        if (gb >= 1024) {
            return String.format("%.1f TB", gb / 1024.0);
        }
        return gb + " GB";
    }

    private void abrirAssistenteNovaVm() {
        System.out.println("Abrindo assistente de criação de nova VM...");
    }

    private void exibirErro(String titulo, String mensagem) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("STJERNESTØV CLOUD");
        alert.setHeaderText(titulo);
        alert.setContentText(mensagem);
        alert.showAndWait();
    }
}