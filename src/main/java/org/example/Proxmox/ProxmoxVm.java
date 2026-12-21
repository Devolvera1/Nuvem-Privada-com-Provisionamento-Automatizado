package org.example.Proxmox;

public record ProxmoxVm(
        int vmid,
        String nome,
        String node,
        String status,
        boolean template,
        double cpuUsoPercentual,
        int vcpus,
        long memoriaUsadaBytes,
        long memoriaTotalBytes,
        long discoTotalBytes,
        long uptimeSegundos
) {
    private static final double BYTES_POR_GB = 1024.0 * 1024.0 * 1024.0;

    public boolean isOnline() {
        return "running".equalsIgnoreCase(status);
    }

    public boolean isParada() {
        return "stopped".equalsIgnoreCase(status);
    }

    public int getMemoriaTotalGb() {
        return (int) Math.round(memoriaTotalBytes / BYTES_POR_GB);
    }

    public int getDiscoTotalGb() {
        return (int) Math.round(discoTotalBytes / BYTES_POR_GB);
    }
}