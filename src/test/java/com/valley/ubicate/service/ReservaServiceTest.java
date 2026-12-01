package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.dto.ReservaRequest;
import com.valley.ubicate.dto.ReservaResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.ReservaConflictoException;
import com.valley.ubicate.exception.SolicitudReservaInvalidaException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.EventoReservaRepository;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
// @juan david - pruebas de reglas de negocio de reservas.
class ReservaServiceTest {

    private static final String CORREO = "estudiante@correounivalle.edu.co";

    @Mock
    private ReservaRepository reservaRepository;

    @Mock
    private EspacioRepository espacioRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PeriodoAcademicoService periodoAcademicoService;

    @Mock
    private ReservaCorreoService reservaCorreoService;

    @Mock
    private AseoNotificacionService aseoNotificacionService;

    @Mock
    private ReservaMailQueueService reservaMailQueueService;

    @Mock
    private DisponibilidadEspacioService disponibilidad;

    @Mock
    private EventoReservaRepository eventoReservaRepository;

    @Mock
    private NotificacionReservaService notificacionReservaService;

    @InjectMocks
    private ReservaService reservaService;

    @Test
    void crear_reservaValida_guardaConfirmada() {
        LocalDate fecha = LocalDate.now().plusDays(2);
        Usuario usuario = usuario(1);
        Espacio espacio = espacio(10, "DISPONIBLE");

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(10)).thenReturn(Optional.of(espacio));
        when(reservaRepository.existeCruceSolicitante(any(), any(), any())).thenReturn(false);
        when(reservaRepository.saveAndFlush(any(Reserva.class))).thenAnswer(invocation -> {
            Reserva reserva = invocation.getArgument(0);
            reserva.setId(5);
            return reserva;
        });

        ReservaResponse response = reservaService.crear(request(fecha, "08:00", "09:00"), CORREO);

        assertThat(response.getId()).isEqualTo(5);
        assertThat(response.getEstado()).isEqualTo("CONFIRMADA");
        assertThat(response.getFecha()).isEqualTo(fecha);
        assertThat(response.getHoraInicio()).isEqualTo(LocalTime.of(8, 0));
        assertThat(response.getHoraFin()).isEqualTo(LocalTime.of(9, 0));
        assertThat(response.getEspacioNombre()).isEqualTo("Salón 301");
        assertThat(response.getTipoEspacioNombre()).isEqualTo("Salón");
        assertThat(response.getBloqueNombre()).isEqualTo("Bloque A");
        assertThat(response.getPisoNumero()).isEqualTo(1);
        assertThat(response.getDescripcionEvento()).isEqualTo("Clase de prueba");

        verify(reservaRepository).saveAndFlush(any(Reserva.class));
    }

    @ParameterizedTest(name = "{0}-{1}")
    @CsvSource({
            "12:15, 13:15",
            "12:15, 12:30",
            "12:01, 13:00",
            "13:01, 14:01"
    })
    void crear_rangosConMinutos_guarda(String inicio, String fin) {
        LocalDate fecha = LocalDate.now().plusDays(2);
        Usuario usuario = usuario(1);
        Espacio espacio = espacio(10, "DISPONIBLE");

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(10)).thenReturn(Optional.of(espacio));
        when(reservaRepository.existeCruceSolicitante(any(), any(), any())).thenReturn(false);
        when(reservaRepository.saveAndFlush(any(Reserva.class))).thenAnswer(invocation -> {
            Reserva reserva = invocation.getArgument(0);
            reserva.setId(5);
            return reserva;
        });

        ReservaResponse response = reservaService.crear(request(fecha, inicio, fin), CORREO);

        assertThat(response.getEstado()).isEqualTo("CONFIRMADA");
        assertThat(response.getHoraInicio()).isEqualTo(LocalTime.parse(inicio));
        assertThat(response.getHoraFin()).isEqualTo(LocalTime.parse(fin));
    }

    @Test
    void crear_franjaInvalida_lanza400() {
        ReservaRequest request = request(LocalDate.now().plusDays(2), "06:00", "09:00");

        assertThatThrownBy(() -> reservaService.crear(request, CORREO))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("07:00");
    }

    @Test
    void crear_duracionMayorAUnaHora_guarda() {
        LocalDate fecha = LocalDate.now().plusDays(2);
        Usuario usuario = usuario(1);
        Espacio espacio = espacio(10, "DISPONIBLE");

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(10)).thenReturn(Optional.of(espacio));
        when(reservaRepository.existeCruceSolicitante(any(), any(), any())).thenReturn(false);
        when(reservaRepository.saveAndFlush(any(Reserva.class))).thenAnswer(invocation -> {
            Reserva reserva = invocation.getArgument(0);
            reserva.setId(5);
            return reserva;
        });

        ReservaResponse response = reservaService.crear(request(fecha, "07:00", "09:00"), CORREO);

        assertThat(response.getEstado()).isEqualTo("CONFIRMADA");
        assertThat(response.getHoraInicio()).isEqualTo(LocalTime.of(7, 0));
        assertThat(response.getHoraFin()).isEqualTo(LocalTime.of(9, 0));
    }

    @Test
    void crear_fechaPasada_lanza400() {
        ReservaRequest request = request(LocalDate.now().minusDays(1), "07:00", "08:00");

        assertThatThrownBy(() -> reservaService.crear(request, CORREO))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("anteriores");
    }

    @Test
    void crear_fueraDelPeriodoAcademico_lanza400() {
        doThrow(new SolicitudReservaInvalidaException("fecha", "periodo académico"))
                .when(periodoAcademicoService).validarFechaEnPeriodoActual(any());

        assertThatThrownBy(() -> reservaService
                .crear(request(LocalDate.now().plusDays(2), "08:00", "09:00"), CORREO))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("periodo académico");
    }

    @Test
    void crear_espacioDeshabilitado_lanza400() {
        Usuario usuario = usuario(1);
        Espacio espacio = espacio(10, "DESHABILITADO");

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(10)).thenReturn(Optional.of(espacio));

        assertThatThrownBy(() -> reservaService
                .crear(request(LocalDate.now().plusDays(2), "07:00", "08:00"), CORREO))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("no se encuentra disponible");
    }

    @Test
    void crear_salaSistemasDisponibleAbreElFormularioSinGuardar() {
        Usuario usuario = usuario(1);
        Espacio sistemas = espacio(10, "DISPONIBLE");
        sistemas.setTipoEspacio(TipoEspacio.builder().id(2).nombre("Sala de sistemas").build());
        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(10)).thenReturn(Optional.of(sistemas));

        assertThatThrownBy(() -> reservaService.crear(
                request(LocalDate.now().plusDays(2), "08:00", "09:00"), CORREO))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        error -> assertThat(error.getCodigo())
                                .isEqualTo(CodigoErrorAula.REQUIERE_FORMULARIO_SALA_SISTEMAS));

        verify(espacioRepository).bloquearPorIds(any());
        verify(disponibilidad).ocupados(any(), any(), any(), any());
        verify(reservaRepository, never()).saveAndFlush(any(Reserva.class));
    }

    @Test
    void crear_salaSistemasOcupadaNoAbreElFormulario() {
        Usuario usuario = usuario(1);
        Espacio sistemas = espacio(10, "DISPONIBLE");
        sistemas.setTipoEspacio(TipoEspacio.builder().id(2).nombre("Sala de sistemas").build());
        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(10)).thenReturn(Optional.of(sistemas));
        when(disponibilidad.ocupados(any(), any(), any(), any())).thenReturn(Set.of(10));

        assertThatThrownBy(() -> reservaService.crear(
                request(LocalDate.now().plusDays(2), "08:00", "09:00"), CORREO))
                .isInstanceOf(ReservaConflictoException.class)
                .hasMessageContaining("salón");

        verify(reservaRepository, never()).saveAndFlush(any(Reserva.class));
    }

    @Test
    void crear_salaSistemasDeshabilitadaNoAbreElFormulario() {
        Usuario usuario = usuario(1);
        Espacio sistemas = espacio(10, "DESHABILITADO");
        sistemas.setTipoEspacio(TipoEspacio.builder().id(2).nombre("Sala de sistemas").build());
        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(10)).thenReturn(Optional.of(sistemas));

        assertThatThrownBy(() -> reservaService.crear(
                request(LocalDate.now().plusDays(2), "08:00", "09:00"), CORREO))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("no se encuentra disponible");

        verify(espacioRepository, never()).bloquearPorIds(any());
    }

    @Test
    void crear_cruceDeSalon_lanza409() {
        Usuario usuario = usuario(1);
        Espacio espacio = espacio(10, "DISPONIBLE");

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(10)).thenReturn(Optional.of(espacio));
        when(disponibilidad.ocupados(any(), any(), any(), any())).thenReturn(Set.of(10));

        assertThatThrownBy(() -> reservaService
                .crear(request(LocalDate.now().plusDays(2), "07:00", "08:00"), CORREO))
                .isInstanceOf(ReservaConflictoException.class)
                .hasMessageContaining("salón");
    }

    @Test
    void crear_cruceDeUsuario_lanza409() {
        Usuario usuario = usuario(1);
        Espacio espacio = espacio(10, "DISPONIBLE");

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(10)).thenReturn(Optional.of(espacio));
        when(reservaRepository.existeCruceSolicitante(any(), any(), any())).thenReturn(true);

        assertThatThrownBy(() -> reservaService
                .crear(request(LocalDate.now().plusDays(2), "07:00", "08:00"), CORREO))
                .isInstanceOf(ReservaConflictoException.class)
                .hasMessageContaining("dos reservas");
    }

    //@HU-25 - mientras haya un cambio vigente la clase bloquea el salón
    //nuevo además del habitual: ninguna de las dos caras se puede reservar.
    @Test
    void crear_salonBloqueadoPorCambioVigente_lanza409() {
        Usuario usuario = usuario(1);
        Espacio nuevo = espacio(11, "DISPONIBLE");

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(espacioRepository.findById(11)).thenReturn(Optional.of(nuevo));
        when(disponibilidad.ocupados(eq(List.of(11)), any(), any(), any())).thenReturn(Set.of(11));

        ReservaRequest request = ReservaRequest.builder()
                .espacioId(11)
                .fecha(LocalDate.now().plusDays(2))
                .horaInicio(LocalTime.of(7, 0))
                .horaFin(LocalTime.of(8, 0))
                .descripcionEvento("Prueba de doble bloqueo")
                .build();

        assertThatThrownBy(() -> reservaService.crear(request, CORREO))
                .isInstanceOf(ReservaConflictoException.class)
                .hasMessageContaining("salón");
        verify(reservaRepository, never()).saveAndFlush(any(Reserva.class));
    }

    @Test
    void listarMisReservas_mapeaReservasDelUsuario() {
        Usuario usuario = usuario(1);
        Reserva reserva = reserva(7, usuario, espacio(10, "DISPONIBLE"),
                LocalDateTime.now().plusDays(2).withHour(7).withMinute(0));

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(reservaRepository.findMisReservas(1)).thenReturn(List.of(reserva));

        List<ReservaResponse> response = reservaService.listarMisReservas(CORREO);

        assertThat(response).hasSize(1);
        assertThat(response.get(0).getId()).isEqualTo(7);
        assertThat(response.get(0).getEstado()).isEqualTo("CONFIRMADA");
    }

    @Test
    void cancelar_reservaFutura_actualizaEstado() {
        Usuario usuario = usuario(1);
        Reserva reserva = reserva(7, usuario, espacio(10, "DISPONIBLE"),
                LocalDateTime.now().plusDays(2));

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(reservaRepository.findById(7)).thenReturn(Optional.of(reserva));
        when(reservaRepository.saveAndFlush(any(Reserva.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ReservaResponse response = reservaService.cancelar(7, CORREO);

        assertThat(response.getEstado()).isEqualTo("CANCELADA");
        assertThat(response.getCanceladaEn()).isNotNull();
        assertThat(reserva.getEstado()).isEqualTo("CANCELADA");
        verify(reservaMailQueueService).cancelarPendientesPorReserva(7);
        verify(reservaCorreoService).programarCancelacion(reserva);
    }

    @Test
    void cancelar_reservaAjena_lanza404() {
        Usuario usuario = usuario(1);
        Reserva reserva = reserva(7, usuario(2), espacio(10, "DISPONIBLE"),
                LocalDateTime.now().plusDays(2));

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(reservaRepository.findById(7)).thenReturn(Optional.of(reserva));

        assertThatThrownBy(() -> reservaService.cancelar(7, CORREO))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("Reserva no encontrada");
    }

    @Test
    void liberar_reservaEnCurso_actualizaEstado() {
        Usuario usuario = usuario(1);
        Reserva reserva = reserva(7, usuario, espacio(10, "DISPONIBLE"),
                LocalDateTime.now().minusMinutes(10));

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(reservaRepository.findById(7)).thenReturn(Optional.of(reserva));
        when(reservaRepository.saveAndFlush(any(Reserva.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ReservaResponse response = reservaService.liberar(7, CORREO);

        assertThat(response.getEstado()).isEqualTo("LIBERADA");
        assertThat(response.getLiberadaEn()).isNotNull();
        assertThat(reserva.getEstado()).isEqualTo("LIBERADA");
        assertThat(reserva.getLiberadaEn()).isNotNull();
        verify(reservaMailQueueService).cancelarPendientesPorReserva(7);
    }

    @Test
    void liberar_reservaFutura_lanza400() {
        Usuario usuario = usuario(1);
        Reserva reserva = reserva(7, usuario, espacio(10, "DISPONIBLE"),
                LocalDateTime.now().plusHours(1));

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(reservaRepository.findById(7)).thenReturn(Optional.of(reserva));

        assertThatThrownBy(() -> reservaService.liberar(7, CORREO))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("reservas en curso");
    }

    @Test
    void liberar_reservaPasada_lanza400() {
        Usuario usuario = usuario(1);
        Reserva reserva = reserva(7, usuario, espacio(10, "DISPONIBLE"),
                LocalDateTime.now().minusHours(2));
        reserva.setFin(LocalDateTime.now().minusHours(1));

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(reservaRepository.findById(7)).thenReturn(Optional.of(reserva));

        assertThatThrownBy(() -> reservaService.liberar(7, CORREO))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("finalizó");
    }

    @Test
    void cancelar_reservaPasada_lanza400() {
        Usuario usuario = usuario(1);
        Reserva reserva = reserva(7, usuario, espacio(10, "DISPONIBLE"),
                LocalDateTime.now().minusDays(1));

        when(usuarioRepository.findByCorreoInstitucional(CORREO)).thenReturn(Optional.of(usuario));
        when(reservaRepository.findById(7)).thenReturn(Optional.of(reserva));

        assertThatThrownBy(() -> reservaService.cancelar(7, CORREO))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("reservas futuras");
    }

    private ReservaRequest request(LocalDate fecha, String inicio, String fin) {
        return ReservaRequest.builder()
                .espacioId(10)
                .fecha(fecha)
                .horaInicio(LocalTime.parse(inicio))
                .horaFin(LocalTime.parse(fin))
                .descripcionEvento("  Clase de prueba  ")
                .build();
    }

    private Usuario usuario(Integer id) {
        return Usuario.builder()
                .id(id)
                .nombre("Estudiante")
                .correoInstitucional(CORREO)
                .sede(Sede.builder().id(1).nombre("Palmira").build())
                .build();
    }

    private Espacio espacio(Integer id, String estado) {
        Sede sede = Sede.builder().id(1).nombre("Palmira").build();
        Bloque bloque = Bloque.builder().id(1).nombre("Bloque A").sede(sede).build();
        Piso piso = Piso.builder().id(1).numero(1).bloque(bloque).build();
        TipoEspacio tipo = TipoEspacio.builder().id(1).nombre("Salón").build();

        return Espacio.builder()
                .id(id)
                .sede(sede)
                .piso(piso)
                .tipoEspacio(tipo)
                .codigo("301")
                .nombre("Salón 301")
                .estado(EstadoEspacio.valueOf(estado))
                .build();
    }

    private Reserva reserva(Integer id, Usuario usuario, Espacio espacio, LocalDateTime inicio) {
        return Reserva.builder()
                .id(id)
                .solicitante(usuario)
                .espacio(espacio)
                .inicio(inicio)
                .fin(inicio.plusHours(3))
                .descripcionEvento("Clase")
                .estado("CONFIRMADA")
                .creadaEn(LocalDateTime.now())
                .build();
    }
}
