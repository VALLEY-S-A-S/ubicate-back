package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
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

class ClaseRecordatorioCorreoServiceTest {

    private final CorreoTransport transporte = mock(CorreoTransport.class);
    private final MatriculaRepository matriculas = mock(MatriculaRepository.class);
    private final ClaseRecordatorioCorreoService servicio =
            new ClaseRecordatorioCorreoService(transporte, matriculas);

    @Test
    void enviaSoloALosFavoritosConNotificacionesActivas() throws Exception {
        when(matriculas.findEstudiantesPorGrupo(4)).thenReturn(List.of(
                estudiante("Ana", "ana@correounivalle.edu.co", true),
                estudiante("Inactivo", "inactivo@correounivalle.edu.co", false),
                estudiante("Sin correo", null, true),
                estudiante("ANA", "ANA@correounivalle.edu.co", true)));

        servicio.enviarRecordatorio(4, "Cálculo", "G-01",
                LocalDate.of(2026, 12, 9), LocalTime.of(10, 0), LocalTime.of(11, 0),
                "AULA-102");

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(transporte).enviar(captor.capture());
        CorreoMensaje mensaje = captor.getValue();
        assertThat(mensaje.destinatario()).isEqualTo("ana@correounivalle.edu.co");
        assertThat(mensaje.asunto()).contains("Clase próxima", "Cálculo", "10:00");
        assertThat(mensaje.html()).contains("Información de la clase", "AULA-102", "G-01");
        assertThat(mensaje.html()).doesNotContain("Abrir Ubícate", "Univalle");
        assertThat(mensaje.texto()).contains("comienza en 15 minutos");
    }

    @Test
    void sinFavoritosNoEnviaCorreo() throws Exception {
        when(matriculas.findEstudiantesPorGrupo(4)).thenReturn(List.of());

        servicio.enviarRecordatorio(4, "Cálculo", "G-01",
                LocalDate.of(2026, 12, 9), LocalTime.of(10, 0), LocalTime.of(11, 0),
                "AULA-102");

        verifyNoInteractions(transporte);
    }

    private static Usuario estudiante(String nombre, String correo, boolean activo) {
        return Usuario.builder()
                .nombre(nombre)
                .correoInstitucional(correo)
                .notificacionesActivas(activo)
                .build();
    }
}
