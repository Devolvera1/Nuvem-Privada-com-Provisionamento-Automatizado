package org.example.VMs;

import org.example.Proxmox.ProxmoxApiClient;
import org.example.Proxmox.ProxmoxApiClient.TarefaStatus;
import org.example.Proxmox.ProxmoxClusterSnapshot;
import org.example.Proxmox.ProxmoxVm;

import java.io.IOException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VmService {

    private static final double BYTES_POR_GB = 1024.0 * 1024.0 * 1024.0;

    public enum AcaoEnergia {
        INICIAR("INICIAR", "ONLINE"),
        PARAR("PARAR", "PARADA"),
        FORCAR_PARADA("PARAR", "PARADA"),
        REINICIAR("REINICIAR", "ONLINE");

        private final String acaoLog;
        private final String statusFinalDb;

        AcaoEnergia(String acaoLog, String statusFinalDb) {
            this.acaoLog = acaoLog;
            this.statusFinalDb = statusFinalDb;
        }

        public String getAcaoLog() {
            return acaoLog;
        }

        public String getStatusFinalDb() {
            return statusFinalDb;
        }
    }

    private record IpVm(int vmid, String ip) {
    }

    private final ProxmoxApiClient proxmoxClient;
    private final VmDAO vmDAO;

    public VmService() {
        this.proxmoxClient = new ProxmoxApiClient();
        this.vmDAO = new VmDAO();
    }

    public List<VmItem> listarVmsConsolidadas() throws IOException, InterruptedException {
        ProxmoxClusterSnapshot snapshot = proxmoxClient.buscarRecursosCluster();
        List<ProxmoxVm> vmsProxmox = snapshot.vms();

        Map<Integer, VmDAO.VmMetadados> metadadosMap = carregarMetadadosSeguro();
        Map<Integer, String> ipsLive = buscarIpsEmParalelo(vmsProxmox);

        List<VmItem> resultado = new ArrayList<>();
        Set<Integer> vmidsEncontrados = new HashSet<>();

        for (ProxmoxVm pvm : vmsProxmox) {
            vmidsEncontrados.add(pvm.vmid());
            VmDAO.VmMetadados meta = metadadosMap.get(pvm.vmid());

            String ip = ipsLive.get(pvm.vmid());
            if (ip != null && meta != null && !ip.equals(meta.enderecoIp())) {
                atualizarIpSeguro(meta.id(), ip);
            } else if (ip == null && meta != null) {
                ip = meta.enderecoIp();
            }

            boolean emProvisionamentoDb = meta != null
                    && ("PROVISIONANDO".equalsIgnoreCase(meta.statusBanco())
                    || "RECRIANDO".equalsIgnoreCase(meta.statusBanco()));
            boolean emErroDb = meta != null
                    && "ERRO".equalsIgnoreCase(meta.statusBanco())
                    && !pvm.isOnline();

            String statusExibicao;
            String categoria;
            if (emProvisionamentoDb) {
                statusExibicao = "RECRIANDO".equalsIgnoreCase(meta.statusBanco()) ? "Recriando" : "Provisionando";
                categoria = "PROVISIONANDO";
            } else if (emErroDb) {
                statusExibicao = "Erro";
                categoria = "ERRO";
            } else if (pvm.isOnline()) {
                statusExibicao = "Em execução";
                categoria = "EXECUCAO";
            } else if (pvm.isParada()) {
                statusExibicao = "Parada";
                categoria = "DESLIGADA";
            } else {
                statusExibicao = pvm.status();
                categoria = "DESLIGADA";
            }

            resultado.add(new VmItem(
                    pvm.vmid(),
                    meta != null ? meta.id() : null,
                    pvm.nome(),
                    pvm.node(),
                    pvm.status(),
                    statusExibicao,
                    categoria,
                    pvm.cpuUsoPercentual(),
                    pvm.vcpus(),
                    pvm.memoriaUsadaBytes() / BYTES_POR_GB,
                    pvm.getMemoriaTotalGb(),
                    pvm.getDiscoTotalGb(),
                    ip,
                    meta != null ? meta.usuarioSo() : "aluno",
                    meta != null ? meta.vlanNome() : null,
                    meta != null ? meta.vlanTag() : null
            ));
        }

        for (VmDAO.VmMetadados meta : metadadosMap.values()) {
            if (!vmidsEncontrados.contains(meta.vmidProxmox())
                    && ("PROVISIONANDO".equalsIgnoreCase(meta.statusBanco())
                    || "RECRIANDO".equalsIgnoreCase(meta.statusBanco())
                    || "ERRO".equalsIgnoreCase(meta.statusBanco()))) {
                boolean isErro = "ERRO".equalsIgnoreCase(meta.statusBanco());
                String statusExibicao = isErro
                        ? "Erro"
                        : ("RECRIANDO".equalsIgnoreCase(meta.statusBanco()) ? "Recriando" : "Provisionando");
                String categoria = isErro ? "ERRO" : "PROVISIONANDO";

                resultado.add(new VmItem(
                        meta.vmidProxmox(),
                        meta.id(),
                        meta.hostname(),
                        "—",
                        isErro ? "error" : "provisioning",
                        statusExibicao,
                        categoria,
                        0.0,
                        meta.vcpus(),
                        0.0,
                        meta.memoriaRamGb(),
                        meta.discoGb(),
                        meta.enderecoIp(),
                        meta.usuarioSo(),
                        meta.vlanNome(),
                        meta.vlanTag()
                ));
            }
        }

        resultado.sort(Comparator.comparingInt(VmItem::vmid));
        return resultado;
    }

    public String executarAcaoEnergia(VmItem vm, AcaoEnergia acao, int usuarioId) throws Exception {
        if (vm.node() == null || vm.node().isBlank() || "—".equals(vm.node())) {
            throw new IllegalStateException("Nó do cluster ainda não disponível para esta VM.");
        }

        Instant inicio = Instant.now();
        int logId = -1;

        if (vm.dbId() != null) {
            int uidEfetivo = usuarioId > 0 ? usuarioId : vmDAO.resolverUsuarioPadraoId();
            logId = vmDAO.inserirLog(
                    vm.dbId(),
                    uidEfetivo,
                    acao.getAcaoLog(),
                    "EM_ANDAMENTO",
                    null,
                    "Enviando comando " + acao.name() + " ao nó " + vm.node() + "..."
            );
        }

        try {
            String upid = switch (acao) {
                case INICIAR -> proxmoxClient.iniciarVm(vm.node(), vm.vmid());
                case PARAR -> proxmoxClient.desligarVm(vm.node(), vm.vmid());
                case FORCAR_PARADA -> proxmoxClient.forcarParadaVm(vm.node(), vm.vmid());
                case REINICIAR -> proxmoxClient.reiniciarVm(vm.node(), vm.vmid());
            };

            TarefaStatus tarefa = proxmoxClient.aguardarTarefa(vm.node(), upid, 60);
            int duracao = (int) Math.max(0, Duration.between(inicio, Instant.now()).getSeconds());

            if (!tarefa.concluida() || !tarefa.sucesso()) {
                String detalhe = "Tarefa " + upid + " finalizou com status: " + tarefa.exitStatus();
                if (logId > 0) {
                    vmDAO.finalizarLog(logId, "FALHA", duracao, detalhe);
                }
                throw new IOException(detalhe);
            }

            if (vm.dbId() != null) {
                vmDAO.atualizarStatus(vm.dbId(), acao.getStatusFinalDb());
            }

            if (logId > 0) {
                vmDAO.finalizarLog(logId, "SUCESSO", duracao, "UPID: " + upid + " (" + tarefa.exitStatus() + ")");
                return acao.getAcaoLog() + " concluído em " + duracao + "s.";
            }

            return acao.getAcaoLog() + " concluído no Proxmox (VM sem registro local para log).";

        } catch (Exception ex) {
            int duracao = (int) Math.max(0, Duration.between(inicio, Instant.now()).getSeconds());
            if (logId > 0) {
                try {
                    vmDAO.finalizarLog(logId, "FALHA", duracao, ex.getMessage());
                } catch (SQLException ignored) {
                }
            }
            throw ex;
        }
    }

    public void abrirTerminalSsh(VmItem vm) throws IOException {
        if (vm.enderecoIp() == null || vm.enderecoIp().isBlank() || "—".equals(vm.enderecoIp())) {
            throw new IllegalStateException("Endereço IP não disponível para conexão SSH.");
        }

        String destino = vm.getUsuarioSsh() + "@" + vm.enderecoIp();
        String os = System.getProperty("os.name", "").toLowerCase();

        if (os.contains("win")) {
            new ProcessBuilder("cmd.exe", "/c", "start", "SSH - " + vm.nome(), "cmd.exe", "/k", "ssh " + destino).start();
        } else {
            new ProcessBuilder("x-terminal-emulator", "-e", "ssh", destino).start();
        }
    }

    private Map<Integer, String> buscarIpsEmParalelo(List<ProxmoxVm> vms) {
        Map<Integer, String> ips = new HashMap<>();
        List<ProxmoxVm> online = new ArrayList<>();
        for (ProxmoxVm vm : vms) {
            if (vm.isOnline()) {
                online.add(vm);
            }
        }
        if (online.isEmpty()) {
            return ips;
        }

        List<CompletableFuture<IpVm>> tarefas = new ArrayList<>();
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            for (ProxmoxVm vm : online) {
                CompletableFuture<IpVm> tarefa = CompletableFuture.supplyAsync(() -> {
                    Optional<String> ip = proxmoxClient.obterIpVm(vm.node(), vm.vmid());
                    return ip.map(valor -> new IpVm(vm.vmid(), valor)).orElse(null);
                }, executor);
                tarefas.add(tarefa);
            }

            for (CompletableFuture<IpVm> tarefa : tarefas) {
                IpVm resultado = tarefa.join();
                if (resultado != null) {
                    ips.put(resultado.vmid(), resultado.ip());
                }
            }
        } finally {
            executor.shutdown();
        }

        return ips;
    }

    private Map<Integer, VmDAO.VmMetadados> carregarMetadadosSeguro() {
        try {
            return vmDAO.carregarMetadadosPorVmid();
        } catch (SQLException e) {
            System.err.println("Aviso: falha ao carregar metadados locais das VMs: " + e.getMessage());
            return Map.of();
        }
    }

    private void atualizarIpSeguro(int vmDbId, String ip) {
        try {
            vmDAO.atualizarIp(vmDbId, ip);
        } catch (SQLException e) {
            System.err.println("Aviso: falha ao atualizar IP da VM id=" + vmDbId + ": " + e.getMessage());
        }
    }
}