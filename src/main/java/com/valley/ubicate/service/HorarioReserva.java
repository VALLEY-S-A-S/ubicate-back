package com.valley.ubicate.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

import com.valley.ubicate.exception.SolicitudReservaInvalidaException;

// @juan david - validaciones compartidas de fecha y franja horaria.
final class HorarioReserva {

    private static final LocalTime DIURNO_INICIO = LocalTime.of(7, 0);
    private static final LocalTime DIURNO_FIN = LocalTime.of(18, 0);
    private static final LocalTime NOCTURNO_INICIO = LocalTime.of(19, 0);
    private static final LocalTime NOCTURNO_FIN = LocalTime.of(21, 0);

    private HorarioReserva() {
    }

    static void validarFranja(LocalTime horaInicio, LocalTime horaFin) {
        if (horaInicio == null || horaFin == null) {
            throw new SolicitudReservaInvalidaException("horaInicio",
                    "La hora de inicio y la hora de fin son obligatorias");
        }

        if (!horaFin.isAfter(horaInicio)) {
            throw new SolicitudReservaInvalidaException("horaFin",
                    "La hora de fin debe ser posterior a la hora de inicio");
        }

        boolean diurno = !horaInicio.isBefore(DIURNO_INICIO) && !horaFin.isAfter(DIURNO_FIN);
        boolean nocturno = !horaInicio.isBefore(NOCTURNO_INICIO) && !horaFin.isAfter(NOCTURNO_FIN);
        if (!diurno && !nocturno) {
            throw new SolicitudReservaInvalidaException("horaInicio",
                    "La reserva debe estar entre 07:00 y 18:00 o entre 19:00 y 21:00");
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
