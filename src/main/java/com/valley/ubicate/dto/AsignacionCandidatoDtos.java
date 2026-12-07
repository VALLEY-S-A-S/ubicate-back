package com.valley.ubicate.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

//candidatos del selector "Cambiar espacio": el horario oficial permite que
//dos clases compartan un espacio, asi que un salón puede ser LIBRE o
//SOLAPAMIENTO_ACADEMICO (seleccionable, pero nunca libre). Los bloqueos
//duros (reserva o cambio puntual) no llegan en la lista: no son elegibles.
public final class AsignacionCandidatoDtos {
    private AsignacionCandidatoDtos() {}

    public record ConflictoClase(
            Integer franjaId,
            String asignatura,
            String asignaturaCodigo,
            String grupo,
            String docente,
            Integer diaSemana,
            LocalTime horaInicio,
            LocalTime horaFin) {}

    public record CandidatoEspacio(
            Integer espacioId,
            String codigo,
            String nombre,
            String tipoEspacioNombre,
            String bloqueNombre,
            Integer pisoNumero,
            String estado,
            List<ConflictoClase> conflictos) {}

    public record Candidatos(
            Integer franjaId,
            LocalDate fecha,
            Integer diaSemana,
            LocalTime horaInicio,
            LocalTime horaFin,
            List<CandidatoEspacio> candidatos) {}
}
