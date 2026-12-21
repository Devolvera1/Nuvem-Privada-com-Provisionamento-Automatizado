package org.example.Proxmox;

public record ProxmoxNode(
        String nome,
        String status,
        double cpuUsoPercentual,
        int maxCpus,
        long memoriaUsadaBytes,
        long memoriaTotalBytes,
        long discoUsadoBytes,
        long discoTotalBytes,
        long uptimeSegundos
) {
    private static final double BYTES_POR_GB = 1024.0 * 1024.0 * 1024.0;

    public boolean isOnline() {
        return "online".equalsIgnoreCase(status);
    }

    public double getMemoriaUsadaGb() {
        return memoriaUsadaBytes / BYTES_POR_GB;
    }

    public int getMemoriaTotalGb() {
        return (int) Math.round(memoriaTotalBytes / BYTES_POR_GB);
    }

    public int getDiscoUsadoGb() {
        return (int) Math.round(discoUsadoBytes / BYTES_POR_GB);
    }

    public int getDiscoTotalGb() {
        return (int) Math.round(discoTotalBytes / BYTES_POR_GB);
    }
}