package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Notificacion;
import com.valley.ubicate.model.OcupacionEspacio;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.NotificacionRepository;
import com.valley.ubicate.repository.OcupacionEspacioRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

@ExtendWith(MockitoExtension.class)
class AseoNotificacionServiceTest {

    @Mock
    private OcupacionEspacioRepository ocupacionRepository;
    @Mock
    private NotificacionRepository notificacionRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private AsignacionEspacioRepository asignacionRepository;
    @Mock
    private CorreoTransport correoTransport;

    @InjectMocks
    private AseoNotificacionService service;

    @Test
    void notificarLiberacion_creaAvisoYCorreoParaLogistica() throws Exception {
        Sede sede = Sede.builder().id(1).nombre("Palmira").build();
        Bloque bloque = Bloque.builder().id(2).nombre("Bloque 1").build();
        Piso piso = Piso.builder().id(3).numero(1).bloque(bloque).build();
        Espacio espacio = Espacio.builder().id(4).sede(sede).piso(piso).nombre("Aula 101").build();
        Usuario logistica = Usuario.builder().id(9).nombre("Aseo").correoInstitucional("aseo@univalle.edu.co").build();
        LocalDateTime inicio = LocalDateTime.of(2026, 11, 13, 8, 0);
        Reserva reserva = Reserva.builder().id(5).espacio(espacio).inicio(inicio)
                .fin(inicio.plusHours(1)).estado("CONFIRMADA").build();
        OcupacionEspacio ocupacion = OcupacionEspacio.builder().id(7).espacio(espacio).reserva(reserva)
                .inicio(inicio).fin(inicio.plusHours(1)).estado("CONFIRMADA").build();

        when(ocupacionRepository.findByReservaId(5)).thenReturn(Optional.of(ocupacion));
        when(usuarioRepository.findNotificables(1, RolesUsuario.ASEO, 0)).thenReturn(List.of(logistica));
        when(notificacionRepository.existsByDestinatarioIdAndOcupacionId(9, 7)).thenReturn(false);

        service.notificarLiberacion(reserva);

        assertThat(ocupacion.getEstado()).isEqualTo("LIBERADA");
        assertThat(ocupacion.getFinalizadaEn()).isNotNull();
        ArgumentCaptor<Notificacion> captor = ArgumentCaptor.forClass(Notificacion.class);
        verify(notificacionRepository).save(captor.capture());
        assertThat(captor.getValue().getDestinatario()).isSameAs(logistica);
        assertThat(captor.getValue().getOcupacion()).isSameAs(ocupacion);
        verify(correoTransport).enviar(any(CorreoMensaje.class));
    }
}
