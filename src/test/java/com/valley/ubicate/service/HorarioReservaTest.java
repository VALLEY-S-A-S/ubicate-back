package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.valley.ubicate.exception.SolicitudReservaInvalidaException;

// @juan david - pruebas de limites de la franja horaria de reservas.
class HorarioReservaTest {

    @ParameterizedTest(name = "{0}-{1} valida={2}")
    @CsvSource({
            "07:00, 08:00, true",
            "07:00, 18:00, true",
            "12:15, 13:15, true",
            "12:01, 18:00, true",
            "19:00, 21:00, true",
            "19:30, 20:30, true",
            "12:15, 13:16, true",
            "17:00, 18:00, true",
            "18:00, 19:00, false",
            "17:00, 19:00, false",
            "18:30, 20:00, false",
            "19:00, 21:01, false",
            "12:15, 12:15, false",
            "13:00, 12:30, false",
            "06:59, 07:30, false",
            "21:30, 22:01, false"
    })
    void validarFranja_respetaJornadaDiurnaYNocturna(String inicio, String fin, boolean valida) {
        LocalTime horaInicio = LocalTime.parse(inicio);
        LocalTime horaFin = LocalTime.parse(fin);

        if (valida) {
            assertThatCode(() -> HorarioReserva.validarFranja(horaInicio, horaFin))
                    .doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> HorarioReserva.validarFranja(horaInicio, horaFin))
                    .isInstanceOf(SolicitudReservaInvalidaException.class);
        }
    }

    @Test
    void validarFechaFutura_permiteElSiguienteMinuto() {
        LocalDateTime ahora = LocalDateTime.of(2026, 11, 3, 17, 42, 30);

        assertThatCode(() -> HorarioReserva.validarFechaFutura(
                ahora.toLocalDate(), LocalTime.of(17, 43), ahora))
                .doesNotThrowAnyException();
    }

    @Test
    void validarFechaFutura_rechazaElMinutoActual() {
        LocalDateTime ahora = LocalDateTime.of(2026, 11, 3, 17, 42, 30);

        assertThatThrownBy(() -> HorarioReserva.validarFechaFutura(
                ahora.toLocalDate(), LocalTime.of(17, 42), ahora))
                .isInstanceOf(SolicitudReservaInvalidaException.class);
    }

    @Test
    void validarFechaFutura_rechazaElMinutoActualAunqueFaltenSegundos() {
        LocalDateTime ahora = LocalDateTime.of(2026, 11, 3, 17, 43, 59);

        assertThatThrownBy(() -> HorarioReserva.validarFechaFutura(
                ahora.toLocalDate(), LocalTime.of(17, 43), ahora))
                .isInstanceOf(SolicitudReservaInvalidaException.class);
    }

    @Test
    void validarFechaFutura_permiteElMinutoSiguienteCuandoElActualYaEmpezo() {
        LocalDateTime ahora = LocalDateTime.of(2026, 11, 3, 17, 43, 59);

        assertThatCode(() -> HorarioReserva.validarFechaFutura(
                ahora.toLocalDate(), LocalTime.of(17, 44), ahora))
                .doesNotThrowAnyException();
    }

    @Test
    void validarFechaFutura_rechazaUnaFechaAnterior() {
        LocalDateTime ahora = LocalDateTime.of(2026, 11, 3, 17, 42, 30);

        assertThatThrownBy(() -> HorarioReserva.validarFechaFutura(
                LocalDate.of(2026, 11, 2), LocalTime.of(12, 15), ahora))
                .isInstanceOf(SolicitudReservaInvalidaException.class);
    }
}
