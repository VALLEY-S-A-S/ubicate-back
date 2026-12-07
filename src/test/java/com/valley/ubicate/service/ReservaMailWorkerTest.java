package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.service.ReservaMailQueueService.ReservaMailDispatch;

class ReservaMailWorkerTest {

    private ReservaMailQueueService queue;
    private ReservaCorreoService correos;
    private ReservaMailWorker worker;
    private ReservaMailDispatch dispatch;
    private ReservaCorreoService.ReservaCorreo datos;

    @BeforeEach
    void setUp() {
        queue = mock(ReservaMailQueueService.class);
        correos = mock(ReservaCorreoService.class);
        worker = new ReservaMailWorker(queue, correos, 0L);
        dispatch = new ReservaMailDispatch(2, 9, 7, "admin@correounivalle.edu.co", UUID.randomUUID(), ReservaMailQueueService.TIPO);
        datos = datos();
    }

    @Test
    void falloDeUnaTareaNoImpideLasSiguientes() throws Exception {
        when(queue.candidatos()).thenReturn(List.of(1, 2));
        when(queue.preparar(1)).thenThrow(new IllegalStateException("x"));
        when(queue.preparar(2)).thenReturn(Optional.of(dispatch));
        when(queue.puedeEnviar(dispatch)).thenReturn(true);
        when(correos.datosDeReserva(9)).thenReturn(datos);

        worker.procesar();

        verify(correos).enviarOperativoEncolado(eq(datos), eq("admin@correounivalle.edu.co"));
        verify(queue).completar(dispatch, true);
    }

    @Test
    void usaMensajeDeCancelacionSegunTipoDeTarea() throws Exception {
        var cancelacion = new ReservaMailDispatch(2, 9, 7, "admin@correounivalle.edu.co",
                UUID.randomUUID(), ReservaMailQueueService.TIPO_CANCELACION);
        when(queue.candidatos()).thenReturn(List.of(2));
        when(queue.preparar(2)).thenReturn(Optional.of(cancelacion));
        when(queue.puedeEnviar(cancelacion)).thenReturn(true);
        when(correos.datosDeReserva(9)).thenReturn(datos);

        worker.procesar();

        verify(correos).enviarCancelacionEncolada(datos, "admin@correounivalle.edu.co");
        verify(queue).completar(cancelacion, true);
    }

    @Test
    void falloSmtpProgramaReintento() throws Exception {
        when(queue.candidatos()).thenReturn(List.of(2));
        when(queue.preparar(2)).thenReturn(Optional.of(dispatch));
        when(queue.puedeEnviar(dispatch)).thenReturn(true);
        when(correos.datosDeReserva(9)).thenReturn(datos);
        doThrow(new RuntimeException("smtp")).when(correos).enviarOperativoEncolado(eq(datos), any());

        worker.procesar();

        verify(queue).completar(dispatch, false);
    }

    @Test
    void falloAlPrepararDatosMarcaReintentoSinLlamarSmtp() throws Exception {
        when(queue.candidatos()).thenReturn(List.of(2));
        when(queue.preparar(2)).thenReturn(Optional.of(dispatch));
        when(queue.puedeEnviar(dispatch)).thenReturn(true);
        when(correos.datosDeReserva(9)).thenThrow(new RecursoNoEncontradoException("Reserva no encontrada"));

        worker.procesar();

        verify(correos, never()).enviarOperativoEncolado(any(), any());
        verify(queue).completar(dispatch, false);
    }

    @Test
    void puedeEnviarFalseNoEnvia() {
        when(queue.candidatos()).thenReturn(List.of(2));
        when(queue.preparar(2)).thenReturn(Optional.of(dispatch));
        when(queue.puedeEnviar(dispatch)).thenReturn(false);

        worker.procesar();

        verifyNoInteractions(correos);
        verify(queue, never()).completar(any(), anyBoolean());
    }

    @Test
    void respetaIntervaloEntreEnvios() throws Exception {
        var otroDispatch = new ReservaMailDispatch(3, 10, 8, "logistica@correounivalle.edu.co", UUID.randomUUID(), ReservaMailQueueService.TIPO);
        when(queue.candidatos()).thenReturn(List.of(2, 3));
        when(queue.preparar(2)).thenReturn(Optional.of(dispatch));
        when(queue.preparar(3)).thenReturn(Optional.of(otroDispatch));
        when(queue.puedeEnviar(dispatch)).thenReturn(true);
        when(queue.puedeEnviar(otroDispatch)).thenReturn(true);
        when(correos.datosDeReserva(9)).thenReturn(datos);
        when(correos.datosDeReserva(10)).thenReturn(datos);

        ReservaMailWorker conEspera = new ReservaMailWorker(queue, correos, 100L);
        long inicio = System.nanoTime();
        conEspera.procesar();
        long ms = (System.nanoTime() - inicio) / 1_000_000;

        verify(correos, times(2)).enviarOperativoEncolado(any(ReservaCorreoService.ReservaCorreo.class), any());
        assertThat(ms).isGreaterThanOrEqualTo(90);
    }

    private ReservaCorreoService.ReservaCorreo datos() {
        return new ReservaCorreoService.ReservaCorreo(
                9, 1, 3, 1, "Aula 102", "Bloque A", 1, "Estudiante", "est@correounivalle.edu.co",
                LocalDateTime.now(), LocalDateTime.now().plusHours(1), "Clase");
    }
}

