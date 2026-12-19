package com.valley.ubicate.dto;

// Proyecciones de las consultas agregadas del historial. Los alias SQL de las
// consultas nativas coinciden con estos getters (los camelCase van entre
// comillas en el SQL para que PostgreSQL no los pase a minúsculas).
public final class HistorialProyecciones {
    private HistorialProyecciones() {}

    public interface ResumenReservas {
        Long getTotal();
        Long getCanceladas();
        Long getLiberadas();
        Double getHoras();
    }

    public interface ResumenReportes {
        Long getTotal();
        Long getPendientes();
        Long getCompletados();
    }

    public interface Conteo {
        String getEtiqueta();
        Long getTotal();
    }

    public interface PuntoMes {
        String getMes();
        Long getTotal();
    }

    public interface UsoEspacio {
        Integer getEspacioId();
        String getNombre();
        String getBloque();
        Long getTotal();
        Double getHoras();
    }

    public interface Reservante {
        String getNombre();
        String getRol();
        Long getTotal();
        Double getHoras();
    }

    public interface Completador {
        String getNombre();
        String getRol();
        Long getTotal();
    }

    public interface CompletadorAnomalia {
        String getNombre();
        String getAnomalia();
        Long getTotal();
    }

    public interface ElementoDano {
        String getEtiqueta();
        Long getTotal();
        String getEspacios();
        String getTipos();
    }
}
