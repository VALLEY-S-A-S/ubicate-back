package com.valley.ubicate.service;

import java.io.IOException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

public class MailtrapApiCorreoTransport implements CorreoTransport {

    private final String token;
    private final String url;
    private final String from;
    private final String fromName;
    private final RestClient restClient;

    public MailtrapApiCorreoTransport(String token, String url, String from, String fromName,
            RestClient restClient) {
        this.token = token;
        this.url = url;
        this.from = from;
        this.fromName = fromName;
        this.restClient = restClient;
    }

    @Override
    public void enviar(CorreoMensaje mensaje) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", Map.of("email", from, "name", fromName));
        body.put("to", List.of(Map.of("email", mensaje.destinatario())));
        //@HU-25 - copia al solicitante del formulario de Sala de sistemas
        if (mensaje.copia() != null && !mensaje.copia().isBlank()) {
            body.put("cc", List.of(Map.of("email", mensaje.copia())));
        }
        body.put("subject", mensaje.asunto());
        body.put("text", mensaje.texto());
        body.put("html", mensaje.html());
        if (mensaje.incluirLogo()) {
            body.put("attachments", List.of(logoAdjunto(mensaje)));
        }

        restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + token)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private Map<String, Object> logoAdjunto(CorreoMensaje mensaje) {
        try {
            byte[] bytes = new ClassPathResource(mensaje.logoRecurso()).getInputStream().readAllBytes();
            return Map.of(
                    "content", Base64.getEncoder().encodeToString(bytes),
                    "filename", mensaje.logoRecurso(),
                    "type", "image/png",
                    "disposition", "inline",
                    "content_id", mensaje.logoContentId());
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo cargar el encabezado del correo", e);
        }
    }
}
