package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.UUID;

import jakarta.mail.Multipart;
import jakarta.mail.Part;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ActivationMailSenderTest {
    CorreoTransport transport = mock(CorreoTransport.class);
    ActivationMailSender service = new ActivationMailSender(transport);
    ActivationDispatch dispatch = new ActivationDispatch(1, 2, UUID.randomUUID(), "test@correounivalle.edu.co",
            "<script>alert(1)</script>", "https://web/#/activar-cuenta?token=abc&lang=es");

    @Test
    void correoTieneTextoAlternativoHtmlEscapadoYEnlaceSinContrasenia() throws Exception {
        service.enviar(dispatch);

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(transport).enviar(captor.capture());
        CorreoMensaje mensaje = captor.getValue();

        assertThat(mensaje.destinatario()).isEqualTo(dispatch.correo());
        assertThat(mensaje.asunto()).contains("Activa tu cuenta");
        assertThat(mensaje.html()).contains("&lt;script&gt;", "&amp;lang=es", "24 horas")
                .doesNotContain("<script>");
        assertThat(mensaje.texto()).contains(dispatch.enlace(), "Define tu contraseña");
        assertThat(mensaje.incluirLogo()).isTrue();
        assertThat(mensaje.logoRecurso()).isEqualTo(CorreoUbicatePlantilla.LOGO_RECURSO);
        assertThat(mensaje.logoContentId()).isEqualTo(CorreoUbicatePlantilla.LOGO_CONTENT_ID);
    }

    @Test
    void noEnviaDentroDeTransaccion() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatThrownBy(() -> service.enviar(dispatch)).isInstanceOf(IllegalStateException.class);
        } finally {
            TransactionSynchronizationManager.clear();
        }
        verifyNoInteractions(transport);
    }

    static String contenido(Part part, String tipo) throws Exception {
        if (part.isMimeType(tipo)) return (String) part.getContent();
        if (part.getContent() instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                String text = contenido(multipart.getBodyPart(i), tipo);
                if (!text.isEmpty()) return text;
            }
        }
        return "";
    }
}
