package com.valley.ubicate.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;

@Component
// HU-33: sube las evidencias nuevas a Cloudinary y las entrega al backend.
public class SdkCloudinaryEvidenciaClient implements CloudinaryEvidenciaClient {

    private static final Logger log = LoggerFactory.getLogger(SdkCloudinaryEvidenciaClient.class);
    private static final String RESOURCE_TYPE = "image";
    private static final String DELIVERY_TYPE = "authenticated";
    private static final String FORMATO = "webp";

    private final Cloudinary cloudinary;
    private final String folder;
    private final HttpClient httpClient;

    public SdkCloudinaryEvidenciaClient(
            @Value("${app.cloudinary.url:}") String url,
            @Value("${app.cloudinary.folder:ubicate/reportes}") String folder,
            Environment environment) {
        this.folder = folder;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        if (!StringUtils.hasText(url)) {
            this.cloudinary = null;
            boolean produccion = Arrays.stream(environment.getActiveProfiles())
                    .map(perfil -> perfil.toLowerCase(Locale.ROOT))
                    .anyMatch(perfil -> perfil.equals("prod") || perfil.equals("production"));
            if (produccion) {
                throw new IllegalStateException("CLOUDINARY_URL es obligatoria en produccion.");
            }
            return;
        }
        this.cloudinary = new Cloudinary(url);
    }

    @Override
    public Subida subir(byte[] contenido) {
        Cloudinary cliente = requerir();
        try {
            Map<?, ?> resultado = cliente.uploader().upload(contenido, ObjectUtils.asMap(
                    "folder", folder,
                    "resource_type", RESOURCE_TYPE,
                    "type", DELIVERY_TYPE,
                    "format", FORMATO,
                    "quality", "auto",
                    "overwrite", false,
                    "use_filename", false,
                    "unique_filename", true));

            String publicId = texto(resultado.get("public_id"));
            String formato = texto(resultado.get("format"));
            if (!StringUtils.hasText(publicId)) {
                throw new IllegalStateException("Cloudinary no devolvio el identificador de la evidencia.");
            }
            String formatoFinal = StringUtils.hasText(formato) ? formato.toLowerCase(Locale.ROOT) : FORMATO;
            return new Subida(
                    publicId,
                    formatoFinal,
                    "image/" + formatoFinal,
                    texto(resultado.get("secure_url")));
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo subir la evidencia a Cloudinary.", e);
        }
    }

    @Override
    public byte[] descargar(String publicId, String formato) {
        Cloudinary cliente = requerir();
        try {
            String formatoDescarga = StringUtils.hasText(formato) ? formato : FORMATO;
            String url = cliente.privateDownload(publicId, formatoDescarga, ObjectUtils.asMap(
                    "resource_type", RESOURCE_TYPE,
                    "type", DELIVERY_TYPE));
            HttpRequest solicitud = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .GET()
                    .build();
            HttpResponse<byte[]> respuesta = httpClient.send(solicitud, HttpResponse.BodyHandlers.ofByteArray());
            if (respuesta.statusCode() < 200 || respuesta.statusCode() >= 300) {
                throw new IllegalStateException(
                        "Cloudinary respondio con estado " + respuesta.statusCode() + " al descargar la evidencia.");
            }
            return respuesta.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpio la descarga de la evidencia.", e);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo descargar la evidencia desde Cloudinary.", e);
        }
    }

    @Override
    public boolean eliminar(String publicId) {
        if (!StringUtils.hasText(publicId)) {
            return false;
        }
        try {
            Map<?, ?> resultado = requerir().uploader().destroy(publicId, ObjectUtils.asMap(
                    "resource_type", RESOURCE_TYPE,
                    "type", DELIVERY_TYPE,
                    "invalidate", true));
            if (resultado == null || resultado.containsKey("error")) {
                log.warn("Cloudinary no confirmo el borrado de la evidencia {}: {}",
                        publicId, resultado);
                return false;
            }
            String result = texto(resultado.get("result"));
            if ("ok".equalsIgnoreCase(result) || "not found".equalsIgnoreCase(result)) {
                return true;
            }
            log.warn("Cloudinary respondio '{}' al borrar la evidencia {}.", result, publicId);
            return false;
        } catch (Exception e) {
            log.warn("No se pudo eliminar la evidencia {} de Cloudinary.", publicId, e);
            return false;
        }
    }

    private Cloudinary requerir() {
        if (cloudinary == null) {
            throw new IllegalStateException("Cloudinary no esta configurado. Define CLOUDINARY_URL.");
        }
        return cloudinary;
    }

    private String texto(Object valor) {
        return valor == null ? "" : valor.toString();
    }
}
