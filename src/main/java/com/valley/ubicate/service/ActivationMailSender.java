package com.valley.ubicate.service;

import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.util.HtmlUtils;

@Service
public class ActivationMailSender {
    private final JavaMailSender sender;
    private final String from;
    public ActivationMailSender(JavaMailSender sender, @Value("${app.mail.from:noreply@ubicate.com}") String from) {
        this.sender = sender; this.from = from;
    }
    public void enviar(ActivationDispatch dispatch) throws MessagingException {
        if (TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("SMTP debe ejecutarse fuera de una transacción");
        var message = sender.createMimeMessage();
        var helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(from); helper.setTo(dispatch.correo());
        helper.setSubject("Activa tu cuenta en Ubícate Univalle");
        String nombre = dispatch.nombre() == null ? "" : dispatch.nombre();
        String texto = "Hola " + nombre + ",\n\nTu cuenta de Ubícate Univalle está lista. "
                + "Define tu contraseña para activarla:\n" + dispatch.enlace()
                + "\n\nEl enlace vence en 24 horas y solo puede utilizarse una vez. "
                + "Si no reconoces esta cuenta, puedes ignorar este mensaje.";
        String html = """
                <!DOCTYPE html><html lang="es"><head><meta charset="UTF-8"></head><body>
                <h1>Ubícate Univalle</h1><p>Hola %s,</p>
                <p>Tu cuenta está lista. Define tu contraseña para activarla.</p>
                <p><a href="%s">Activar cuenta y definir contraseña</a></p>
                <p>El enlace vence en 24 horas y solo puede utilizarse una vez.</p>
                <p>Si no reconoces esta cuenta, puedes ignorar este mensaje.</p>
                </body></html>
                """.formatted(HtmlUtils.htmlEscape(nombre), HtmlUtils.htmlEscape(dispatch.enlace()));
        helper.setText(texto, html);
        sender.send(message);
    }
}
