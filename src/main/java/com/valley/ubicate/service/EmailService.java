package com.valley.ubicate.service;

import com.valley.ubicate.model.EnvioCorreo;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EnvioCorreoRepository;
import jakarta.mail.internet.MimeMessage;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class EmailService {

    private final JavaMailSender mailSender;
    private final EnvioCorreoRepository envioCorreoRepository;

    @Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;

    @Value("${app.mail.from:noreply@ubicate.com}")
    private String mailFrom;

    @Value("${app.mail.logo-url:https://upload.wikimedia.org/wikipedia/commons/5/5f/Universidad_del_Valle.svg}")
    private String logoUrl;

    public EmailService(JavaMailSender mailSender, EnvioCorreoRepository envioCorreoRepository) {
        this.mailSender = mailSender;
        this.envioCorreoRepository = envioCorreoRepository;
    }

    public void sendVerificationEmail(Usuario usuario, String token) {
        String enlace = appBaseUrl + "/api/auth/verify?token=" + token;
        EnvioCorreo envio = EnvioCorreo.builder()
                .destinatario(usuario)
                .tipo("VERIFICACION")
                .estado("PENDIENTE")
                .fechaEnvio(LocalDateTime.now())
                .build();
        envioCorreoRepository.save(envio);

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(mailFrom);
            helper.setTo(usuario.getCorreoInstitucional());
            helper.setSubject("Verifica tu cuenta en ubicate");
            String htmlContent = buildHtmlContent(usuario.getNombre(), enlace);
            helper.setText(htmlContent, true);
            helper.addInline("logoUnivalle", new ClassPathResource("logo-univalle.png"));
            mailSender.send(message);
            envio.setEstado("ENVIADO");
            envio.setEnviadoEn(LocalDateTime.now());
            envio.setError(null);
            envioCorreoRepository.save(envio);
        } catch (Exception e) {
            log.warn("error al enviar correo de verificacion para {}: {}", usuario.getCorreoInstitucional(), e.getMessage());
            envio.setEstado("FALLIDO");
            envio.setError(e.getMessage());
            envioCorreoRepository.save(envio);
        }
    }

    private String buildHtmlContent(String nombre, String enlace) {
        String nombreSeguro = nombre != null ? nombre : "";
        String enlaceSeguro = enlace != null ? enlace : "#";
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html>");
        sb.append("<html lang=\"es\">");
        sb.append("<head>");
        sb.append("<meta charset=\"UTF-8\">");
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">");
        sb.append("<title>Verificación de cuenta - Ubícate Univalle</title>");
        sb.append("</head>");
        sb.append("<body style=\"margin:0;padding:0;background-color:#F4F6F9;font-family:Arial, Helvetica, sans-serif;\">");
        sb.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"background-color:#F4F6F9;\">");
        sb.append("<tr>");
        sb.append("<td align=\"center\" style=\"padding:24px 16px;\">");
        sb.append("<table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"max-width:600px;width:100%;background-color:#FFFFFF;border-radius:12px;box-shadow:0 4px 12px rgba(0,0,0,0.08);overflow:hidden;\">");
        sb.append("<tr>");
        sb.append("<td align=\"center\" style=\"background-color:#C62828;padding:24px 32px;\">");
        sb.append("<img src=\"cid:logoUnivalle\" alt=\"Logo Universidad del Valle\" width=\"100\" style=\"display:block;margin:0 auto 10px auto;border:0;outline:none;\">");
        sb.append("<h1 style=\"margin:16px 0 0 0;font-size:24px;line-height:32px;font-weight:bold;color:#FFFFFF;\">Ubícate Univalle</h1>");
        sb.append("</td>");
        sb.append("</tr>");
        sb.append("<tr>");
        sb.append("<td style=\"padding:32px;\">");
        sb.append("<p style=\"margin:0 0 16px 0;font-size:16px;line-height:24px;color:#1F2937;\">Hola ").append(nombreSeguro).append(",</p>");
        sb.append("<p style=\"margin:0 0 16px 0;font-size:16px;line-height:24px;color:#1F2937;\">Gracias por registrarte en <strong>Ubícate Univalle</strong>. Para activar y verificar tu cuenta, por favor confirma tu correo electrónico haciendo clic en el botón a continuación.</p>");
        sb.append("<p style=\"margin:0 0 24px 0;font-size:16px;line-height:24px;color:#1F2937;\">Este paso es necesario para garantizar la seguridad de tu cuenta y completar tu proceso de registro.</p>");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" align=\"center\">");
        sb.append("<tr>");
        sb.append("<td align=\"center\" style=\"background-color:#C62828;border-radius:8px;\">");
        sb.append("<a href=\"").append(enlaceSeguro).append("\" style=\"display:inline-block;padding:14px 32px;font-size:16px;line-height:24px;font-weight:bold;color:#FFFFFF;text-decoration:none;border-radius:8px;\">Verificar mi cuenta</a>");
        sb.append("</td>");
        sb.append("</tr>");
        sb.append("</table>");
        sb.append("<p style=\"margin:32px 0 0 0;font-size:14px;line-height:22px;color:#6B7280;\">Si el botón no funciona, copia y pega el siguiente enlace en tu navegador:</p>");
        sb.append("<p style=\"margin:8px 0 0 0;font-size:14px;line-height:22px;color:#C62828;word-break:break-all;\"><a href=\"").append(enlaceSeguro).append("\" style=\"color:#C62828;text-decoration:underline;\">").append(enlaceSeguro).append("</a></p>");
        sb.append("<p style=\"margin:24px 0 0 0;font-size:14px;line-height:22px;color:#6B7280;\">Si no solicitaste este registro, puedes ignorar este mensaje.</p>");
        sb.append("</td>");
        sb.append("</tr>");
        sb.append("<tr>");
        sb.append("<td align=\"center\" style=\"background-color:#F9FAFB;padding:24px 32px;border-top:1px solid #E5E7EB;\">");
        sb.append("<p style=\"margin:0 0 8px 0;font-size:13px;line-height:20px;color:#6B7280;\">El enlace expira en 24 horas.</p>");
        sb.append("<p style=\"margin:0;font-size:13px;line-height:20px;color:#6B7280;\">&copy; Universidad del Valle. Todos los derechos reservados.</p>");
        sb.append("</td>");
        sb.append("</tr>");
        sb.append("</table>");
        sb.append("</td>");
        sb.append("</tr>");
        sb.append("</table>");
        sb.append("</body>");
        sb.append("</html>");
        return sb.toString();
    }
}
