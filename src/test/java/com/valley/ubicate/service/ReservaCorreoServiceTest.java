package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailSendException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.ReservaRepository;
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

    @Mock
    private ReservaRepository reservaRepository;

    @Mock
    private ReservaMailQueueService colaOperativa;

    private ReservaCorreoService service;

    @BeforeEach
    void setUp() {
        service = new ReservaCorreoService(correoTransport, usuarioRepository, reservaRepository,
                "ADMIN,ADMINISTRADOR,LOGISTICA", EXTERNO, "http://localhost:5173", colaOperativa);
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
            ArgumentCaptor<Usuario> operativos = ArgumentCaptor.forClass(Usuario.class);
            verify(colaOperativa, times(2)).encolarOperativa(eq(reserva), operativos.capture());
            assertThat(operativos.getAllValues().stream().map(Usuario::getId))
                    .containsExactlyInAnyOrder(20, 21);

            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);

            ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
            verify(correoTransport, times(2)).enviar(captor.capture());
            assertThat(captor.getAllValues().stream().map(CorreoMensaje::destinatario))
                    .containsExactly(SOLICITANTE, EXTERNO);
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
        assertThat(personal.asunto()).contains("Reserva confirmada", "16/11/2026")
                .doesNotContain("Nueva reserva");
        assertThat(personal.texto()).contains("Fecha: 16/11/2026", "Hora: 10:00 - 11:00");
        assertThat(personal.html()).contains("16/11/2026", "10:00 - 11:00");
        assertThat(personal.texto()).contains("Tu reserva quedó confirmada");
        assertThat(personal.html())
                .contains("Información de la reserva")
                .contains("Aula 102")
                .contains("hazlo desde el aplicativo")
                .contains("cid:logoUbicateReserva")
                .doesNotContain("src=\"cid:logoUbicate\"")
                .doesNotContain("Ingresar a");

        for (String operativo : List.of(EXTERNO, ADMIN, LOGISTICA)) {
            CorreoMensaje mensaje = mensajes.get(operativo);
            assertThat(mensaje.asunto()).contains("Nueva reserva registrada");
            assertThat(mensaje.texto()).contains("Se registró una nueva reserva");
            assertThat(mensaje.html()).contains("apertura del espacio");
        }

        assertThat(mensajes.values()).allSatisfy(mensaje -> {
            assertThat(mensaje.incluirLogo()).isTrue();
            assertThat(mensaje.logoRecurso()).isEqualTo(CorreoUbicatePlantilla.LOGO_RECURSO);
            assertThat(mensaje.logoContentId()).isEqualTo(CorreoUbicatePlantilla.LOGO_CONTENT_ID);
        });
    }

    @Test
    void cancelacion_encolaSolicitanteYOperativos() {
        when(usuarioRepository.findNotificables(eq(1), anyCollection(), eq(10)))
                .thenReturn(List.of(usuario(20, ADMIN), usuario(21, LOGISTICA)));
        when(usuarioRepository.findByCorreoInstitucional(SOLICITANTE))
                .thenReturn(Optional.of(usuario(10, SOLICITANTE)));
        Reserva reserva = Reserva.builder()
                .id(15)
                .solicitante(usuario(10, SOLICITANTE))
                .espacio(espacio())
                .inicio(LocalDateTime.of(2026, 11, 16, 10, 0))
                .fin(LocalDateTime.of(2026, 11, 16, 11, 0))
                .descripcionEvento("Clase de prueba")
                .build();

        service.programarCancelacion(reserva);

        verify(colaOperativa, times(3)).encolarCancelacion(eq(reserva), any(Usuario.class));
        verifyNoInteractions(correoTransport);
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
        assertThat(personal.texto()).contains("Tu reserva comienza en 10 minutos",
                "Fecha: 16/11/2026", "Hora: 10:00 - 11:00");

        for (String operativo : List.of(EXTERNO, ADMIN, LOGISTICA)) {
            CorreoMensaje mensaje = mensajes.get(operativo);
            assertThat(mensaje.asunto()).contains("Apertura de espacio en 10 minutos");
            assertThat(mensaje.texto()).contains("Prepara la apertura del espacio");
        }
    }

    @Test
    void recordatorioOperativo_noDuplicaSolicitante() throws Exception {
        ReservaCorreoService soloPersonal = new ReservaCorreoService(correoTransport, usuarioRepository,
                reservaRepository, "", SOLICITANTE, "http://localhost:5173", colaOperativa);

        soloPersonal.enviarRecordatorio(datos(SOLICITANTE));

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(correoTransport, times(1)).enviar(captor.capture());
        assertThat(captor.getValue().destinatario()).isEqualTo(SOLICITANTE);
        assertThat(captor.getValue().asunto()).contains("Recordatorio de reserva");
        verify(usuarioRepository).findByCorreoInstitucional(SOLICITANTE);
        verify(usuarioRepository, never()).findNotificables(any(), anyCollection(), any());
    }

    @Test
    void confirmacion_sinDestinatariosOperativos_enviaSoloSolicitante() throws Exception {
        ReservaCorreoService sinOperativos = new ReservaCorreoService(correoTransport, usuarioRepository,
                reservaRepository, "", "", "http://localhost:5173", colaOperativa);

        sinOperativos.enviarConfirmacion(datos(SOLICITANTE));

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(correoTransport, times(1)).enviar(captor.capture());
        assertThat(captor.getValue().destinatario()).isEqualTo(SOLICITANTE);
        assertThat(captor.getValue().asunto()).contains("Reserva confirmada");
        verify(usuarioRepository).findByCorreoInstitucional(SOLICITANTE);
        verify(usuarioRepository, never()).findNotificables(any(), anyCollection(), any());
    }

    @Test
    void confirmacion_omiteCorreoPersonalSiDesactivoNotificaciones() throws Exception {
        when(usuarioRepository.findByCorreoInstitucional(SOLICITANTE))
                .thenReturn(Optional.of(usuario(10, SOLICITANTE, false)));
        ReservaCorreoService sinOperativos = new ReservaCorreoService(correoTransport, usuarioRepository,
                reservaRepository, "", "", "http://localhost:5173", colaOperativa);

        sinOperativos.enviarConfirmacion(datos(SOLICITANTE));

        verifyNoInteractions(correoTransport);
    }

    @Test
    void operativoEncolado_omiteCorreoSiDesactivoNotificaciones() throws Exception {
        when(usuarioRepository.findByCorreoInstitucional(ADMIN))
                .thenReturn(Optional.of(usuario(20, ADMIN, false)));

        service.enviarOperativoEncolado(datos(SOLICITANTE), ADMIN);

        verifyNoInteractions(correoTransport);
    }

    @Test
    void confirmacion_falloResolviendoOperativos_enviaSoloSolicitante() throws Exception {
        ReservaCorreoService conRoles = new ReservaCorreoService(correoTransport, usuarioRepository,
                reservaRepository, "ADMIN,ADMINISTRADOR,LOGISTICA", "", "http://localhost:5173", colaOperativa);
        when(usuarioRepository.findNotificables(eq(1), anyCollection(), eq(10)))
                .thenThrow(new RuntimeException("db"));

        conRoles.enviarConfirmacion(datos(SOLICITANTE));

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(correoTransport, times(1)).enviar(captor.capture());
        assertThat(captor.getValue().destinatario()).isEqualTo(SOLICITANTE);
    }

    @Test
    void confirmacion_falloTransporteOperativo_continuaConSiguientes() throws Exception {
        when(usuarioRepository.findNotificables(eq(1), anyCollection(), eq(10)))
                .thenReturn(List.of(usuario(20, ADMIN), usuario(21, LOGISTICA)));
        doNothing()
                .doNothing()
                .doThrow(new RuntimeException("proveedor"))
                .doNothing()
                .when(correoTransport).enviar(any(CorreoMensaje.class));

        service.enviarConfirmacion(datos(SOLICITANTE));

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(correoTransport, times(4)).enviar(captor.capture());
        assertThat(captor.getAllValues().stream().map(CorreoMensaje::destinatario))
                .containsExactly(SOLICITANTE, EXTERNO, ADMIN, LOGISTICA);
    }

    @Test
    void confirmacion_falloTransporteOperativo_registraCausaSmtpYEnmascaraCorreo() throws Exception {
        when(usuarioRepository.findNotificables(eq(1), anyCollection(), eq(10)))
                .thenReturn(List.of(usuario(20, ADMIN), usuario(21, LOGISTICA)));
        var causaSmtp = new MessagingException(
                "550 5.7.1 <" + ADMIN + ">: Recipient address rejected");
        var fallo = new MailSendException(Map.<Object, Exception>of("mensaje1", causaSmtp));
        doNothing()
                .doNothing()
                .doThrow(fallo)
                .doNothing()
                .when(correoTransport).enviar(any(CorreoMensaje.class));

        Logger logger = (Logger) LoggerFactory.getLogger(ReservaCorreoService.class);
        ListAppender<ILoggingEvent> adjunto = new ListAppender<>();
        adjunto.start();
        logger.addAppender(adjunto);
        try {
            service.enviarConfirmacion(datos(SOLICITANTE));
        } finally {
            logger.detachAppender(adjunto);
        }

        var avisosFallo = adjunto.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .filter(mensaje -> mensaje.contains("Fallo al enviar correo"))
                .toList();
        assertThat(avisosFallo).hasSize(1);
        assertThat(avisosFallo.get(0))
                .contains("a***@correounivalle.edu.co")
                .contains("MailSendException")
                .contains("MessagingException")
                .contains("550 5.7.1")
                .doesNotContain(ADMIN);

        var enviados = adjunto.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .filter(mensaje -> mensaje.contains("Correo de reserva 15 enviado"))
                .toList();
        assertThat(enviados).containsExactly(
                "Correo de reserva 15 enviado a e***@correounivalle.edu.co",
                "Correo de reserva 15 enviado a a***@externo.com",
                "Correo de reserva 15 enviado a l***@correounivalle.edu.co");
    }

    @Test
    void confirmacion_correoConfiguradoDeUsuarioRegistradoSeEncola() throws Exception {
        ReservaCorreoService conCorreoFijo = new ReservaCorreoService(correoTransport, usuarioRepository,
                reservaRepository, "", ADMIN, "http://localhost:5173", colaOperativa);
        when(usuarioRepository.findByCorreoInstitucional(ADMIN))
                .thenReturn(Optional.of(usuario(20, ADMIN)));
        Reserva reserva = Reserva.builder()
                .id(15)
                .solicitante(usuario(10, SOLICITANTE))
                .espacio(espacio())
                .inicio(LocalDateTime.of(2026, 11, 16, 10, 0))
                .fin(LocalDateTime.of(2026, 11, 16, 11, 0))
                .build();

        TransactionSynchronizationManager.initSynchronization();
        try {
            conCorreoFijo.programarConfirmacion(reserva);
            verify(colaOperativa).encolarOperativa(eq(reserva), argThat(u -> ADMIN.equals(u.getCorreoInstitucional())));
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);

            ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
            verify(correoTransport, times(1)).enviar(captor.capture());
            assertThat(captor.getValue().destinatario()).isEqualTo(SOLICITANTE);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void datosDeReserva_ejecutaEnTransaccion() throws Exception {
        assertThat(ReservaCorreoService.class.getMethod("datosDeReserva", Integer.class)
                .isAnnotationPresent(org.springframework.transaction.annotation.Transactional.class)).isTrue();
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
        return usuario(id, correo, true);
    }

    private Usuario usuario(Integer id, String correo, boolean notificacionesActivas) {
        return Usuario.builder()
                .id(id)
                .nombre("Responsable")
                .correoInstitucional(correo)
                .notificacionesActivas(notificacionesActivas)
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
