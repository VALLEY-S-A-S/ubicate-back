package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;

@ExtendWith(MockitoExtension.class)
class EvidenciaExpiracionWorkerTest {

    @Mock private EvidenciaExpiracionService servicio;
    @InjectMocks private EvidenciaExpiracionWorker worker;

    @Test
    void seEjecutaUnaVezAlDiaALasMedianocheSinCambiarLaZonaDeLaAplicacion() throws Exception {
        Scheduled programacion = EvidenciaExpiracionWorker.class
                .getMethod("procesar")
                .getAnnotation(Scheduled.class);

        assertThat(programacion).isNotNull();
        assertThat(programacion.cron()).isEqualTo("0 0 0 * * *");
        assertThat(programacion.zone()).isEmpty();
    }

    @Test
    void invocaLaLimpiezaProgramada() {
        worker.procesar();

        verify(servicio).limpiar();
    }

    @Test
    void unFalloDeLaLimpiezaNoRompeElTrabajador() {
        doThrow(new IllegalStateException("Cloudinary no esta configurado."))
                .when(servicio).limpiar();

        assertThatCode(worker::procesar).doesNotThrowAnyException();
    }
}
