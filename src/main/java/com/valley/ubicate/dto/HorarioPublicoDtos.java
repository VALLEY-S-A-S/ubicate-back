package com.valley.ubicate.dto;

import java.time.LocalTime;
import java.util.List;

public final class HorarioPublicoDtos {
    private HorarioPublicoDtos() {}

    //una clase del horario general: no depende de la sesión ni de la matrícula
    //de quien consulta. Los datos de ubicación son nulos cuando la clase todavía
    //no tiene salón asignado.
    public record Clase(
            int diaSemana,
            String diaNombre,
            LocalTime horaInicio,
            LocalTime horaFin,
            String franja,
            String asignatura,
            String asignaturaCodigo,
            Integer grupoId,
            String grupo,
            String codigoGrupo,
            String docente,
            String sede,
            String salon,
            String bloque,
            Integer piso,
            String modalidad,
            String periodo) {}

    public record Respuesta(
            List<Clase> contenido,
            int page,
            int size,
            long total,
            int totalPaginas,
            String mensaje) {}
}
