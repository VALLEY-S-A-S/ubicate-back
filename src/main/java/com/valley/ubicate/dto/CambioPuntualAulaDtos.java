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

    //@feat/close-space-teacher - resultado de finalizar una clase en curso.
    public record FinalizarClaseResponse(
            Integer franjaId,
            java.time.LocalDate fechaClase,
            String salon,
            String mensaje) {}

    //@HU-25 - evento liviano para el correo posterior al commit. No viaja la
    //entidad porque la transaccion ya cerro sus relaciones perezosas.
    public record CambioAulaCorreoEvent(
            String correoDocente,
            String nombreDocente,
            CambioResponse cambio) {}

    //@HU-25 - formulario externo de Sala de sistemas. No crea reserva ni
    //cambia el horario: solo dispara el correo al responsable.
    public record SolicitudSalaSistemasRequest(
            String tipoSolicitud,
            Integer franjaId,
            Integer espacioId,
            java.time.LocalDate fecha,
            java.time.LocalTime horaInicio,
            java.time.LocalTime horaFin,
            String descripcion) {}
}
