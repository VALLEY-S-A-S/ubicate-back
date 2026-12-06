package com.valley.ubicate.dto;

/** Metadatos públicos de una evidencia; el binario se descarga por endpoint autenticado. */
public record EvidenciaReporteResponse(Integer id, String tipoArchivo, String formato,
        boolean disponible) {}
