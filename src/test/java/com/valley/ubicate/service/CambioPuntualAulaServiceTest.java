package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.enums.TipoEventoCambioAula;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.CambioPuntualAula;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.CambioPuntualAulaRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

//@HU-25 - reglas del cambio puntual: propiedad de la franja, próxima
//ocurrencia en America/Bogota, elegibilidad del salón destino y registro de
//los eventos CAMBIO/CANCELACION sin tocar la asignación habitual.
@ExtendWith(MockitoExtension.class)
class CambioPuntualAulaServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    // 2026-12-01 es martes (diaSemana 2); la franja es 08:00-10:00
    private static final LocalDate FECHA = LocalDate.of(2026, 12, 1);
    private static final LocalTime HORA_INICIO = LocalTime.of(8, 0);
    private static final LocalTime HORA_FIN = LocalTime.of(10, 0);
    private static final String CORREO = "docente@correounivalle.edu.co";
    private static final Integer FRANJA_ID = 55;
    private static final Integer DESTINO_ID = 213;

    @Mock
    private UsuarioRepository usuarios;

    @Mock
    private FranjaAcademicaRepository franjas;

    @Mock
    private AsignacionEspacioRepository asignaciones;

    @Mock
    private EspacioRepository espacios;

    @Mock
    private CambioPuntualAulaRepository cambios;

    @Mock
    private ReservaRepository reservas;

    @Mock
    private PeriodoAcademicoService periodos;

    @Mock
    private org.springframework.context.ApplicationEventPublisher publicador;

    private CambioPuntualAulaService servicio(LocalDateTime ahora) {
        var disponibilidad = new DisponibilidadEspacioService(asignaciones, reservas, cambios);
        return new CambioPuntualAulaService(usuarios, franjas, asignaciones, espacios,
                cambios, disponibilidad, periodos, publicador,
                Clock.fixed(ahora.atZone(ZONA).toInstant(), ZONA));
    }

    @Test
    void cambiar_claseFutura_guardaEventoSinTocarLaAsignacion() {
        stubDocenteYFranja();
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion()));
        when(espacios.findById(DESTINO_ID)).thenReturn(Optional.of(espacio(213, "Salón", 1,
                EstadoEspacio.DISPONIBLE)));
        when(cambios.findTopByFranjaIdAndFechaClaseOrderByIdDesc(FRANJA_ID, FECHA))
                .thenReturn(Optional.empty());
        when(cambios.findCambiosVigentes(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());
        when(cambios.saveAndFlush(any(CambioPuntualAula.class)))
                .thenAnswer(inv -> {
                    CambioPuntualAula evento = inv.getArgument(0);
                    evento.setId(9);
                    return evento;
                });

        CambioPuntualAula evento = servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID);

        assertThat(evento.getId()).isEqualTo(9);
        assertThat(evento.getTipoEvento()).isEqualTo(TipoEventoCambioAula.CAMBIO);
        assertThat(evento.getFechaClase()).isEqualTo(FECHA);
        assertThat(evento.getEspacioHabitual().getId()).isEqualTo(101);
        assertThat(evento.getEspacioAnterior().getId()).isEqualTo(101);
        assertThat(evento.getEspacioNuevo().getId()).isEqualTo(213);
        // candado en orden estable de ids
        verify(espacios).bloquearPorIds(List.of(101, 213));
        // la asignación recurrente no se modifica
        verify(asignaciones, never()).save(any(AsignacionEspacio.class));
        verify(asignaciones, never()).delete(any(AsignacionEspacio.class));
    }

    @Test
    void cambiar_justoAntesDelInicio_usaLaFechaDeHoy() {
        stubDocenteYFranja();
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion()));
        when(espacios.findById(DESTINO_ID)).thenReturn(Optional.of(espacio(213, "Salón", 1,
                EstadoEspacio.DISPONIBLE)));
        when(cambios.findTopByFranjaIdAndFechaClaseOrderByIdDesc(FRANJA_ID, FECHA))
                .thenReturn(Optional.empty());
        when(cambios.findCambiosVigentes(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());
        when(cambios.saveAndFlush(any(CambioPuntualAula.class))).thenAnswer(inv -> inv.getArgument(0));

        CambioPuntualAula evento = servicio(LocalDateTime.of(2026, 12, 1, 7, 59))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID);

        assertThat(evento.getFechaClase()).isEqualTo(FECHA);
    }

    @Test
    void cambiar_justoDespuesDelInicio_lanzaClaseYaIniciada() {
        stubDocenteYFranja();

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 8, 1))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.CLASE_YA_INICIADA));
        verify(cambios, never()).saveAndFlush(any(CambioPuntualAula.class));
    }

    @Test
    void cambiar_enElInicioExacto_lanzaClaseYaIniciada() {
        stubDocenteYFranja();

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 8, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.CLASE_YA_INICIADA));
    }

    @Test
    void cambiar_claseDeOtroDocente_lanza403() {
        stubDocenteYFranja(franjaConDocente(99, true));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class, e -> assertThat(e.getCodigo())
                        .isEqualTo(CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE));
    }

    @Test
    void cambiar_franjaRetirada_lanzaFranjaNoVigente() {
        stubDocenteYFranja(franjaConDocente(3, false));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.FRANJA_NO_VIGENTE));
    }

    @Test
    void cambiar_claseSinSalonAsignado_lanzaClaseSinSalon() {
        stubDocenteYFranja();
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of());

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.CLASE_SIN_SALON));
    }

    @Test
    void cambiar_salonDeOtraSede_lanzaSedeIncorrecta() {
        stubDocenteYFranja();
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion()));
        when(espacios.findById(DESTINO_ID)).thenReturn(Optional.of(espacio(213, "Salón", 99,
                EstadoEspacio.DISPONIBLE)));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.SEDE_INCORRECTA));
    }

    @Test
    void cambiar_salonDeshabilitado_lanzaSalonNoHabilitado() {
        stubDocenteYFranja();
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion()));
        when(espacios.findById(DESTINO_ID)).thenReturn(Optional.of(espacio(213, "Salón", 1,
                EstadoEspacio.DESHABILITADO)));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.SALON_NO_HABILITADO));
    }

    @Test
    void cambiar_aSalaDeSistemas_lanzaRequiereFormulario() {
        stubDocenteYFranja();
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion()));
        when(espacios.findById(DESTINO_ID)).thenReturn(Optional.of(espacio(213, "Sala de sistemas", 1,
                EstadoEspacio.DISPONIBLE)));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class, e -> assertThat(e.getCodigo())
                        .isEqualTo(CodigoErrorAula.REQUIERE_FORMULARIO_SALA_SISTEMAS));
        verify(cambios, never()).saveAndFlush(any(CambioPuntualAula.class));
    }

    @Test
    void cambiar_aSalaDeSistemasOcupadaNoAbreElFormulario() {
        stubDocenteYFranja();
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion()));
        when(espacios.findById(DESTINO_ID)).thenReturn(Optional.of(espacio(213, "Sala de sistemas", 1,
                EstadoEspacio.DISPONIBLE)));
        when(asignaciones.findEspaciosOcupadosPorClases(any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(DESTINO_ID));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.SALON_NO_DISPONIBLE))
                .hasMessage("Salón no disponible");
        verify(cambios, never()).saveAndFlush(any(CambioPuntualAula.class));
    }

    @Test
    void cambiar_salonOcupado_lanzaSalonNoDisponible() {
        stubDocenteYFranja();
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion()));
        when(espacios.findById(DESTINO_ID)).thenReturn(Optional.of(espacio(213, "Salón", 1,
                EstadoEspacio.DISPONIBLE)));
        when(asignaciones.findEspaciosOcupadosPorClases(any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(DESTINO_ID));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.SALON_NO_DISPONIBLE))
                .hasMessage("Salón no disponible");
        verify(cambios, never()).saveAndFlush(any(CambioPuntualAula.class));
    }

    @Test
    void cambiar_variasVeces_conservaElHistorialYSuSalida() {
        stubDocenteYFranja();
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion()));
        when(espacios.findById(DESTINO_ID)).thenReturn(Optional.of(espacio(213, "Salón", 1,
                EstadoEspacio.DISPONIBLE)));
        when(cambios.findTopByFranjaIdAndFechaClaseOrderByIdDesc(FRANJA_ID, FECHA))
                .thenReturn(Optional.of(eventoPrevio(150)));
        when(cambios.findCambiosVigentes(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());
        when(cambios.saveAndFlush(any(CambioPuntualAula.class))).thenAnswer(inv -> inv.getArgument(0));

        CambioPuntualAula evento = servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cambiar(CORREO, FRANJA_ID, DESTINO_ID);

        // el salón anterior del evento es el que estaba vigente, no el habitual
        assertThat(evento.getEspacioAnterior().getId()).isEqualTo(150);
        assertThat(evento.getEspacioHabitual().getId()).isEqualTo(101);
        assertThat(evento.getEspacioNuevo().getId()).isEqualTo(213);
        // el historial no se borra: solo se agrega un evento más
        verify(cambios, never()).delete(any(CambioPuntualAula.class));
    }

    @Test
    void cancelar_sinCambioVigente_lanzaNoVigente() {
        stubDocenteYFranja();
        when(cambios.findTopByFranjaIdAndFechaClaseOrderByIdDesc(FRANJA_ID, FECHA))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cancelar(CORREO, FRANJA_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class, e -> assertThat(e.getCodigo())
                        .isEqualTo(CodigoErrorAula.CAMBIO_PUNTUAL_NO_VIGENTE));
    }

    @Test
    void cancelar_yaCancelado_lanzaNoVigente() {
        stubDocenteYFranja();
        when(cambios.findTopByFranjaIdAndFechaClaseOrderByIdDesc(FRANJA_ID, FECHA))
                .thenReturn(Optional.of(eventoCancelado()));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cancelar(CORREO, FRANJA_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class, e -> assertThat(e.getCodigo())
                        .isEqualTo(CodigoErrorAula.CAMBIO_PUNTUAL_NO_VIGENTE));
    }

    @Test
    void cancelar_conCambioVigente_registraCancelacionSinTocarLaAsignacion() {
        stubDocenteYFranja();
        when(cambios.findTopByFranjaIdAndFechaClaseOrderByIdDesc(FRANJA_ID, FECHA))
                .thenReturn(Optional.of(eventoPrevio(150)));
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion()));
        when(cambios.saveAndFlush(any(CambioPuntualAula.class)))
                .thenAnswer(inv -> {
                    CambioPuntualAula evento = inv.getArgument(0);
                    evento.setId(10);
                    return evento;
                });

        CambioPuntualAula evento = servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .cancelar(CORREO, FRANJA_ID);

        assertThat(evento.getId()).isEqualTo(10);
        assertThat(evento.getTipoEvento()).isEqualTo(TipoEventoCambioAula.CANCELACION);
        assertThat(evento.getFechaClase()).isEqualTo(FECHA);
        assertThat(evento.getEspacioHabitual().getId()).isEqualTo(101);
        // se libera el salón nuevo, que queda registrado en el evento
        assertThat(evento.getEspacioNuevo().getId()).isEqualTo(150);
        verify(espacios).bloquearPorIds(List.of(101, 150));
        verify(asignaciones, never()).save(any(AsignacionEspacio.class));
        verify(asignaciones, never()).delete(any(AsignacionEspacio.class));
    }

    private void stubDocenteYFranja() {
        stubDocenteYFranja(franjaConDocente(3, true));
    }

    private void stubDocenteYFranja(FranjaAcademica franja) {
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(docente()));
        when(franjas.findById(FRANJA_ID)).thenReturn(Optional.of(franja));
    }

    private Usuario docente() {
        return Usuario.builder()
                .id(3)
                .nombre("Andrea Valle")
                .correoInstitucional(CORREO)
                .rol(Rol.builder().nombre("DOCENTE").build())
                .build();
    }

    private FranjaAcademica franjaConDocente(int idDocente, boolean activa) {
        Usuario docente = Usuario.builder().id(idDocente).nombre("Docente").build();
        Grupo grupo = Grupo.builder().id(8).docente(docente).build();
        return FranjaAcademica.builder()
                .id(FRANJA_ID)
                .grupo(grupo)
                .diaSemana(2)
                .horaInicio(HORA_INICIO)
                .horaFin(HORA_FIN)
                .activa(activa)
                .build();
    }

    private AsignacionEspacio asignacion() {
        return AsignacionEspacio.builder()
                .id(7)
                .franja(franjaConDocente(3, true))
                .espacio(espacio(101, "Salón", 1, EstadoEspacio.DISPONIBLE))
                .vigenteDesde(LocalDate.of(2026, 8, 1))
                .vigenteHasta(LocalDate.of(2026, 12, 15))
                .build();
    }

    private CambioPuntualAula eventoPrevio(int salonDelete) {
        return CambioPuntualAula.builder()
                .id(150)
                .franja(franjaConDocente(3, true))
                .fechaClase(FECHA)
                .tipoEvento(TipoEventoCambioAula.CAMBIO)
                .espacioHabitual(espacio(101, "Salón", 1, EstadoEspacio.DISPONIBLE))
                .espacioNuevo(espacio(salonDelete, "Salón", 1, EstadoEspacio.DISPONIBLE))
                .espacioAnterior(espacio(101, "Salón", 1, EstadoEspacio.DISPONIBLE))
                .build();
    }

    private CambioPuntualAula eventoCancelado() {
        CambioPuntualAula evento = eventoPrevio(150);
        evento.setTipoEvento(TipoEventoCambioAula.CANCELACION);
        return evento;
    }

    private Espacio espacio(int id, String tipo, int sedeId, EstadoEspacio estado) {
        return Espacio.builder()
                .id(id)
                .nombre("Espacio " + id)
                .estado(estado)
                .tipoEspacio(TipoEspacio.builder().id(1).nombre(tipo).build())
                .sede(Sede.builder().id(sedeId).nombre(sedeId == 1 ? "Palmira" : "Cali").build())
                .build();
    }
}
