package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import com.valley.ubicate.model.EvidenciaReporte;

@ExtendWith(MockitoExtension.class)
class CloudinaryEvidenciaStorageTest {

    @Mock private CloudinaryEvidenciaClient cloudinary;
    @Mock private ReporteEvidenciaStorage legado;
    @InjectMocks private CloudinaryEvidenciaStorage storage;

    @Test
    void guardaEnCloudinaryDespuesDeValidarLaImagen() {
        byte[] contenido = {1, 2, 3};
        MultipartFile archivo = new MockMultipartFile("evidencia", "foto.jpg", "image/jpeg", contenido);
        when(legado.validar(archivo))
                .thenReturn(new ReporteEvidenciaStorage.ValidatedEvidence(contenido, "jpg", "image/jpeg"));
        when(cloudinary.subir(contenido))
                .thenReturn(new CloudinaryEvidenciaClient.Subida(
                        "ubicate/reportes/evidencia", "webp", "image/webp", "https://res.cloudinary.com/evidencia.webp"));

        CloudinaryEvidenciaStorage.StoredEvidence guardada = storage.guardar(archivo);

        assertThat(guardada.publicId()).isEqualTo("ubicate/reportes/evidencia");
        assertThat(guardada.formato()).isEqualTo("webp");
        assertThat(guardada.tipoArchivo()).isEqualTo("image/webp");
        assertThat(guardada.urlSegura()).isEqualTo("https://res.cloudinary.com/evidencia.webp");
    }

    @Test
    void cargaUnaEvidenciaNuevaDesdeCloudinary() throws Exception {
        byte[] contenido = {9, 8, 7};
        EvidenciaReporte evidencia = EvidenciaReporte.builder()
                .publicId("ubicate/reportes/evidencia")
                .formato("webp")
                .tipoArchivo("image/webp")
                .build();
        when(cloudinary.descargar("ubicate/reportes/evidencia", "webp")).thenReturn(contenido);

        EvidenciaDescargable descargable = storage.cargar(evidencia);

        assertThat(descargable.tipoArchivo()).isEqualTo("image/webp");
        assertThat(descargable.nombreArchivo()).isEqualTo("evidencia.webp");
        assertThat(descargable.recurso().getContentAsByteArray()).isEqualTo(contenido);
    }

    @Test
    void cargaUnaEvidenciaAntiguaDesdeDisco() throws Exception {
        byte[] contenido = {4, 5, 6};
        EvidenciaReporte evidencia = EvidenciaReporte.builder()
                .rutaArchivo("antigua.jpg")
                .tipoArchivo("image/jpeg")
                .build();
        when(legado.cargar("antigua.jpg")).thenReturn(new ByteArrayResource(contenido));

        EvidenciaDescargable descargable = storage.cargar(evidencia);

        assertThat(descargable.tipoArchivo()).isEqualTo("image/jpeg");
        assertThat(descargable.nombreArchivo()).isEqualTo("antigua.jpg");
        assertThat(descargable.recurso().getContentAsByteArray()).isEqualTo(contenido);
    }

    @Test
    void eliminaElRecursoRemoto() {
        storage.eliminar("ubicate/reportes/evidencia");

        verify(cloudinary).eliminar("ubicate/reportes/evidencia");
    }
}
