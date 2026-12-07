package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

class ReporteEvidenciaStorageTest {

    private final ReporteEvidenciaStorage storage = new ReporteEvidenciaStorage("target/test-evidences");

    @Test
    void aceptaPngRealConExtensionYFirmaCorrectas() throws Exception {
        var validada = storage.validar(archivo("foto.png", "image/png", imagen("png")));

        assertThat(validada.extension()).isEqualTo("png");
        assertThat(validada.tipoArchivo()).isEqualTo("image/png");
    }

    @Test
    void aceptaJpegRealConExtensionYFirmaCorrectas() throws Exception {
        var validada = storage.validar(archivo("foto.jpeg", "image/jpeg", imagen("jpg")));

        assertThat(validada.extension()).isEqualTo("jpg");
        assertThat(validada.tipoArchivo()).isEqualTo("image/jpeg");
    }

    @Test
    void rechazaArchivoFalsoAunqueTengaExtensionYContentTypeDeImagen() {
        assertThatThrownBy(() -> storage.validar(archivo("foto.png", "image/png",
                "<script>alert(1)</script>".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JPG o PNG");
    }

    @Test
    void rechazaFirmaQueNoCoincideConLaExtension() throws Exception {
        assertThatThrownBy(() -> storage.validar(archivo("foto.jpg", "image/jpeg", imagen("png"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JPG o PNG");
    }

    @Test
    void rechazaImagenQueSuperaElLimiteDeBytes() {
        MultipartFile archivo = mock(MultipartFile.class);
        when(archivo.isEmpty()).thenReturn(false);
        when(archivo.getSize()).thenReturn(ReporteEvidenciaStorage.MAX_BYTES + 1);

        assertThatThrownBy(() -> storage.validar(archivo))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("10 MB");
    }

    private MockMultipartFile archivo(String nombre, String tipo, byte[] contenido) {
        return new MockMultipartFile("evidencias", nombre, tipo, contenido);
    }

    private byte[] imagen(String formato) throws Exception {
        BufferedImage imagen = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
        var salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, formato, salida);
        return salida.toByteArray();
    }
}
