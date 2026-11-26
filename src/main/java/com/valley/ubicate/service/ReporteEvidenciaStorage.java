package com.valley.ubicate.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.valley.ubicate.exception.RecursoNoEncontradoException;

@Component
// HU-33: guarda una unica imagen de evidencia por reporte en disco.
public class ReporteEvidenciaStorage {

    public static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Set<String> EXTENSIONES = Set.of("jpg", "jpeg", "png");
    private static final Set<String> TIPOS = Set.of("image/jpeg", "image/jpg", "image/png");

    private final Path directorio;

    public ReporteEvidenciaStorage(
            @Value("${app.reportes.evidencias-dir:uploads/reportes}") String directorio) {
        this.directorio = Path.of(directorio).toAbsolutePath().normalize();
    }

    public ValidatedEvidence validar(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new IllegalArgumentException("La imagen de evidencia esta vacia.");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("La imagen supera el tamano maximo de 5 MB.");
        }

        String extension = extension(archivo.getOriginalFilename());
        String tipo = archivo.getContentType() == null
                ? ""
                : archivo.getContentType().toLowerCase(Locale.ROOT);
        if (!EXTENSIONES.contains(extension) || !TIPOS.contains(tipo)) {
            throw new IllegalArgumentException("Solo se permiten imagenes JPG o PNG.");
        }

        try {
            byte[] contenido = archivo.getBytes();
            if (ImageIO.read(new ByteArrayInputStream(contenido)) == null) {
                throw new IllegalArgumentException("El archivo no contiene una imagen valida.");
            }
            return new ValidatedEvidence(contenido, extension, tipo);
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo leer la imagen de evidencia.");
        }
    }

    public StoredEvidence guardar(MultipartFile archivo) {
        ValidatedEvidence validada = validar(archivo);
        try {
            Files.createDirectories(directorio);
            String nombre = UUID.randomUUID() + "." + validada.extension();
            Files.write(directorio.resolve(nombre), validada.contenido());
            return new StoredEvidence(nombre, validada.tipoArchivo());
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo guardar la imagen de evidencia.");
        }
    }

    public Resource cargar(String nombreArchivo) {
        Path archivo = directorio.resolve(nombreArchivo).normalize();
        if (!archivo.startsWith(directorio) || !Files.isRegularFile(archivo)) {
            throw new RecursoNoEncontradoException("Evidencia no encontrada");
        }
        return new FileSystemResource(archivo);
    }

    public void eliminar(String nombreArchivo) {
        try {
            Path archivo = directorio.resolve(nombreArchivo).normalize();
            if (archivo.startsWith(directorio)) {
                Files.deleteIfExists(archivo);
            }
        } catch (IOException ignored) {
            // La limpieza no debe ocultar el error original de persistencia.
        }
    }

    private String extension(String nombreOriginal) {
        if (nombreOriginal == null || !nombreOriginal.contains(".")) {
            return "";
        }
        return nombreOriginal.substring(nombreOriginal.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    public record StoredEvidence(String nombreArchivo, String tipoArchivo) {}

    public record ValidatedEvidence(byte[] contenido, String extension, String tipoArchivo) {}
}
