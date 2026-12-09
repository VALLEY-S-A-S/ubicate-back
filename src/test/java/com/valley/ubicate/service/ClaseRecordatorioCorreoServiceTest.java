package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.MatriculaRepository;
import com.valley.ubicate.repository.RecordatorioClaseCorreoRepository;

class ClaseRecordatorioCorreoServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 9);

    private final CorreoTransport transporte = mock(CorreoTransport.class);
    private final MatriculaRepository matriculas = mock(MatriculaRepository.class);
    private final RecordatorioClaseCorreoRepository envios = mock(RecordatorioClaseCorreoRepository.class);
    private final ClaseRecordatorioCorreoService servicio =
            new ClaseRecordatorioCorreoService(transporte, matriculas, envios);

    @Test
    void enviaSoloALosFavoritosConNotificacionesActivas() throws Exception {
        when(matriculas.findEstudiantesPorGrupo(4)).thenReturn(List.of(
                estudiante(1, "Ana", "ana@correounivalle.edu.co", true),
                estudiante(2, "Inactivo", "inactivo@correounivalle.edu.co", false),
                estudiante(3, "Sin correo", null, true),
                estudiante(4, "ANA", "ANA@correounivalle.edu.co", true)));
        when(envios.reclamar(eq(7), eq(HOY), anyInt())).thenReturn(true);

        servicio.enviarRecordatorio(7, 4, "Cálculo", "G-01", HOY,
                LocalTime.of(10, 0), LocalTime.of(11, 0), "AULA-102");

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(transporte).enviar(captor.capture());
        CorreoMensaje mensaje = captor.getValue();
        assertThat(mensaje.destinatario()).isEqualTo("ana@correounivalle.edu.co");
        assertThat(mensaje.asunto()).contains("Clase próxima", "Cálculo", "10:00");
        assertThat(mensaje.html()).contains("Información de la clase", "AULA-102", "G-01");
        assertThat(mensaje.html()).doesNotContain("Abrir Ubícate", "Univalle");
        assertThat(mensaje.texto()).contains("comienza en 15 minutos");
        verify(envios).reclamar(7, HOY, 1);
        verify(envios).marcarEnviado(7, HOY, 1);
        verify(envios, never()).marcarEnviado(7, HOY, 4);
    }

    @Test
    void sinFavoritosNoEnviaCorreo() {
        when(matriculas.findEstudiantesPorGrupo(4)).thenReturn(List.of());

        servicio.enviarRecordatorio(7, 4, "Cálculo", "G-01", HOY,
                LocalTime.of(10, 0), LocalTime.of(11, 0), "AULA-102");

        verifyNoInteractions(transporte, envios);
    }

    @Test
    void noReenviaSiElCorreoYaFueReclamado() {
        when(matriculas.findEstudiantesPorGrupo(4)).thenReturn(List.of(
                estudiante(1, "Ana", "ana@correounivalle.edu.co", true)));
        when(envios.reclamar(7, HOY, 1)).thenReturn(false);

        servicio.enviarRecordatorio(7, 4, "Cálculo", "G-01", HOY,
                LocalTime.of(10, 0), LocalTime.of(11, 0), "AULA-102");

        verify(envios).reclamar(7, HOY, 1);
        verifyNoInteractions(transporte);
        verify(envios, never()).marcarEnviado(any(), any(), any());
        verify(envios, never()).marcarFallido(any(), any(), any(), any());
    }

    @Test
    void dosBarridosSeguidosSoloEnvianUnCorreo() throws Exception {
        when(matriculas.findEstudiantesPorGrupo(4)).thenReturn(List.of(
                estudiante(1, "Ana", "ana@correounivalle.edu.co", true)));
        when(envios.reclamar(7, HOY, 1)).thenReturn(true, false);

        servicio.enviarRecordatorio(7, 4, "Cálculo", "G-01", HOY,
                LocalTime.of(10, 0), LocalTime.of(11, 0), "AULA-102");
        servicio.enviarRecordatorio(7, 4, "Cálculo", "G-01", HOY,
                LocalTime.of(10, 0), LocalTime.of(11, 0), "AULA-102");

        verify(envios, times(2)).reclamar(7, HOY, 1);
        verify(transporte, times(1)).enviar(any());
        verify(envios, times(1)).marcarEnviado(7, HOY, 1);
    }

    @Test
    void marcaFallidoSiElTransporteFalla() throws Exception {
        when(matriculas.findEstudiantesPorGrupo(4)).thenReturn(List.of(
                estudiante(1, "Ana", "ana@correounivalle.edu.co", true)));
        when(envios.reclamar(7, HOY, 1)).thenReturn(true);
        doThrow(new RuntimeException("smtp caido")).when(transporte).enviar(any());

        servicio.enviarRecordatorio(7, 4, "Cálculo", "G-01", HOY,
                LocalTime.of(10, 0), LocalTime.of(11, 0), "AULA-102");

        verify(envios).marcarFallido(7, HOY, 1, "RuntimeException");
        verify(envios, never()).marcarEnviado(7, HOY, 1);
    }

    private static Usuario estudiante(int id, String nombre, String correo, boolean activo) {
        return Usuario.builder()
                .id(id)
                .nombre(nombre)
                .correoInstitucional(correo)
                .notificacionesActivas(activo)
                .build();
    }
}
