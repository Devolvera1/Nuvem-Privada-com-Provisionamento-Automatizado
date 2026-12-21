package org.example.Dashboard;

import org.example.Proxmox.ProxmoxApiClient;
import org.example.Proxmox.ProxmoxClusterSnapshot;

public class DashboardService {

    private final ProxmoxApiClient proxmoxClient;
    private final DashboardDAO dashboardDAO;

    public DashboardService() {
        this.proxmoxClient = new ProxmoxApiClient();
        this.dashboardDAO = new DashboardDAO();
    }

    public DashboardResumo obterResumoConsolidado() throws Exception {
        ProxmoxClusterSnapshot cluster = proxmoxClient.buscarRecursosCluster();

        DashboardResumo resumo = new DashboardResumo();
        resumo.setTotalVms(cluster.getTotalVms());
        resumo.setVmsAtivas(cluster.getVmsAtivas());
        resumo.setVmsDesligadas(cluster.getVmsDesligadas());

        resumo.setTotalNos(cluster.getTotalNos());
        resumo.setNosOnline(cluster.getNosOnline());

        double vcpusEmUsoReal = cluster.nodes().stream()
                .mapToDouble(n -> (n.cpuUsoPercentual() / 100.0) * n.maxCpus())
                .sum();
        int ramEmUsoRealGb = (int) Math.round(cluster.nodes().stream()
                .mapToDouble(n -> n.getMemoriaUsadaGb())
                .sum());

        resumo.setVcpusAlocadas((int) Math.round(vcpusEmUsoReal));
        resumo.setVcpusTotais(Math.max(cluster.getVcpusTotaisCluster(), 1));

        resumo.setRamAlocadaGb(ramEmUsoRealGb);
        resumo.setRamTotalGb(Math.max(cluster.getMemoriaTotalClusterGb(), 1));

        resumo.setRamAlocadaGb(cluster.getMemoriaAlocadaVmsGb());
        resumo.setRamTotalGb(Math.max(cluster.getMemoriaTotalClusterGb(), 1));

        resumo.setStorageAlocadoGb(cluster.getDiscoAlocadoVmsGb());
        resumo.setStorageTotalGb(Math.max(cluster.getDiscoTotalClusterGb(), 1));

        resumo.setVmsProvisionando(dashboardDAO.contarVmsProvisionando());
        resumo.setAtividades(dashboardDAO.carregarAtividadesRecentes());

        return resumo;
    }
}