package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.dto.CambioPuntualAulaDtos.FinalizarClaseResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.OcupacionEspacio;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.OcupacionEspacioRepository;
import com.valley.ubicate.repository.UsuarioRepository;

//@feat/close-space-teacher - reglas de finalizar clase: solo el docente dueño,
//solo en curso, salón efectivo y aviso inmediato de aseo sin duplicar.
@ExtendWith(MockitoExtension.class)
class FinalizarClaseServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    // 2026-12-01 es martes (diaSemana 2); la franja es 08:00-10:00.
    private static final LocalDate FECHA = LocalDate.of(2026, 12, 1);
    private static final LocalTime HORA_INICIO = LocalTime.of(8, 0);
    private static final LocalTime HORA_FIN = LocalTime.of(10, 0);
    private static final String CORREO = "docente@correounivalle.edu.co";
    private static final Integer FRANJA_ID = 55;

    @Mock
    private UsuarioRepository usuarios;

    @Mock
    private FranjaAcademicaRepository franjas;

    @Mock
    private AsignacionEspacioRepository asignaciones;

    @Mock
    private OcupacionEspacioRepository ocupaciones;

    @Mock
    private DisponibilidadEspacioService disponibilidad;

    @Mock
    private AseoNotificacionService aseoNotificacion;

    private FinalizarClaseService servicio(LocalDateTime ahora) {
        return new FinalizarClaseService(usuarios, franjas, asignaciones, ocupaciones,
                disponibilidad, aseoNotificacion, Clock.fixed(ahora.atZone(ZONA).toInstant(), ZONA));
    }

    @Test
    void finalizar_claseEnCurso_guardaOcupacionYNotifica() {
        FranjaAcademica franja = franjaConDocente(3, true);
        AsignacionEspacio asignacion = asignacion(franja);
        Espacio espacio = espacio(101);
        stubDocenteYFranja(franja);
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion));
        when(disponibilidad.espacioEfectivo(franja, FECHA, asignacion)).thenReturn(espacio);
        when(ocupaciones.existsByFranjaIdAndInicio(FRANJA_ID, LocalDateTime.of(FECHA, HORA_INICIO)))
                .thenReturn(false);
        when(ocupaciones.save(any(OcupacionEspacio.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        FinalizarClaseResponse respuesta = servicio(LocalDateTime.of(2026, 12, 1, 9, 0))
                .finalizar(CORREO, FRANJA_ID);

        assertThat(respuesta.franjaId()).isEqualTo(FRANJA_ID);
        assertThat(respuesta.fechaClase()).isEqualTo(FECHA);
        assertThat(respuesta.salon()).isEqualTo("Espacio 101");
        assertThat(respuesta.mensaje()).contains("Clase finalizada");

        ArgumentCaptor<OcupacionEspacio> captor = ArgumentCaptor.forClass(OcupacionEspacio.class);
        verify(ocupaciones).save(captor.capture());
        OcupacionEspacio guardada = captor.getValue();
        assertThat(guardada.getEstado()).isEqualTo("FINALIZADA");
        assertThat(guardada.getFranja()).isEqualTo(franja);
        assertThat(guardada.getEspacio()).isEqualTo(espacio);
        assertThat(guardada.getInicio()).isEqualTo(LocalDateTime.of(FECHA, HORA_INICIO));
        assertThat(guardada.getFin()).isEqualTo(LocalDateTime.of(FECHA, HORA_FIN));
        assertThat(guardada.getFinalizadaEn()).isNotNull();

        verify(aseoNotificacion).notificarClaseFinalizadaPorDocente(guardada);
    }

    @Test
    void finalizar_antesDeIniciar_lanzaNoIniciada() {
        stubDocenteYFranja(franjaConDocente(3, true));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 7, 0))
                .finalizar(CORREO, FRANJA_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.CLASE_NO_INICIADA));
    }

    @Test
    void finalizar_despuesDeTerminar_lanzaYaFinalizada() {
        stubDocenteYFranja(franjaConDocente(3, true));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 10, 0))
                .finalizar(CORREO, FRANJA_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.CLASE_YA_FINALIZADA));
    }

    @Test
    void finalizar_otroDocente_lanzaNoPertenece() {
        stubDocenteYFranja(franjaConDocente(99, true));

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 9, 0))
                .finalizar(CORREO, FRANJA_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo())
                                .isEqualTo(CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE));
    }

    @Test
    void finalizar_yaFinalizada_noDuplicaAviso() {
        FranjaAcademica franja = franjaConDocente(3, true);
        AsignacionEspacio asignacion = asignacion(franja);
        stubDocenteYFranja(franja);
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of(asignacion));
        when(disponibilidad.espacioEfectivo(franja, FECHA, asignacion)).thenReturn(espacio(101));
        when(ocupaciones.existsByFranjaIdAndInicio(eq(FRANJA_ID), any(LocalDateTime.class)))
                .thenReturn(true);

        FinalizarClaseResponse respuesta = servicio(LocalDateTime.of(2026, 12, 1, 9, 0))
                .finalizar(CORREO, FRANJA_ID);

        assertThat(respuesta.mensaje()).contains("ya fue finalizada");
        verify(ocupaciones, never()).save(any(OcupacionEspacio.class));
        verify(aseoNotificacion, never()).notificarClaseFinalizadaPorDocente(any());
    }

    @Test
    void finalizar_sinSalon_lanzaSinSalon() {
        stubDocenteYFranja(franjaConDocente(3, true));
        when(asignaciones.findVigentesDeFranja(FRANJA_ID, FECHA)).thenReturn(List.of());

        assertThatThrownBy(() -> servicio(LocalDateTime.of(2026, 12, 1, 9, 0))
                .finalizar(CORREO, FRANJA_ID))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.CLASE_SIN_SALON));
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

    private AsignacionEspacio asignacion(FranjaAcademica franja) {
        return AsignacionEspacio.builder()
                .id(7)
                .franja(franja)
                .espacio(espacio(101))
                .vigenteDesde(LocalDate.of(2026, 8, 1))
                .vigenteHasta(LocalDate.of(2026, 12, 15))
                .build();
    }

    private Espacio espacio(int id) {
        return Espacio.builder()
                .id(id)
                .nombre("Espacio " + id)
                .estado(EstadoEspacio.DISPONIBLE)
                .tipoEspacio(TipoEspacio.builder().id(1).nombre("Salón").build())
                .sede(Sede.builder().id(1).nombre("Palmira").build())
                .build();
    }
}
