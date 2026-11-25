package com.valley.ubicate.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class CambioPuntualAulaDtos {
    private CambioPuntualAulaDtos() {}

    public record CambioRequest(Integer espacioId) {}

    //@HU-25 - respuesta compartida por cambio y cancelación: la fecha y el
    //horario son los de la clase (nunca se modifican) y el salón efectivo es
    //el que queda vigente para esa ocurrencia.
    public record CambioResponse(
            Integer eventoId,
            String tipoEvento,
            Integer franjaId,
            Integer grupoId,
            String asignatura,
            LocalDate fechaClase,
            int diaSemana,
            LocalTime horaInicio,
            LocalTime horaFin,
            Integer espacioHabitualId,
            String salonHabitual,
            Integer espacioEfectivoId,
            String salonEfectivo,
            boolean cambioPuntualActivo,
            String mensaje) {}

    //@HU-25 - próxima ocurrencia futura de cada franja del docente: es lo que
    //el móvil presenta para elegir la clase a cambiar.
    public record ProximaClase(
            Integer franjaId,
            Integer grupoId,
            String grupo,
            String asignatura,
            String asignaturaCodigo,
            LocalDate fechaClase,
            int diaSemana,
            LocalTime horaInicio,
            LocalTime horaFin,
            Integer espacioHabitualId,
            String salonHabitual,
            Integer espacioEfectivoId,
            String salonEfectivo,
            boolean cambioPuntualActivo) {}

    public record ProximasResponse(List<ProximaClase> contenido) {}
}
