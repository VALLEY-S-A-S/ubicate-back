package com.valley.ubicate.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import com.valley.ubicate.exception.RecursoNoEncontradoException;

@Component
// HU-33: guarda evidencias de reportes en disco para el almacenamiento legado.
public class ReporteEvidenciaStorage {

    public static final long MAX_BYTES = 10L * 1024 * 1024;
    public static final int MAX_EVIDENCIAS = 3;
    public static final long MAX_TOTAL_BYTES = MAX_BYTES * MAX_EVIDENCIAS;

    private static final int MAX_DIMENSION = 12_000;
    private static final long MAX_PIXELES = 40_000_000L;
    private static final Set<String> EXTENSIONES = Set.of("jpg", "jpeg", "png");
    private static final Set<String> TIPOS = Set.of("image/jpeg", "image/jpg", "image/png");

    private final Path directorio;

    public ReporteEvidenciaStorage(
            @Value("${app.reportes.evidencias-dir:uploads/reportes}") String directorio) {
        this.directorio = Path.of(directorio).toAbsolutePath().normalize();
    }

    public ValidatedEvidence validar(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new IllegalArgumentException("La imagen de evidencia está vacía.");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("La imagen supera el tamaño máximo de 10 MB.");
        }

        String extension = extension(archivo.getOriginalFilename());
        String tipo = archivo.getContentType() == null
                ? ""
                : archivo.getContentType().toLowerCase(Locale.ROOT);
        if (!EXTENSIONES.contains(extension) || !TIPOS.contains(tipo)) {
            throw new IllegalArgumentException("Solo se permiten imágenes JPG o PNG.");
        }

        try {
            byte[] contenido = archivo.getBytes();
            String formato = detectarFormato(contenido);
            String extensionNormalizada = "jpeg".equals(extension) ? "jpg" : extension;
            if (formato == null
                    || !formato.equals(extensionNormalizada)
                    || !tipoCoincide(formato, tipo)) {
                throw new IllegalArgumentException("El archivo no contiene una imagen JPG o PNG válida.");
            }
            validarDimensiones(contenido);
            return new ValidatedEvidence(contenido, extensionNormalizada, tipo);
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

    private void validarDimensiones(byte[] contenido) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(contenido))) {
            if (input == null) {
                throw new IllegalArgumentException("El archivo no contiene una imagen válida.");
            }
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(input);
            if (!lectores.hasNext()) {
                throw new IllegalArgumentException("El archivo no contiene una imagen válida.");
            }
            ImageReader lector = lectores.next();
            try {
                lector.setInput(input, true, true);
                int ancho = lector.getWidth(0);
                int alto = lector.getHeight(0);
                if (ancho <= 0 || alto <= 0) {
                    throw new IllegalArgumentException("El archivo no contiene una imagen válida.");
                }
                if (ancho > MAX_DIMENSION || alto > MAX_DIMENSION
                        || (long) ancho * alto > MAX_PIXELES) {
                    throw new IllegalArgumentException("La imagen supera las dimensiones permitidas.");
                }
                BufferedImage imagen = lector.read(0);
                if (imagen == null) {
                    throw new IllegalArgumentException("El archivo no contiene una imagen válida.");
                }
            } finally {
                lector.dispose();
            }
        }
    }

    private String detectarFormato(byte[] contenido) {
        if (contenido.length >= 3
                && (contenido[0] & 0xFF) == 0xFF
                && (contenido[1] & 0xFF) == 0xD8
                && (contenido[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (contenido.length >= 8
                && (contenido[0] & 0xFF) == 0x89
                && contenido[1] == 0x50
                && contenido[2] == 0x4E
                && contenido[3] == 0x47
                && contenido[4] == 0x0D
                && contenido[5] == 0x0A
                && contenido[6] == 0x1A
                && contenido[7] == 0x0A) {
            return "png";
        }
        return null;
    }

    private boolean tipoCoincide(String formato, String tipo) {
        return "jpg".equals(formato)
                ? "image/jpeg".equals(tipo) || "image/jpg".equals(tipo)
                : "image/png".equals(tipo);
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
