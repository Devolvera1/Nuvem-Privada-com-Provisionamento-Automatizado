package org.example.VMs;

public record VmItem(
        int vmid,
        Integer dbId,
        String nome,
        String node,
        String statusApi,
        String statusExibicao,
        String categoriaFiltro,
        double cpuPercentual,
        int vcpus,
        double memoriaUsadaGb,
        int memoriaTotalGb,
        int discoTotalGb,
        String enderecoIp,
        String usuarioSo,
        String vlanNome,
        Integer vlanTag
) {
    public boolean isOnline() {
        return "EXECUCAO".equals(categoriaFiltro);
    }

    public boolean isParada() {
        return "DESLIGADA".equals(categoriaFiltro);
    }

    public boolean isProvisionando() {
        return "PROVISIONANDO".equals(categoriaFiltro);
    }

    public String getCpuFormatada() {
        if (isOnline()) {
            return String.format("%d vCPU · %.0f%%", vcpus, cpuPercentual);
        }
        return vcpus + " vCPU";
    }

    public String getMemoriaFormatada() {
        if (isOnline()) {
            return String.format("%.1f / %d GB", memoriaUsadaGb, memoriaTotalGb);
        }
        return memoriaTotalGb + " GB";
    }

    public String getArmazenamentoFormatado() {
        if (discoTotalGb >= 1024) {
            return String.format("%.1f TB", discoTotalGb / 1024.0);
        }
        return discoTotalGb + " GB";
    }

    public String getEnderecoFormatado() {
        return (enderecoIp == null || enderecoIp.isBlank()) ? "—" : enderecoIp;
    }

    public boolean isErro() {
        return "ERRO".equals(categoriaFiltro);
    }

    public String getUsuarioSsh() {
        return (usuarioSo == null || usuarioSo.isBlank()) ? "aluno" : usuarioSo;
    }
}