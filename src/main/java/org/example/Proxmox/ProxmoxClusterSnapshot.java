package org.example.Proxmox;

import java.util.List;

public record ProxmoxClusterSnapshot(
        List<ProxmoxNode> nodes,
        List<ProxmoxVm> vms
) {
    public int getTotalNos() {
        return nodes.size();
    }

    public int getNosOnline() {
        return (int) nodes.stream().filter(ProxmoxNode::isOnline).count();
    }

    public int getTotalVms() {
        return vms.size();
    }

    public int getVmsAtivas() {
        return (int) vms.stream().filter(ProxmoxVm::isOnline).count();
    }

    public int getVmsDesligadas() {
        return (int) vms.stream().filter(ProxmoxVm::isParada).count();
    }

    public int getVcpusTotaisCluster() {
        return nodes.stream().mapToInt(ProxmoxNode::maxCpus).sum();
    }

    public int getVcpusAlocadasVms() {
        return vms.stream().mapToInt(ProxmoxVm::vcpus).sum();
    }

    public int getMemoriaTotalClusterGb() {
        return nodes.stream().mapToInt(ProxmoxNode::getMemoriaTotalGb).sum();
    }

    public int getMemoriaAlocadaVmsGb() {
        return vms.stream().mapToInt(ProxmoxVm::getMemoriaTotalGb).sum();
    }

    public int getDiscoTotalClusterGb() {
        return nodes.stream().mapToInt(ProxmoxNode::getDiscoTotalGb).sum();
    }

    public int getDiscoAlocadoVmsGb() {
        return vms.stream().mapToInt(ProxmoxVm::getDiscoTotalGb).sum();
    }
}