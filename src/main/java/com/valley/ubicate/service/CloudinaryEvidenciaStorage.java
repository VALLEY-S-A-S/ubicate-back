package com.valley.ubicate.service;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.EvidenciaReporte;

@Component
// HU-33: almacena evidencias nuevas en Cloudinary y conserva lectura legado.
public class CloudinaryEvidenciaStorage {

    private static final String FORMATO_DEFECTO = "webp";

    private final CloudinaryEvidenciaClient cloudinary;
    private final ReporteEvidenciaStorage legado;

    public CloudinaryEvidenciaStorage(CloudinaryEvidenciaClient cloudinary, ReporteEvidenciaStorage legado) {
        this.cloudinary = cloudinary;
        this.legado = legado;
    }

    public StoredEvidence guardar(MultipartFile archivo) {
        ReporteEvidenciaStorage.ValidatedEvidence validada = legado.validar(archivo);
        CloudinaryEvidenciaClient.Subida subida = cloudinary.subir(validada.contenido());
        return new StoredEvidence(
                subida.publicId(),
                subida.formato(),
                subida.tipoArchivo(),
                subida.urlSegura());
    }

    public EvidenciaDescargable cargar(EvidenciaReporte evidencia) {
        if (!StringUtils.hasText(evidencia.getPublicId())) {
            if (!StringUtils.hasText(evidencia.getRutaArchivo())) {
                throw new RecursoNoEncontradoException("Evidencia no encontrada");
            }
            Resource recurso = legado.cargar(evidencia.getRutaArchivo());
            return new EvidenciaDescargable(recurso, evidencia.getTipoArchivo(), evidencia.getRutaArchivo());
        }

        String formato = StringUtils.hasText(evidencia.getFormato()) ? evidencia.getFormato() : FORMATO_DEFECTO;
        byte[] contenido = cloudinary.descargar(evidencia.getPublicId(), formato);
        String tipo = StringUtils.hasText(evidencia.getTipoArchivo())
                ? evidencia.getTipoArchivo()
                : "image/" + formato;
        return new EvidenciaDescargable(new ByteArrayResource(contenido), tipo, "evidencia." + formato);
    }

    public void eliminar(String publicId) {
        cloudinary.eliminar(publicId);
    }

    public record StoredEvidence(String publicId, String formato, String tipoArchivo, String urlSegura) {}
}
