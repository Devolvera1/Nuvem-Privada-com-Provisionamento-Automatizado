package org.example.Dashboard;

import java.util.ArrayList;
import java.util.List;

public class DashboardResumo {

    private int totalVms;
    private int vmsAtivas;
    private int vmsDesligadas;
    private int vmsProvisionando;

    private int nosOnline;
    private int totalNos;
    private int nosManutencao;

    private int vcpusAlocadas;
    private int vcpusTotais;

    private int ramAlocadaGb;
    private int ramTotalGb;

    private int storageAlocadoGb;
    private int storageTotalGb;

    private List<AtividadeRecente> atividades = new ArrayList<>();

    public int getTotalVms() { return totalVms; }
    public void setTotalVms(int totalVms) { this.totalVms = totalVms; }

    public int getVmsAtivas() { return vmsAtivas; }
    public void setVmsAtivas(int vmsAtivas) { this.vmsAtivas = vmsAtivas; }

    public int getVmsDesligadas() { return vmsDesligadas; }
    public void setVmsDesligadas(int vmsDesligadas) { this.vmsDesligadas = vmsDesligadas; }

    public int getVmsProvisionando() { return vmsProvisionando; }
    public void setVmsProvisionando(int vmsProvisionando) { this.vmsProvisionando = vmsProvisionando; }

    public int getNosOnline() { return nosOnline; }
    public void setNosOnline(int nosOnline) { this.nosOnline = nosOnline; }

    public int getTotalNos() { return totalNos; }
    public void setTotalNos(int totalNos) { this.totalNos = totalNos; }

    public int getNosManutencao() { return nosManutencao; }
    public void setNosManutencao(int nosManutencao) { this.nosManutencao = nosManutencao; }

    public int getVcpusAlocadas() { return vcpusAlocadas; }
    public void setVcpusAlocadas(int vcpusAlocadas) { this.vcpusAlocadas = vcpusAlocadas; }

    public int getVcpusTotais() { return vcpusTotais; }
    public void setVcpusTotais(int vcpusTotais) { this.vcpusTotais = vcpusTotais; }

    public int getRamAlocadaGb() { return ramAlocadaGb; }
    public void setRamAlocadaGb(int ramAlocadaGb) { this.ramAlocadaGb = ramAlocadaGb; }

    public int getRamTotalGb() { return ramTotalGb; }
    public void setRamTotalGb(int ramTotalGb) { this.ramTotalGb = ramTotalGb; }

    public int getStorageAlocadoGb() { return storageAlocadoGb; }
    public void setStorageAlocadoGb(int storageAlocadoGb) { this.storageAlocadoGb = storageAlocadoGb; }

    public int getStorageTotalGb() { return storageTotalGb; }
    public void setStorageTotalGb(int storageTotalGb) { this.storageTotalGb = storageTotalGb; }

    public List<AtividadeRecente> getAtividades() { return atividades; }
    public void setAtividades(List<AtividadeRecente> atividades) { this.atividades = atividades; }
}