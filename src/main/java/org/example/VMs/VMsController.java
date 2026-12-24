package org.example.VMs;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.ContentDisplay;
import javafx.scene.shape.Circle;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.text.Text;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class VMsController {

    private static final int ITENS_POR_PAGINA = 8;
    private static final int INTERVALO_REFRESH_SEGUNDOS = 8;
    private static final String CLASSE_FILTRO_ATIVO = "vm-filter-pill-active";

    private enum FiltroStatus {
        TODAS,
        EXECUCAO,
        DESLIGADA,
        PROVISIONANDO
    }

    @FXML private Text bemvindo;
    @FXML private Button BtnNovaVM;
    @FXML private TextField Pesquisa;

    @FXML private Label lblFiltroTodas;
    @FXML private Label lblFiltroExecucao;
    @FXML private Label lblFiltroDesligadas;
    @FXML private Label lblFiltroProvisionado;

    @FXML private TableView<VmItem> table;
    @FXML private TableColumn<VmItem, String> colNome;
    @FXML private TableColumn<VmItem, Integer> colVMID;
    @FXML private TableColumn<VmItem, String> colStatus;
    @FXML private TableColumn<VmItem, String> colCPU;
    @FXML private TableColumn<VmItem, String> colMemoria;
    @FXML private TableColumn<VmItem, String> colArmazenamento;
    @FXML private TableColumn<VmItem, String> colEndereco;
    @FXML private TableColumn<VmItem, Void> colAcoes;

    @FXML private Text QtdRegistros;
    @FXML private Button BtnAnterior;
    @FXML private Label TextNumList;
    @FXML private Text TxtQtdList;
    @FXML private Button BtnSeguinte;

    private final VmService vmService = new VmService();
    private final List<VmItem> todasVms = new ArrayList<>();
    private final List<VmItem> vmsFiltradas = new ArrayList<>();
    private final Set<Integer> vmsOcupadas = new HashSet<>();

    private FiltroStatus filtroAtual = FiltroStatus.TODAS;
    private int paginaAtual = 1;
    private int usuarioLogadoId = -1;
    private boolean carregamentoEmAndamento = false;
    private Timeline autoRefreshTimeline;
    private Runnable onNovaVmAction;

    @FXML
    public void initialize() {
        configurarColunas();
        configurarFiltros();
        configurarPesquisa();
        configurarPaginacao();
        configurarAcoesCabecalho();
        carregarVms(false);
        iniciarAutoRefresh();
    }

    public void setUsuarioLogado(int usuarioId, String username) {
        this.usuarioLogadoId = usuarioId;
        if (bemvindo != null && username != null && !username.isBlank()) {
            bemvindo.setText("Gerencie as instâncias do cluster Proxmox · " + username);
        }
    }

    public void setOnNovaVmAction(Runnable onNovaVmAction) {
        this.onNovaVmAction = onNovaVmAction;
    }

    private void configurarColunas() {
        table.setPlaceholder(new Label("Nenhuma máquina virtual encontrada."));

        colNome.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().nome()));
        colNome.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setTooltip(null);
                    return;
                }
                VmItem vm = getTableRow() != null ? getTableRow().getItem() : null;
                setText(item);
                if (vm != null) {
                    String infoVlan = vm.vlanTag() != null ? " | VLAN " + vm.vlanTag() : "";
                    setTooltip(new Tooltip("Nó: " + vm.node() + infoVlan));
                }
            }
        });

        colVMID.setCellValueFactory(data -> new SimpleObjectProperty<>(data.getValue().vmid()));
        colCPU.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getCpuFormatada()));
        colMemoria.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getMemoriaFormatada()));
        colArmazenamento.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getArmazenamentoFormatado()));
        colEndereco.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getEnderecoFormatado()));

        colStatus.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().statusExibicao()));
        colStatus.setCellFactory(col -> new TableCell<>() {
            private final Circle dot = new Circle(3.5);
            private final Label badge = new Label();

            {
                dot.getStyleClass().setAll("vm-status-dot");
                badge.setGraphic(dot);
                badge.setGraphicTextGap(6);
                badge.setContentDisplay(ContentDisplay.LEFT);
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                VmItem vm = getTableRow() != null ? getTableRow().getItem() : null;
                badge.setText(item);

                String classeEstado = "vm-status-stopped";
                if (vm != null && vm.isOnline()) {
                    classeEstado = "vm-status-online";
                } else if (vm != null && vm.isProvisionando()) {
                    classeEstado = "vm-status-provisioning";
                } else if (vm != null && vm.isErro()) {
                    classeEstado = "vm-status-error";
                }

                badge.getStyleClass().setAll("vm-status-badge", classeEstado);

                setText(null);
                setGraphic(badge);
                setAlignment(Pos.CENTER_LEFT);
            }
        });

        colAcoes.setCellFactory(col -> new TableCell<>() {
            private final Button btnDetalhes = new Button("Detalhes");
            private final Button btnEnergia = new Button();
            private final HBox box = new HBox(8, btnDetalhes, btnEnergia);

            {
                btnDetalhes.getStyleClass().addAll("vm-action-btn", "vm-action-details");
                btnEnergia.getStyleClass().add("vm-action-btn");
                box.setAlignment(Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                VmItem vm = getTableRow() != null ? getTableRow().getItem() : null;
                if (empty || vm == null) {
                    setGraphic(null);
                    return;
                }

                boolean ocupada = vmsOcupadas.contains(vm.vmid()) || vm.isProvisionando();
                boolean online = vm.isOnline();

                btnDetalhes.setOnAction(e -> abrirDetalhesVm(vm));

                btnEnergia.setText(online ? "Desligar" : "Ligar");
                btnEnergia.setDisable(ocupada);
                btnEnergia.getStyleClass().removeAll("vm-action-start", "vm-action-stop");
                btnEnergia.getStyleClass().add(online ? "vm-action-stop" : "vm-action-start");
                btnEnergia.setOnAction(e -> executarAcao(
                        vm,
                        online ? VmService.AcaoEnergia.PARAR : VmService.AcaoEnergia.INICIAR
                ));

                setGraphic(box);
            }
        });
    }

    private Button criarBotaoAcao(String texto, String tooltip, String classeEstilo) {
        Button btn = new Button(texto);
        btn.setTooltip(new Tooltip(tooltip));
        btn.getStyleClass().addAll("vm-action-btn", classeEstilo);
        return btn;
    }
    private Consumer<VmItem> onDetalhesVmAction;

    public void setOnDetalhesVmAction(Consumer<VmItem> onDetalhesVmAction) {
        this.onDetalhesVmAction = onDetalhesVmAction;
    }

    private void abrirDetalhesVm(VmItem vm) {
        if (onDetalhesVmAction != null) {
            onDetalhesVmAction.accept(vm);
        } else {
            exibirInfo(
                    "Detalhes — " + vm.nome(),
                    "VMID: " + vm.vmid()
                            + "\nNó: " + vm.node()
                            + "\nStatus: " + vm.statusExibicao()
                            + "\nIP: " + vm.getEnderecoFormatado()
            );
        }
    }

    private void configurarFiltros() {
        lblFiltroTodas.setOnMouseClicked(e -> selecionarFiltro(FiltroStatus.TODAS, lblFiltroTodas));
        lblFiltroExecucao.setOnMouseClicked(e -> selecionarFiltro(FiltroStatus.EXECUCAO, lblFiltroExecucao));
        lblFiltroDesligadas.setOnMouseClicked(e -> selecionarFiltro(FiltroStatus.DESLIGADA, lblFiltroDesligadas));
        lblFiltroProvisionado.setOnMouseClicked(e -> selecionarFiltro(FiltroStatus.PROVISIONANDO, lblFiltroProvisionado));
    }

    private void selecionarFiltro(FiltroStatus filtro, Label ativo) {
        filtroAtual = filtro;
        paginaAtual = 1;

        lblFiltroTodas.getStyleClass().remove(CLASSE_FILTRO_ATIVO);
        lblFiltroExecucao.getStyleClass().remove(CLASSE_FILTRO_ATIVO);
        lblFiltroDesligadas.getStyleClass().remove(CLASSE_FILTRO_ATIVO);
        lblFiltroProvisionado.getStyleClass().remove(CLASSE_FILTRO_ATIVO);

        if (!ativo.getStyleClass().contains(CLASSE_FILTRO_ATIVO)) {
            ativo.getStyleClass().add(CLASSE_FILTRO_ATIVO);
        }

        aplicarFiltrosEPaginacao();
    }

    private void configurarPesquisa() {
        Pesquisa.textProperty().addListener((obs, antigo, novo) -> {
            paginaAtual = 1;
            aplicarFiltrosEPaginacao();
        });
    }

    private void configurarPaginacao() {
        BtnAnterior.setOnAction(e -> {
            if (paginaAtual > 1) {
                paginaAtual--;
                renderizarPagina();
            }
        });

        BtnSeguinte.setOnAction(e -> {
            int totalPaginas = calcularTotalPaginas();
            if (paginaAtual < totalPaginas) {
                paginaAtual++;
                renderizarPagina();
            }
        });
    }

    private void configurarAcoesCabecalho() {
        BtnNovaVM.setOnAction(e -> {
            if (onNovaVmAction != null) {
                onNovaVmAction.run();
            } else {
                exibirInfo("Nova VM", "Assistente de provisionamento ainda não vinculado a este botão.");
            }
        });
    }

    private void iniciarAutoRefresh() {
        autoRefreshTimeline = new Timeline(
                new KeyFrame(Duration.seconds(INTERVALO_REFRESH_SEGUNDOS), e -> carregarVms(true))
        );
        autoRefreshTimeline.setCycleCount(Timeline.INDEFINITE);
        autoRefreshTimeline.play();

        table.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene == null && autoRefreshTimeline != null) {
                autoRefreshTimeline.stop();
            }
        });
    }

    public void carregarVms() {
        carregarVms(false);
    }

    private void carregarVms(boolean silencioso) {
        if (carregamentoEmAndamento) {
            return;
        }
        carregamentoEmAndamento = true;

        Task<List<VmItem>> task = new Task<>() {
            @Override
            protected List<VmItem> call() throws Exception {
                return vmService.listarVmsConsolidadas();
            }
        };

        task.setOnSucceeded(e -> {
            todasVms.clear();
            todasVms.addAll(task.getValue());
            atualizarContadoresFiltros();
            aplicarFiltrosEPaginacao();
            carregamentoEmAndamento = false;
        });

        task.setOnFailed(e -> {
            carregamentoEmAndamento = false;
            if (!silencioso) {
                Throwable ex = task.getException();
                exibirErro("Erro ao listar VMs",
                        ex != null ? ex.getMessage() : "Falha desconhecida ao consultar o cluster Proxmox.");
            }
        });

        Thread thread = new Thread(task, "vms-loader");
        thread.setDaemon(true);
        thread.start();
    }

    private void atualizarContadoresFiltros() {
        int total = todasVms.size();
        long execucao = todasVms.stream().filter(VmItem::isOnline).count();
        long desligadas = todasVms.stream().filter(VmItem::isParada).count();
        long provisionando = todasVms.stream().filter(VmItem::isProvisionando).count();

        lblFiltroTodas.setText("Todas · " + total);
        lblFiltroExecucao.setText("Em execução · " + execucao);
        lblFiltroDesligadas.setText("Desligadas · " + desligadas);
        lblFiltroProvisionado.setText("Provisionado · " + provisionando);
    }

    private void aplicarFiltrosEPaginacao() {
        String termo = Pesquisa.getText() == null ? "" : Pesquisa.getText().trim().toLowerCase();

        vmsFiltradas.clear();
        for (VmItem vm : todasVms) {
            boolean bateStatus = switch (filtroAtual) {
                case TODAS -> true;
                case EXECUCAO -> vm.isOnline();
                case DESLIGADA -> vm.isParada();
                case PROVISIONANDO -> vm.isProvisionando();
            };

            if (!bateStatus) {
                continue;
            }

            if (!termo.isEmpty()) {
                boolean bateNome = vm.nome().toLowerCase().contains(termo);
                boolean bateVmid = String.valueOf(vm.vmid()).contains(termo);
                boolean bateIp = vm.enderecoIp() != null && vm.enderecoIp().toLowerCase().contains(termo);
                if (!bateNome && !bateVmid && !bateIp) {
                    continue;
                }
            }

            vmsFiltradas.add(vm);
        }

        int totalPaginas = calcularTotalPaginas();
        if (paginaAtual > totalPaginas) {
            paginaAtual = totalPaginas;
        }
        if (paginaAtual < 1) {
            paginaAtual = 1;
        }

        renderizarPagina();
    }

    private void renderizarPagina() {
        int totalFiltrado = vmsFiltradas.size();
        int totalPaginas = calcularTotalPaginas();

        int inicio = (paginaAtual - 1) * ITENS_POR_PAGINA;
        int fim = Math.min(inicio + ITENS_POR_PAGINA, totalFiltrado);

        List<VmItem> pagina = inicio < totalFiltrado ? vmsFiltradas.subList(inicio, fim) : List.of();
        table.setItems(FXCollections.observableArrayList(pagina));

        if (totalFiltrado == 0) {
            QtdRegistros.setText("Nenhuma máquina virtual encontrada");
        } else {
            QtdRegistros.setText("Exibindo " + pagina.size() + " de " + totalFiltrado + " máquinas virtuais");
        }

        TextNumList.setText(String.valueOf(paginaAtual));
        TxtQtdList.setText("de " + totalPaginas);

        BtnAnterior.setDisable(paginaAtual <= 1);
        BtnSeguinte.setDisable(paginaAtual >= totalPaginas);
    }

    private int calcularTotalPaginas() {
        return Math.max(1, (int) Math.ceil((double) vmsFiltradas.size() / ITENS_POR_PAGINA));
    }

    private void executarAcao(VmItem vm, VmService.AcaoEnergia acao) {
        if (!vmsOcupadas.add(vm.vmid())) {
            return;
        }
        table.refresh();

        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                return vmService.executarAcaoEnergia(vm, acao, usuarioLogadoId);
            }
        };

        task.setOnSucceeded(e -> {
            vmsOcupadas.remove(vm.vmid());
            carregarVms(true);
        });

        task.setOnFailed(e -> {
            vmsOcupadas.remove(vm.vmid());
            table.refresh();
            Throwable ex = task.getException();
            exibirErro("Falha ao executar ação na VM " + vm.nome(),
                    ex != null ? ex.getMessage() : "Erro inesperado ao comunicar com o Proxmox.");
        });

        Thread thread = new Thread(task, "vm-action-" + vm.vmid());
        thread.setDaemon(true);
        thread.start();
    }

    private void conectarSsh(VmItem vm) {
        try {
            vmService.abrirTerminalSsh(vm);
        } catch (Exception ex) {
            exibirErro("Falha ao abrir SSH", ex.getMessage());
        }
    }

    private void exibirErro(String titulo, String mensagem) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("STJERNESTØV CLOUD");
        alert.setHeaderText(titulo);
        alert.setContentText(mensagem);
        alert.showAndWait();
    }

    private void exibirInfo(String titulo, String mensagem) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("STJERNESTØV CLOUD");
        alert.setHeaderText(titulo);
        alert.setContentText(mensagem);
        alert.showAndWait();
    }
}