package com.valley.ubicate.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

import com.valley.ubicate.exception.SolicitudReservaInvalidaException;

// @juan david - validaciones compartidas de fecha y franja horaria.
final class HorarioReserva {

    private static final LocalTime APERTURA = LocalTime.of(7, 0);
    private static final LocalTime CIERRE = LocalTime.of(22, 0);

    private HorarioReserva() {
    }

    static void validarFranja(LocalTime horaInicio, LocalTime horaFin) {
        if (horaInicio == null || horaFin == null) {
            throw new SolicitudReservaInvalidaException("horaInicio",
                    "La hora de inicio y la hora de fin son obligatorias");
        }

        if (horaInicio.isBefore(APERTURA) || horaFin.isAfter(CIERRE)) {
            throw new SolicitudReservaInvalidaException("horaInicio",
                    "La reserva debe estar entre las 07:00 y las 22:00");
        }

        if (!horaFin.isAfter(horaInicio)) {
            throw new SolicitudReservaInvalidaException("horaFin",
                    "La hora de fin debe ser posterior a la hora de inicio");
        }

        // @juan david - una reserva no puede superar una hora de duracion
        if (Duration.between(horaInicio, horaFin).toMinutes() > 60) {
            throw new SolicitudReservaInvalidaException("horaFin",
                    "La reserva no puede superar 1 hora");
        }
    }

    static void validarFechaFutura(LocalDate fecha, LocalTime horaInicio) {
        validarFechaFutura(fecha, horaInicio, LocalDateTime.now());
    }

    static void validarFechaFutura(LocalDate fecha, LocalTime horaInicio, LocalDateTime ahora) {
        if (fecha == null || horaInicio == null) {
            throw new SolicitudReservaInvalidaException("fecha",
                    "La fecha y la hora de inicio son obligatorias");
        }

        LocalDateTime minimoInicio = ahora.plusMinutes(1).truncatedTo(ChronoUnit.MINUTES);
        if (LocalDateTime.of(fecha, horaInicio).isBefore(minimoInicio)) {
            throw new SolicitudReservaInvalidaException("fecha",
                    "No se pueden realizar reservas con fechas u horarios anteriores a la fecha actual");
        }
    }
}
