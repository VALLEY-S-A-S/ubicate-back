package com.valley.ubicate.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import jakarta.mail.internet.MimeMessage;

public class SmtpCorreoTransport implements CorreoTransport {

    private final JavaMailSender mailSender;
    private final String from;
    private final String fromName;
    private final long sendDelayMs;

    public SmtpCorreoTransport(JavaMailSender mailSender, String from, String fromName, long sendDelayMs) {
        this.mailSender = mailSender;
        this.from = from;
        this.fromName = fromName;
        this.sendDelayMs = Math.max(0, sendDelayMs);
    }

    @Override
    public synchronized void enviar(CorreoMensaje mensaje) throws Exception {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        if (fromName == null || fromName.isBlank()) {
            helper.setFrom(from);
        } else {
            helper.setFrom(from, fromName);
        }
        helper.setTo(mensaje.destinatario());
        //@HU-25 - copia al solicitante del formulario de Sala de sistemas
        if (mensaje.copia() != null && !mensaje.copia().isBlank()) {
            helper.setCc(mensaje.copia());
        }
        helper.setSubject(mensaje.asunto());
        helper.setText(mensaje.texto(), mensaje.html());
        if (mensaje.incluirLogo()) {
            helper.addInline(mensaje.logoContentId(), new ClassPathResource(mensaje.logoRecurso()));
        }
        mailSender.send(message);
        if (sendDelayMs > 0) {
            try {
                Thread.sleep(sendDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
