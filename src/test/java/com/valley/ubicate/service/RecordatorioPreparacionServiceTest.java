package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.repository.ReservaRepository;

@ExtendWith(MockitoExtension.class)
class RecordatorioPreparacionServiceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);
    @Mock JdbcTemplate jdbc;
    @Mock ReservaRepository reservas;
    @Mock ReservaCorreoService correos;
    @Mock NotificacionReservaService notificaciones;
    @InjectMocks RecordatorioPreparacionService service;

    private Reserva reservation(int minutesUntilStart) {
        Reserva reserva = Reserva.builder().id(9).estado("CONFIRMADA")
                .inicio(NOW.plusMinutes(minutesUntilStart)).fin(NOW.plusMinutes(45)).build();
        when(reservas.findById(9)).thenReturn(Optional.of(reserva));
        return reserva;
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 5, 10})
    void preparesExactlyOneReminderInTheWindow(int minutesUntilStart) {
        Reserva reserva = reservation(minutesUntilStart);
        var mail = new ReservaCorreoService.ReservaCorreo(9, 5, 1, 1, "Aula", null,
                null, "Solicitante", "test@example.com", reserva.getInicio(), reserva.getFin(), null);
        when(correos.datosDe(reserva)).thenReturn(mail);

        assertThat(service.preparar(9, NOW)).isSameAs(mail);
        assertThat(reserva.getRecordatorioEnviadoEn()).isEqualTo(NOW);
        verify(notificaciones).crearParaSolicitante(9, NotificacionReservaService.RECORDATORIO);
        verify(reservas).saveAndFlush(reserva);

        assertThat(service.preparar(9, NOW)).isNull();
        verifyNoMoreInteractions(notificaciones);
    }

    @ParameterizedTest
    @ValueSource(ints = {-5, 0, 11})
    void ignoresPastStartedAndTooEarlyReservations(int minutesUntilStart) {
        Reserva reserva = reservation(minutesUntilStart);
        assertThat(service.preparar(9, NOW)).isNull();
        assertThat(reserva.getRecordatorioEnviadoEn()).isNull();
        verifyNoInteractions(correos, notificaciones);
        verify(reservas, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCELADA", "LIBERADA"})
    void ignoresInactiveReservations(String state) {
        reservation(5).setEstado(state);
        assertThat(service.preparar(9, NOW)).isNull();
        verifyNoInteractions(correos, notificaciones);
    }

    @Test void ignoresAnAlreadyProcessedReminder() {
        reservation(5).setRecordatorioEnviadoEn(NOW.minusMinutes(1));
        assertThat(service.preparar(9, NOW)).isNull();
        verifyNoInteractions(correos, notificaciones);
    }

    @Test void ignoresAReleasedReservationEvenIfStateIsStale() {
        reservation(5).setLiberadaEn(NOW.minusMinutes(1));
        assertThat(service.preparar(9, NOW)).isNull();
        verifyNoInteractions(correos, notificaciones);
    }

    @Test void ignoresMissingReservations() {
        when(reservas.findById(9)).thenReturn(Optional.empty());
        assertThat(service.preparar(9, NOW)).isNull();
        verifyNoInteractions(correos, notificaciones);
    }

    @Test void notificationFailureDoesNotMarkReminderAsProcessed() {
        Reserva reserva = reservation(5);
        doThrow(new IllegalStateException("Test failure")).when(notificaciones)
                .crearParaSolicitante(9, NotificacionReservaService.RECORDATORIO);
        assertThatThrownBy(() -> service.preparar(9, NOW)).isInstanceOf(IllegalStateException.class);
        assertThat(reserva.getRecordatorioEnviadoEn()).isNull();
        verify(reservas, never()).saveAndFlush(any());
    }
}
