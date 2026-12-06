package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.model.EvidenciaReporte;
import com.valley.ubicate.repository.EvidenciaReporteRepository;

@ExtendWith(MockitoExtension.class)
class EvidenciaExpiracionServiceTest {

    @Mock private EvidenciaReporteRepository evidenciaRepository;
    @Mock private CloudinaryEvidenciaStorage evidenciaStorage;
    @InjectMocks private EvidenciaExpiracionService servicio;

    @Test
    void borraLaImagenDeCloudinaryYMarcaLaFilaComoExpirada() {
        when(evidenciaRepository.findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                any(LocalDateTime.class), eq(0)))
                .thenReturn(List.of(evidencia(1, "ubicate/reportes/una")));
        when(evidenciaStorage.eliminar("ubicate/reportes/una")).thenReturn(true);
        when(evidenciaRepository.marcarExpirada(eq(1), any(LocalDateTime.class))).thenReturn(1);

        EvidenciaExpiracionService.Resumen resumen = servicio.limpiar();

        assertThat(resumen.revisadas()).isEqualTo(1);
        assertThat(resumen.expiradas()).isEqualTo(1);
        assertThat(resumen.fallidas()).isZero();
        verify(evidenciaStorage).eliminar("ubicate/reportes/una");
        verify(evidenciaRepository).marcarExpirada(eq(1), any(LocalDateTime.class));
    }

    @Test
    void noMarcaLaFilaCuandoCloudinaryNoConfirmaElBorrado() {
        when(evidenciaRepository.findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                any(LocalDateTime.class), eq(0)))
                .thenReturn(List.of(evidencia(2, "ubicate/reportes/dos")));
        when(evidenciaStorage.eliminar("ubicate/reportes/dos")).thenReturn(false);

        EvidenciaExpiracionService.Resumen resumen = servicio.limpiar();

        assertThat(resumen.expiradas()).isZero();
        assertThat(resumen.fallidas()).isEqualTo(1);
        verify(evidenciaRepository, never()).marcarExpirada(anyInt(), any());
    }

    @Test
    void unFalloNoDetieneElRestoDelLote() {
        when(evidenciaRepository.findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                any(LocalDateTime.class), eq(0)))
                .thenReturn(List.of(
                        evidencia(1, "ubicate/reportes/mala"),
                        evidencia(2, "ubicate/reportes/buena")));
        when(evidenciaStorage.eliminar("ubicate/reportes/mala")).thenReturn(false);
        when(evidenciaStorage.eliminar("ubicate/reportes/buena")).thenReturn(true);
        when(evidenciaRepository.marcarExpirada(eq(2), any(LocalDateTime.class))).thenReturn(1);

        EvidenciaExpiracionService.Resumen resumen = servicio.limpiar();

        assertThat(resumen.revisadas()).isEqualTo(2);
        assertThat(resumen.expiradas()).isEqualTo(1);
        assertThat(resumen.fallidas()).isEqualTo(1);
        verify(evidenciaRepository).marcarExpirada(eq(2), any(LocalDateTime.class));
        verify(evidenciaRepository, never()).marcarExpirada(eq(1), any());
    }

    @Test
    void unaExcepcionDeCloudinaryNoDetieneElRestoDelLote() {
        when(evidenciaRepository.findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                any(LocalDateTime.class), eq(0)))
                .thenReturn(List.of(
                        evidencia(1, "ubicate/reportes/explota"),
                        evidencia(2, "ubicate/reportes/sana")));
        when(evidenciaStorage.eliminar("ubicate/reportes/explota"))
                .thenThrow(new IllegalStateException("Cloudinary no esta configurado."));
        when(evidenciaStorage.eliminar("ubicate/reportes/sana")).thenReturn(true);
        when(evidenciaRepository.marcarExpirada(eq(2), any(LocalDateTime.class))).thenReturn(1);

        EvidenciaExpiracionService.Resumen resumen = servicio.limpiar();

        assertThat(resumen.expiradas()).isEqualTo(1);
        assertThat(resumen.fallidas()).isEqualTo(1);
    }

    @Test
    void unaFilaSinPublicIdNoSeEnviaACloudinary() {
        when(evidenciaRepository.findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                any(LocalDateTime.class), eq(0)))
                .thenReturn(List.of(evidencia(3, "  ")));

        EvidenciaExpiracionService.Resumen resumen = servicio.limpiar();

        assertThat(resumen.fallidas()).isEqualTo(1);
        assertThat(resumen.expiradas()).isZero();
        verify(evidenciaStorage, never()).eliminar(anyString());
        verify(evidenciaRepository, never()).marcarExpirada(anyInt(), any());
    }

    @Test
    void avanzaElCursorHastaAgotarLasEvidenciasVencidas() {
        List<EvidenciaReporte> primero = IntStream.rangeClosed(1, EvidenciaExpiracionService.LOTE)
                .mapToObj(id -> evidencia(id, "ubicate/reportes/" + id))
                .toList();
        when(evidenciaRepository.findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                any(LocalDateTime.class), eq(0)))
                .thenReturn(primero);
        when(evidenciaRepository.findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                any(LocalDateTime.class), eq(EvidenciaExpiracionService.LOTE)))
                .thenReturn(List.of());
        when(evidenciaStorage.eliminar(anyString())).thenReturn(true);
        when(evidenciaRepository.marcarExpirada(anyInt(), any(LocalDateTime.class))).thenReturn(1);

        EvidenciaExpiracionService.Resumen resumen = servicio.limpiar();

        assertThat(resumen.revisadas()).isEqualTo(EvidenciaExpiracionService.LOTE);
        assertThat(resumen.expiradas()).isEqualTo(EvidenciaExpiracionService.LOTE);
        assertThat(resumen.fallidas()).isZero();
        verify(evidenciaRepository, times(2))
                .findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                        any(LocalDateTime.class), anyInt());
    }

    @Test
    void noHaceNadaCuandoNoHayEvidenciasVencidas() {
        when(evidenciaRepository.findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                any(LocalDateTime.class), eq(0)))
                .thenReturn(List.of());

        EvidenciaExpiracionService.Resumen resumen = servicio.limpiar();

        assertThat(resumen.revisadas()).isZero();
        assertThat(resumen.expiradas()).isZero();
        assertThat(resumen.fallidas()).isZero();
        verify(evidenciaStorage, never()).eliminar(anyString());
    }

    private EvidenciaReporte evidencia(int id, String publicId) {
        return EvidenciaReporte.builder()
                .id(id)
                .publicId(publicId)
                .formato("webp")
                .tipoArchivo("image/webp")
                .creadoEn(LocalDateTime.of(2026, 12, 1, 8, 0))
                .build();
    }
}
