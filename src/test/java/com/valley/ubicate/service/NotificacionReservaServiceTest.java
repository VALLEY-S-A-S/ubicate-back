package com.valley.ubicate.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.security.RolesUsuario;
import com.valley.ubicate.repository.NotificacionReservaRepository;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class NotificacionReservaServiceTest {

    @Mock private NotificacionReservaRepository notificacionRepository;
    @Mock private ReservaRepository reservaRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private com.valley.ubicate.push.PushQueue pushQueue;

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
    void encolaSoloCuandoSeInsertaElAviso() {
        Usuario solicitante = Usuario.builder().id(7).build();
        when(reservaRepository.findById(9)).thenReturn(Optional.of(Reserva.builder().id(9).solicitante(solicitante).build()));
        when(notificacionRepository.insertarSiNoExiste(eq(9), eq(7), eq("CREACION"), any())).thenReturn(1, 0);
        service.crearParaSolicitante(9, "CREACION");
        service.crearParaSolicitante(9, "CREACION");
        verify(pushQueue).reserva(9, "CREACION");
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

    @Test
    void notificaTambienAAdministracionYLogistica() {
        Usuario solicitante = Usuario.builder().id(7).build();
        Usuario admin = Usuario.builder().id(20).build();
        Usuario logistica = Usuario.builder().id(21).build();
        Sede sede = Sede.builder().id(1).build();
        Espacio espacio = Espacio.builder().id(3).sede(sede).build();
        Reserva reserva = Reserva.builder().id(9).solicitante(solicitante).espacio(espacio).build();
        when(reservaRepository.findById(9)).thenReturn(Optional.of(reserva));
        when(usuarioRepository.findNotificables(1, RolesUsuario.REPORTES_ATENCION, 7))
                .thenReturn(List.of(admin, logistica));

        service.crearParaOperativos(9, NotificacionReservaService.CANCELACION);

        verify(notificacionRepository).insertarSiNoExiste(
                eq(9), eq(20), eq(NotificacionReservaService.CANCELACION), any(LocalDateTime.class));
        verify(notificacionRepository).insertarSiNoExiste(
                eq(9), eq(21), eq(NotificacionReservaService.CANCELACION), any(LocalDateTime.class));
    }
}
