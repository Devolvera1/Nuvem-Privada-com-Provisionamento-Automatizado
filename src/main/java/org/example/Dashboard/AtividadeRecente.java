package org.example.Dashboard;

public class AtividadeRecente {

    private final String evento;
    private final String vm;
    private final String usuario;
    private final String quando;
    private final String resultado;

    public AtividadeRecente(String evento, String vm, String usuario, String quando, String resultado) {
        this.evento = evento;
        this.vm = vm;
        this.usuario = usuario;
        this.quando = quando;
        this.resultado = resultado;
    }

    public String getEvento() { return evento; }
    public String getVm() { return vm; }
    public String getUsuario() { return usuario; }
    public String getQuando() { return quando; }
    public String getResultado() { return resultado; }
}