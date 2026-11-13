package com.valley.ubicate.service;

import com.valley.ubicate.model.EnvioCorreo;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EnvioCorreoRepository;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class EmailService {

    private final CorreoTransport correoTransport;
    private final EnvioCorreoRepository envioCorreoRepository;

    @Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;

    @Value("${app.mail.from:noreply@ubicate.com}")
    private String mailFrom;

    @Value("${app.mail.logo-url:https://upload.wikimedia.org/wikipedia/commons/5/5f/Universidad_del_Valle.svg}")
    private String logoUrl;

    public EmailService(CorreoTransport correoTransport, EnvioCorreoRepository envioCorreoRepository) {
        this.correoTransport = correoTransport;
        this.envioCorreoRepository = envioCorreoRepository;
    }

    public void sendPreparedVerificationEmail(AccountService.LegacyDispatch dispatch) {
        Usuario usuario = dispatch.usuario();
        String token = dispatch.token();
        String enlace = appBaseUrl + "/api/auth/verify?token=" + token;
        EnvioCorreo envio = envioCorreoRepository.findById(dispatch.envioId()).orElseThrow();
        try {
            String htmlContent = buildHtmlContent(usuario.getNombre(), enlace);
            correoTransport.enviar(new CorreoMensaje(
                    usuario.getCorreoInstitucional(),
                    "Verifica tu cuenta en ubicate",
                    "Verifica tu cuenta en Ubícate Univalle: " + enlace,
                    htmlContent,
                    true));
            envio.setEstado("ENVIADO");
            envio.setEnviadoEn(LocalDateTime.now());
            envio.setError(null);
            envioCorreoRepository.save(envio);
        } catch (Exception e) {
            log.warn("Fallo de correo de verificación: {}", e.getClass().getSimpleName());
            envio.setEstado("FALLIDO");
            envio.setError(e.getClass().getSimpleName());
            envioCorreoRepository.save(envio);
        }
    }

    private String buildHtmlContent(String nombre, String enlace) {
        String enlaceSeguro = org.springframework.web.util.HtmlUtils.htmlEscape(enlace != null ? enlace : "#");
        String cuerpo = CorreoPlantilla.parrafo("Hola " + (nombre != null ? nombre : "") + ",")
                + CorreoPlantilla.parrafoHtml(
                        "Gracias por registrarte en <strong>Ubícate Univalle</strong>. Para activar y verificar tu cuenta, confirma tu correo electrónico.")
                + CorreoPlantilla.parrafo("Este paso es necesario para garantizar la seguridad de tu cuenta y completar tu proceso de registro.")
                + CorreoPlantilla.boton(enlace, "Verificar mi cuenta")
                + CorreoPlantilla.parrafo("Si el botón no funciona, copia y pega el siguiente enlace en tu navegador:")
                + CorreoPlantilla.parrafoHtml("<a href=\"" + enlaceSeguro
                        + "\" style=\"color:#C62828;text-decoration:underline;word-break:break-all;\">"
                        + enlaceSeguro + "</a>")
                + CorreoPlantilla.parrafo("El enlace expira en 24 horas. Si no solicitaste este registro, puedes ignorar este mensaje.");
        return CorreoPlantilla.documento("Verifica tu cuenta", cuerpo);
    }
}
