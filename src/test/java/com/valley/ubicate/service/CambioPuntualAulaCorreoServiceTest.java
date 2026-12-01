package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.valley.ubicate.dto.CambioPuntualAulaDtos.CambioAulaCorreoEvent;
import com.valley.ubicate.dto.CambioPuntualAulaDtos.CambioResponse;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;

class CambioPuntualAulaCorreoServiceTest {

    @Test
    void confirmar_muestraFechaYHorarioExactosDeLaClase() throws Exception {
        CorreoTransport transporte = mock(CorreoTransport.class);
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        String correo = "docente@correounivalle.edu.co";
        when(usuarios.findByCorreoInstitucional(correo))
                .thenReturn(Optional.of(Usuario.builder().notificacionesActivas(true).build()));

        var service = new CambioPuntualAulaCorreoService(
                transporte, "http://localhost:5173", usuarios);
        var cambio = new CambioResponse(9, "CAMBIO", 55, 1, "Cálculo",
                LocalDate.of(2026, 12, 1), 2, LocalTime.of(8, 0), LocalTime.of(10, 0),
                101, "Aula 101", 213, "Aula 213", true, "Salón actualizado");
        service.confirmar(new CambioAulaCorreoEvent(correo, "Docente", cambio));

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(transporte).enviar(captor.capture());
        CorreoMensaje mensaje = captor.getValue();
        assertThat(mensaje.destinatario()).isEqualTo(correo);
        assertThat(mensaje.asunto()).contains("01/12/2026");
        assertThat(mensaje.texto()).contains("Fecha: 01/12/2026", "Horario: 08:00 - 10:00");
        assertThat(mensaje.html()).contains("01/12/2026", "08:00 - 10:00");
    }
}
