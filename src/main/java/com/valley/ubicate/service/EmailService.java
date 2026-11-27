package com.valley.ubicate.service;

import com.valley.ubicate.model.EnvioCorreo;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EnvioCorreoRepository;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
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

    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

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
            String htmlContent = buildHtmlContent(usuario.getNombre(),
                    usuario.getCorreoInstitucional(), enlace);
            correoTransport.enviar(CorreoUbicatePlantilla.mensaje(
                    usuario.getCorreoInstitucional(),
                    "Verifica tu cuenta en ubicate",
                    "Verifica tu cuenta en Ubícate Univalle: " + enlace,
                    htmlContent));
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

    public void sendPasswordChangedEmail(String nombre, String correo, LocalDateTime fecha) {
        if (correo == null || correo.isBlank()) {
            return;
        }
        try {
            String nombreSeguro = nombre == null ? "" : nombre;
            String fechaTexto = fecha == null
                    ? ""
                    : fecha.format(java.time.format.DateTimeFormatter.ofPattern(
                            "dd/MM/yyyy HH:mm", java.util.Locale.ROOT));
            Map<String, String> detalle = new LinkedHashMap<>();
            detalle.put("Correo", correo);
            detalle.put("Fecha del cambio", fechaTexto);
            String html = CorreoUbicatePlantilla.builder("Contraseña actualizada")
                    .saludo("Hola " + nombreSeguro + ",")
                    .introduccion("La contraseña de tu cuenta de Ubícate Univalle fue actualizada correctamente.")
                    .detalle("Estos son los datos del cambio:", "Información de la cuenta", "Seguridad", detalle)
                    .nota("Importante", "Si no realizaste este cambio, contacta de inmediato al administrador "
                            + "de Ubícate Univalle. No compartas tu contraseña con nadie.")
                    .boton("Ingresar a Ubícate", frontendUrl)
                    .render();
            String texto = "Hola " + nombreSeguro + ",\n\n"
                    + "La contraseña de tu cuenta de Ubícate Univalle fue actualizada correctamente.\n"
                    + "Correo: " + correo + "\n"
                    + "Fecha del cambio: " + fechaTexto + "\n\n"
                    + "Si no realizaste este cambio, contacta de inmediato al administrador.";
            correoTransport.enviar(CorreoUbicatePlantilla.mensaje(
                    correo, "Tu contraseña fue actualizada", texto, html));
        } catch (Exception e) {
            log.warn("Fallo al enviar correo de cambio de contraseña: {}", e.getClass().getSimpleName());
        }
    }

    private String buildHtmlContent(String nombre, String correo, String enlace) {
        Map<String, String> detalle = new LinkedHashMap<>();
        detalle.put("Correo", correo);
        detalle.put("Vigencia del enlace", "24 horas");
        return CorreoUbicatePlantilla.builder("Verifica tu cuenta")
                .saludo("Hola " + (nombre != null ? nombre : "") + ",")
                .introduccion("Gracias por registrarte en Ubícate Univalle. Para activar y verificar tu cuenta, confirma tu correo electrónico.")
                .detalle("Estos son los datos de tu cuenta:", "Información de la cuenta", "Verificación", detalle)
                .nota("Importante", "Este paso es necesario para garantizar la seguridad de tu cuenta y completar tu proceso de registro. "
                        + "El enlace expira en 24 horas. Si no solicitaste este registro, puedes ignorar este mensaje.")
                .boton("Verificar mi cuenta", enlace)
                .htmlExtra(CorreoUbicatePlantilla.enlaceAlternativo(enlace))
                .render();
    }
}
