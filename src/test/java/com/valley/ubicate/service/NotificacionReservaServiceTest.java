package com.valley.ubicate.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.NotificacionReservaRepository;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class NotificacionReservaServiceTest {

    @Mock private NotificacionReservaRepository notificacionRepository;
    @Mock private ReservaRepository reservaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @InjectMocks private NotificacionReservaService service;

    @Test
    void creaUnaSolaNotificacionParaElSolicitante() {
        Usuario solicitante = Usuario.builder().id(7).build();
        Reserva reserva = Reserva.builder().id(9).solicitante(solicitante).build();
        when(reservaRepository.findById(9)).thenReturn(Optional.of(reserva));

        service.crearParaSolicitante(9, NotificacionReservaService.CREACION);

        verify(notificacionRepository).insertarSiNoExiste(
                eq(9), eq(7), eq(NotificacionReservaService.CREACION), any(LocalDateTime.class));
    }

    @Test
    void noInsertaSiLaReservaNoExiste() {
        when(reservaRepository.findById(9)).thenReturn(Optional.empty());

        service.crearParaSolicitante(9, NotificacionReservaService.CANCELACION);

        verify(notificacionRepository, never()).insertarSiNoExiste(any(), any(), any(), any());
    }

    @Test
    void ignoraEventosDesconocidos() {
        service.crearParaSolicitante(9, "OTRO");

        verify(notificacionRepository, never()).insertarSiNoExiste(any(), any(), any(), any());
    }
}
