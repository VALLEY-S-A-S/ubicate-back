package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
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
                "ADMIN,ADMINISTRADOR,LOGISTICA", EXTERNO);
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
                "", SOLICITANTE);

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
}
