package com.valley.ubicate.dto;

import java.util.List;

public final class UnidadImportacionDtos {

    private UnidadImportacionDtos() {}

    public record ErrorFila(int fila, String motivo) {}

    public record FilaUnidad(int fila, String codigo, String categoria, String elemento, String espacio,
                            String estado, String notas) {}

    public record UnidadImportada(String codigo, String elemento, String espacio) {}

    public record EstadoUnidad(String elemento, String espacio, boolean activo) {}

    public record UnidadActualizada(String codigo, EstadoUnidad antes, EstadoUnidad despues) {}

    public record Preview(List<UnidadImportada> aCrear, List<UnidadActualizada> aActualizar,
                          int sinCambios, List<ErrorFila> errores) {}

    public record ResultadoAplicar(int creadas, int actualizadas, List<ErrorFila> errores) {}

    public record Lectura(List<FilaUnidad> filas, List<ErrorFila> errores) {}
}
