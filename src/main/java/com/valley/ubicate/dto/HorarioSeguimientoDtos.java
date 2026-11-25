package com.valley.ubicate.dto;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;

import com.valley.ubicate.enums.EstadoSesionHorario;

//@esteban moreno
//dto de la pantalla "mis horarios": guardar la seleccion de grupos y
//consultar el horario propio del dia con el estado temporal de cada sesion
public final class HorarioSeguimientoDtos {
    private HorarioSeguimientoDtos() {}

    //@esteban moreno
    //lista completa de grupos que el estudiante quiere seguir en el periodo
    //vigente; no son cambios parciales, reemplaza la seleccion actual
    public record SeguimientoRequest(List<Integer> grupoIds) {}

    //@esteban moreno
    //seleccion persistida y su cantidad, para que el movil sincronice su estado
    public record SeguimientoResponse(List<Integer> grupoIds, int total) {}

    //@esteban moreno
    //una sesion del horario personal del dia consultado, con el estado
    //temporal calculado al momento de la peticion
    public record SesionMia(
            Integer grupoId,
            String grupo,
            String codigoGrupo,
            String asignatura,
            String asignaturaCodigo,
            String docente,
            int diaSemana,
            String diaNombre,
            LocalTime horaInicio,
            LocalTime horaFin,
            String franja,
            EstadoSesionHorario estado,
            String sede,
            String salon,
            String bloque,
            Integer piso,
            String modalidad,
            String periodo) {}

    //@esteban moreno
    //respuesta de GET /api/horarios/mios: las sesiones del dia mas la lista
    //de grupos que el estudiante sigue, para que el cliente marque o desmarque
    //el selector aunque un grupo no tenga sesion ese dia
    public record HorarioMiosResponse(
            int diaSemana,
            OffsetDateTime consultadoEn,
            String periodo,
            List<Integer> grupoIdsSeguimiento,
            List<SesionMia> contenido) {}
}
