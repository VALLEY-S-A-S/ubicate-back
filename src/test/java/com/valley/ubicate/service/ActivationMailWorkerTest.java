package com.valley.ubicate.service;

import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;

class ActivationMailWorkerTest {
    ActivationQueueService queue = mock(ActivationQueueService.class);
    ActivationMailSender sender = mock(ActivationMailSender.class);
    ActivationMailWorker worker = new ActivationMailWorker(queue, sender);
    ActivationDispatch dispatch = new ActivationDispatch(2, 1, UUID.randomUUID(), "test@correounivalle.edu.co", "Test", "secreto");
    @Test void falloDeUnaTareaNoImpideLasSiguientes() throws Exception {
        when(queue.candidatos()).thenReturn(List.of(1,2));
        when(queue.preparar(1)).thenThrow(new IllegalStateException("No registrar contenido"));
        when(queue.preparar(2)).thenReturn(Optional.of(dispatch)); when(queue.puedeEnviar(dispatch)).thenReturn(true);
        worker.procesar(); verify(sender).enviar(dispatch); verify(queue).completar(dispatch, true);
    }
    @Test void cancelacionEntreReservaYEnvioNoLlamaSmtp() throws Exception {
        when(queue.candidatos()).thenReturn(List.of(2)); when(queue.preparar(2)).thenReturn(Optional.of(dispatch));
        worker.procesar(); verifyNoInteractions(sender); verify(queue, never()).completar(any(), anyBoolean());
    }
    @Test void falloSmtpSeRegistraSinFiltrarMensaje() throws Exception {
        when(queue.candidatos()).thenReturn(List.of(2)); when(queue.preparar(2)).thenReturn(Optional.of(dispatch));
        when(queue.puedeEnviar(dispatch)).thenReturn(true); doThrow(new MailSendException("token=secreto")).when(sender).enviar(dispatch);
        worker.procesar(); verify(queue).completar(dispatch, false);
    }
    @Test void falloAlGuardarExitoNoSeConfundeConFalloSmtp() throws Exception {
        when(queue.candidatos()).thenReturn(List.of(2)); when(queue.preparar(2)).thenReturn(Optional.of(dispatch));
        when(queue.puedeEnviar(dispatch)).thenReturn(true); doThrow(new IllegalStateException()).when(queue).completar(dispatch,true);
        worker.procesar(); verify(sender).enviar(dispatch); verify(queue, never()).completar(dispatch,false);
    }
}
