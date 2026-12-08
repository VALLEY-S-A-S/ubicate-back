package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;

import com.valley.ubicate.dto.CambioPuntualAulaDtos.SolicitudSalaSistemasRequest;
import com.valley.ubicate.dto.CambioPuntualAulaDtos.ProximaClase;
import com.valley.ubicate.dto.CambioPuntualAulaDtos.ProximasResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.UsuarioRepository;

//@HU-25 - seguridad del formulario de Sala de sistemas: destino solo por
//variable de entorno, fail-fast en prod, copia al solicitante, sanitización
//y límite de envíos.
@ExtendWith(MockitoExtension.class)
class SolicitudSalaSistemasServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final String DESTINO_TEST = "solicitudes-test@example.com";
    private static final String SOLICITANTE = "docente@example.com";

    @Mock
    private CorreoTransport transporte;

    @Mock
    private UsuarioRepository usuarios;

    @Mock
    private EspacioRepository espacios;

    @Mock
    private CambioPuntualAulaService cambios;

    @Mock
    private Environment environment;

    @Mock
    private DisponibilidadEspacioService disponibilidad;

    private SolicitudSalaSistemasService servicio(String destinatario, String... perfiles) {
        lenient().when(environment.getActiveProfiles()).thenReturn(perfiles);
        return new SolicitudSalaSistemasService(
                transporte, usuarios, espacios, cambios, environment,
                Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZONA), disponibilidad,
                destinatario);
    }

    @Test
    void sanitizar_quitaSaltosDeLineaYCaracteresDeControl() {
        String limpio = SolicitudSalaSistemasService.sanitizar(
                "Necesito el aula\r\npara la práctica\ty fin\r\nde\r\nlínea");

        assertThat(limpio).isEqualTo("Necesito el aula para la práctica y fin de línea");
        assertThat(limpio).doesNotContain("\r").doesNotContain("\n");
    }

    @Test
    void sanitizar_limitaLaDescripcion() {
        String largo = "x".repeat(SolicitudSalaSistemasService.MAX_DESCRIPCION + 50);

        assertThat(SolicitudSalaSistemasService.sanitizar(largo))
                .hasSize(SolicitudSalaSistemasService.MAX_DESCRIPCION);
        assertThat(SolicitudSalaSistemasService.sanitizar(null)).isEmpty();
    }

    @Test
    void enviar_usaElDestinoDelEntornoYCopiaAlSolicitante() throws Exception {
        var service = servicio(DESTINO_TEST, "test");
        stubSolicitanteYEspacio();

        service.enviar(solicitud("Primera línea\r\nsegunda línea"), SOLICITANTE);

        var captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(transporte).enviar(captor.capture());
        CorreoMensaje enviado = captor.getValue();
        assertThat(enviado.destinatario()).isEqualTo(DESTINO_TEST);
        assertThat(enviado.copia()).isEqualTo(SOLICITANTE);
        // la descripción llega en una sola línea: sin CRLF del usuario
        assertThat(enviado.texto()).contains("Primera línea segunda línea");
        assertThat(enviado.asunto()).contains("01/12/2026", "08:00");
        assertThat(enviado.texto()).contains("Horario: 08:00 - 10:00");
        assertThat(enviado.html()).contains("01/12/2026", "08:00 - 10:00");
    }

    @Test
    void enviar_destinoVacio_lanzaConfiguracionNoDisponible() {
        var service = servicio("", "dev");

        assertThatThrownBy(() -> service.enviar(solicitud("x"), SOLICITANTE))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo())
                                .isEqualTo(CodigoErrorAula.CONFIGURACION_SALA_SISTEMAS));
    }

    @Test
    void sinPerfilProd_sinDestino_noFallaAlArrancar() {
        var service = servicio("", "dev");

        assertThatCode(service::afterPropertiesSet).doesNotThrowAnyException();
    }

    @Test
    void conPerfilProd_sinDestino_fallaAlArrancar() {
        var service = servicio("", "prod");

        assertThatThrownBy(service::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("UBICATE_SALA_SISTEMAS_DESTINATARIO");
    }

    @Test
    void enviar_superaElLimite_lanzaLimiteDeSolicitudes() throws Exception {
        var service = servicio(DESTINO_TEST, "test");
        stubSolicitanteYEspacio();

        for (int i = 0; i < SolicitudSalaSistemasService.LIMITE_ENVIOS; i++) {
            service.enviar(solicitud("solicitud " + i), SOLICITANTE);
        }

        assertThatThrownBy(() -> service.enviar(solicitud("demasiada"), SOLICITANTE))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.LIMITE_SOLICITUDES));
    }

    @Test
    void enviar_espacioQueNoEsSalaDeSistemas_lanzaSolicitudInvalida() {
        var service = servicio(DESTINO_TEST, "test");
        stubSolicitanteYEspacio();
        when(espacios.findByIdConTipoEspacio(510)).thenReturn(Optional.of(Espacio.builder()
                .id(510).estado(EstadoEspacio.DISPONIBLE)
                .tipoEspacio(TipoEspacio.builder().id(2).nombre("Salón").build())
                .sede(Sede.builder().id(1).nombre("Palmira").build())
                .build()));

        assertThatThrownBy(() -> service.enviar(solicitud("x"), SOLICITANTE))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.SOLICITUD_INVALIDA));
    }

    @Test
    void enviar_cambioClaseDeOtraFranja_lanza403() throws Exception {
        var service = servicio(DESTINO_TEST, "test");
        stubSolicitanteYEspacio();
        lenient().when(cambios.proximas(SOLICITANTE)).thenReturn(new ProximasResponse(java.util.List.of()));
        var solicitudAjena = new SolicitudSalaSistemasRequest("CAMBIO_CLASE", 999, 510,
                LocalDate.of(2026, 12, 1), LocalTime.of(8, 0), LocalTime.of(10, 0), "x");

        assertThatThrownBy(() -> service.enviar(solicitudAjena, SOLICITANTE))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        error -> assertThat(error.getCodigo())
                                .isEqualTo(CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE));
        verify(transporte, never()).enviar(any());
    }

    @Test
    void enviar_cambioClaseConFechaUHorarioManipulados_lanza400() throws Exception {
        var service = servicio(DESTINO_TEST, "test");
        stubSolicitanteYEspacio();
        var solicitudManipulada = new SolicitudSalaSistemasRequest("CAMBIO_CLASE", 55, 510,
                LocalDate.of(2026, 12, 8), LocalTime.of(8, 0), LocalTime.of(10, 0), "x");

        assertThatThrownBy(() -> service.enviar(solicitudManipulada, SOLICITANTE))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        error -> assertThat(error.getCodigo())
                                .isEqualTo(CodigoErrorAula.SOLICITUD_INVALIDA));
        verify(transporte, never()).enviar(any());
    }

    @Test
    void enviar_reservaNoRequiereContextoDeFranja() throws Exception {
        var service = servicio(DESTINO_TEST, "test");
        stubSolicitanteYEspacio();
        var reserva = new SolicitudSalaSistemasRequest("RESERVA", null, 510,
                LocalDate.of(2026, 12, 1), LocalTime.of(8, 0), LocalTime.of(10, 0), "x");

        service.enviar(reserva, SOLICITANTE);

        verify(cambios, never()).proximas(any());
        verify(transporte).enviar(any());
    }

    @Test
    void enviar_horarioOcupadoNoEnviaCorreo() throws Exception {
        var service = servicio(DESTINO_TEST, "test");
        stubSolicitanteYEspacio();
        doThrow(new CambioPuntualAulaException(CodigoErrorAula.SALON_NO_DISPONIBLE))
                .when(disponibilidad).validarDisponible(any(), any(), any(), any(), any());

        assertThatThrownBy(() -> service.enviar(solicitud("x"), SOLICITANTE))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        error -> assertThat(error.getCodigo())
                                .isEqualTo(CodigoErrorAula.SALON_NO_DISPONIBLE));
        verify(transporte, never()).enviar(any());
    }

    @Test
    void enviar_incluyeLaDescripcionCompletaEnElCorreo() throws Exception {
        var service = servicio(DESTINO_TEST, "test");
        stubSolicitanteYEspacio();
        var reserva = new SolicitudSalaSistemasRequest("RESERVA", null, 510,
                LocalDate.of(2026, 12, 1), LocalTime.of(8, 0), LocalTime.of(10, 0),
                "Asignatura y programa: Ing. de Sistemas | No. estudiantes: 25 | "
                        + "Requerimiento/Software: Python 3.12");

        service.enviar(reserva, SOLICITANTE);

        var captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(transporte).enviar(captor.capture());
        CorreoMensaje enviado = captor.getValue();
        //saludo por rol, sin nombre propio
        assertThat(enviado.texto()).startsWith("Hola, coordinador.");
        assertThat(enviado.html()).contains("Hola, coordinador.");
        //cada dato del formulario en su propia línea
        assertThat(enviado.texto()).contains("Información suministrada:\n"
                + "Asignatura y programa: Ing. de Sistemas\n"
                + "No. estudiantes: 25\n"
                + "Requerimiento/Software: Python 3.12");
        assertThat(enviado.html()).contains(
                "Asignatura y programa: Ing. de Sistemas<br>"
                        + "No. estudiantes: 25<br>"
                        + "Requerimiento/Software: Python 3.12");
        assertThat(enviado.texto()).contains("Ana Torres")
                .contains("DOCENTE");
    }

    private void stubSolicitanteYEspacio() {
        when(usuarios.findByCorreoInstitucional(any())).thenReturn(Optional.of(Usuario.builder()
                .id(7)
                .nombre("Ana Torres")
                .correoInstitucional(SOLICITANTE)
                .rol(Rol.builder().nombre("DOCENTE").build())
                .build()));
        when(espacios.findByIdConTipoEspacio(510)).thenReturn(Optional.of(Espacio.builder()
                .id(510).estado(EstadoEspacio.DISPONIBLE)
                .tipoEspacio(TipoEspacio.builder().id(1).nombre("Sala de sistemas").build())
                .sede(Sede.builder().id(1).nombre("Palmira").build())
                .build()));
        lenient().when(cambios.proximas(SOLICITANTE)).thenReturn(new ProximasResponse(java.util.List.of(
                new ProximaClase(55, 99, "GRP-01", "Matemáticas", "MAT-01",
                        LocalDate.of(2026, 12, 1), 2,
                        LocalTime.of(8, 0), LocalTime.of(10, 0), 500,
                        "Aula 101", 510, "Sala de sistemas", false))));
    }

    private SolicitudSalaSistemasRequest solicitud(String descripcion) {
        return new SolicitudSalaSistemasRequest("CAMBIO_CLASE", 55, 510,
                LocalDate.of(2026, 12, 1), LocalTime.of(8, 0), LocalTime.of(10, 0), descripcion);
    }
}
