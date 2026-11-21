package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class ReservaCorreoServiceTest {

    private static final String SOLICITANTE = "estudiante@correounivalle.edu.co";
    private static final String EXTERNO = "alertas@externo.com";
    private static final String ADMIN = "admin@correounivalle.edu.co";
    private static final String LOGISTICA = "logistica@correounivalle.edu.co";

    @Mock
    private CorreoTransport correoTransport;

    @Mock
    private UsuarioRepository usuarioRepository;

    private ReservaCorreoService service;

    @BeforeEach
    void setUp() {
        service = new ReservaCorreoService(correoTransport, usuarioRepository,
                "ADMIN,ADMINISTRADOR,LOGISTICA", EXTERNO, "http://localhost:5173");
    }

    @Test
    void programarConfirmacion_resuelveDestinatariosAntesDelCommitYEnviaDespues() throws Exception {
        when(usuarioRepository.findNotificables(eq(1), anyCollection(), eq(10)))
                .thenReturn(List.of(usuario(20, ADMIN), usuario(21, LOGISTICA)));

        Reserva reserva = Reserva.builder()
                .id(15)
                .solicitante(usuario(10, SOLICITANTE))
                .espacio(espacio())
                .inicio(LocalDateTime.of(2026, 11, 16, 10, 0))
                .fin(LocalDateTime.of(2026, 11, 16, 11, 0))
                .descripcionEvento("Clase de prueba")
                .build();

        TransactionSynchronizationManager.initSynchronization();
        try {
            service.programarConfirmacion(reserva);

            verify(usuarioRepository).findNotificables(eq(1), anyCollection(), eq(10));
            verifyNoInteractions(correoTransport);

            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);

            verify(correoTransport, times(4)).enviar(any(CorreoMensaje.class));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void confirmacion_usaDisenoNuevoYLogoRojoParaSolicitanteYOperativos() throws Exception {
        when(usuarioRepository.findNotificables(eq(1), anyCollection(), eq(10)))
                .thenReturn(List.of(usuario(20, ADMIN), usuario(21, LOGISTICA)));

        service.enviarConfirmacion(datos(SOLICITANTE));

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(correoTransport, times(4)).enviar(captor.capture());
        Map<String, CorreoMensaje> mensajes = captor.getAllValues().stream()
                .collect(Collectors.toMap(CorreoMensaje::destinatario, Function.identity()));

        assertThat(mensajes).containsOnlyKeys(SOLICITANTE, EXTERNO, ADMIN, LOGISTICA);

        CorreoMensaje personal = mensajes.get(SOLICITANTE);
        assertThat(personal.asunto()).contains("Reserva confirmada")
                .doesNotContain("Nueva reserva");
        assertThat(personal.texto()).contains("Tu reserva quedó confirmada");
        assertThat(personal.html())
                .contains("Información de la reserva")
                .contains("Aula 102")
                .contains("Ingresar a Ubícate")
                .contains("cid:logoUbicateReserva")
                .doesNotContain("src=\"cid:logoUbicate\"");

        for (String operativo : List.of(EXTERNO, ADMIN, LOGISTICA)) {
            CorreoMensaje mensaje = mensajes.get(operativo);
            assertThat(mensaje.asunto()).contains("Nueva reserva registrada");
            assertThat(mensaje.texto()).contains("Se registró una nueva reserva");
            assertThat(mensaje.html()).contains("apertura del espacio");
        }

        assertThat(mensajes.values()).allSatisfy(mensaje -> {
            assertThat(mensaje.incluirLogo()).isTrue();
            assertThat(mensaje.logoRecurso()).isEqualTo(ReservaConfirmacionCorreoPlantilla.LOGO_RECURSO);
            assertThat(mensaje.logoContentId()).isEqualTo(ReservaConfirmacionCorreoPlantilla.LOGO_CONTENT_ID);
        });
    }

    @Test
    void recordatorio_separaPersonalYOperativo() throws Exception {
        when(usuarioRepository.findNotificables(eq(1), anyCollection(), eq(10)))
                .thenReturn(List.of(usuario(20, ADMIN), usuario(21, LOGISTICA)));

        service.enviarRecordatorio(datos(SOLICITANTE));

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(correoTransport, times(4)).enviar(captor.capture());
        Map<String, CorreoMensaje> mensajes = captor.getAllValues().stream()
                .collect(Collectors.toMap(CorreoMensaje::destinatario, Function.identity()));

        assertThat(mensajes).containsOnlyKeys(SOLICITANTE, EXTERNO, ADMIN, LOGISTICA);

        CorreoMensaje personal = mensajes.get(SOLICITANTE);
        assertThat(personal.asunto()).contains("Recordatorio de reserva")
                .doesNotContain("Apertura");
        assertThat(personal.texto()).contains("Tu reserva comienza en 10 minutos");

        for (String operativo : List.of(EXTERNO, ADMIN, LOGISTICA)) {
            CorreoMensaje mensaje = mensajes.get(operativo);
            assertThat(mensaje.asunto()).contains("Apertura de espacio en 10 minutos");
            assertThat(mensaje.texto()).contains("Prepara la apertura del espacio");
        }
    }

    @Test
    void recordatorioOperativo_noDuplicaSolicitante() throws Exception {
        ReservaCorreoService soloPersonal = new ReservaCorreoService(correoTransport, usuarioRepository,
                "", SOLICITANTE, "http://localhost:5173");

        soloPersonal.enviarRecordatorio(datos(SOLICITANTE));

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(correoTransport, times(1)).enviar(captor.capture());
        assertThat(captor.getValue().destinatario()).isEqualTo(SOLICITANTE);
        assertThat(captor.getValue().asunto()).contains("Recordatorio de reserva");
        verifyNoInteractions(usuarioRepository);
    }

    private ReservaCorreoService.ReservaCorreo datos(String solicitanteCorreo) {
        return new ReservaCorreoService.ReservaCorreo(
                15,
                10,
                3,
                1,
                "Aula 102",
                "Bloque A",
                1,
                "Estudiante",
                solicitanteCorreo,
                LocalDateTime.of(2026, 11, 16, 10, 0),
                LocalDateTime.of(2026, 11, 16, 11, 0),
                "Clase de prueba");
    }

    private Usuario usuario(Integer id, String correo) {
        return Usuario.builder()
                .id(id)
                .nombre("Responsable")
                .correoInstitucional(correo)
                .build();
    }

    private Espacio espacio() {
        return Espacio.builder()
                .id(3)
                .nombre("Aula 102")
                .sede(Sede.builder().id(1).nombre("Palmira").build())
                .build();
    }
}
