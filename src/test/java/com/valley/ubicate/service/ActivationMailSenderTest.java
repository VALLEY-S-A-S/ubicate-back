package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import jakarta.mail.*;
import jakarta.mail.internet.MimeMessage;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ActivationMailSenderTest {
    JavaMailSender smtp = mock(JavaMailSender.class);
    ActivationMailSender service = new ActivationMailSender(smtp, "noreply@ubicate.test");
    ActivationDispatch dispatch = new ActivationDispatch(1, 2, UUID.randomUUID(), "test@correounivalle.edu.co",
            "<script>alert(1)</script>", "https://web/#/activar-cuenta?token=abc&lang=es");
    @Test void correoTieneTextoAlternativoHtmlEscapadoYEnlaceSinContrasenia() throws Exception {
        var message = new MimeMessage(Session.getInstance(new Properties()));
        when(smtp.createMimeMessage()).thenReturn(message);
        service.enviar(dispatch); message.saveChanges();
        assertThat(message.getSubject()).contains("Activa tu cuenta");
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo(dispatch.correo());
        String html = contenido(message, "text/html");
        assertThat(html).contains("&lt;script&gt;", "&amp;lang=es", "24 horas").doesNotContain("<script>");
        String text = contenido(message, "text/plain");
        assertThat(text).contains(dispatch.enlace(), "Define tu contraseña");
        verify(smtp).send(message);
    }
    @Test void noEnviaDentroDeTransaccion() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try { assertThatThrownBy(() -> service.enviar(dispatch)).isInstanceOf(IllegalStateException.class); }
        finally { TransactionSynchronizationManager.clear(); }
        verifyNoInteractions(smtp);
    }
    static String contenido(Part part, String tipo) throws Exception {
        if (part.isMimeType(tipo)) return (String) part.getContent();
        if (part.getContent() instanceof Multipart multipart) {
            for (int i=0; i<multipart.getCount(); i++) {
                String text = contenido(multipart.getBodyPart(i), tipo);
                if (!text.isEmpty()) return text;
            }
        }
        return "";
    }
}
