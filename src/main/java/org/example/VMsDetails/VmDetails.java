package org.example.VMsDetails;

import org.example.VMs.VmItem;

import java.util.List;

public record VmDetails(
        int vmid,
        Integer dbId,
        String nome,
        String node,
        String statusApi,
        String statusExibicao,
        String categoriaFiltro,
        long uptimeSegundos,
        String sistemaOperacional,
        String templateOrigem,
        String enderecoIp,
        String criadaEm,
        String usuarioInicial,
        String interfaceRede,
        String bridge,
        String ipComCidr,
        String gateway,
        String macAddress,
        String configuracaoRede,
        String vlanNome,
        Integer vlanTag,
        double cpuPercentual,
        int vcpus,
        double memoriaUsadaGb,
        double memoriaTotalGb,
        double discoUsadoGb,
        double discoTotalGb,
        boolean discoUsoDisponivel,
        List<VmAtividadeItem> historico
) {
    public record VmAtividadeItem(
            int id,
            String acao,
            String titulo,
            String subtitulo,
            String status,
            String usuario,
            String dataHora,
            String duracao,
            String detalhesLog
    ) {
    }

    public boolean isOnline() {
        return "EXECUCAO".equals(categoriaFiltro);
    }

    public boolean isParada() {
        return "DESLIGADA".equals(categoriaFiltro);
    }

    public boolean isProvisionando() {
        return "PROVISIONANDO".equals(categoriaFiltro);
    }

    public boolean isErro() {
        return "ERRO".equals(categoriaFiltro);
    }

    public String getUptimeFormatado() {
        if (!isOnline() || uptimeSegundos <= 0) {
            if (isProvisionando()) return "provisionando";
            if (isErro()) return "erro";
            return "desligada";
        }
        long dias = uptimeSegundos / 86400;
        long horas = (uptimeSegundos % 86400) / 3600;
        long minutos = (uptimeSegundos % 3600) / 60;

        if (dias > 0) {
            return "ativa há " + dias + " d " + horas + " h";
        }
        if (horas > 0) {
            return "ativa há " + horas + " h " + minutos + " min";
        }
        return "ativa há " + Math.max(minutos, 1) + " min";
    }

    public VmItem toVmItem() {
        return new VmItem(
                vmid,
                dbId,
                nome,
                node,
                statusApi,
                statusExibicao,
                categoriaFiltro,
                cpuPercentual,
                vcpus,
                memoriaUsadaGb,
                (int) Math.round(memoriaTotalGb),
                (int) Math.round(discoTotalGb),
                "—".equals(enderecoIp) ? null : enderecoIp,
                usuarioInicial,
                vlanNome,
                vlanTag
        );
    }
}