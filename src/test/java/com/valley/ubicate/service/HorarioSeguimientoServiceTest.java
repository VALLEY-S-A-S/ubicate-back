package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.HorarioSeguimientoDtos.HorarioMiosResponse;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SeguimientoRequest;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SeguimientoResponse;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SesionMia;
import com.valley.ubicate.enums.EstadoSesionHorario;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.Matricula;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.GrupoRepository;
import com.valley.ubicate.repository.MatriculaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

//@esteban moreno
//pruebas unitarias de la pantalla "mis horarios": reemplazo de la seleccion
//de grupos, validaciones del PUT y estados temporales con el reloj fijado
@ExtendWith(MockitoExtension.class)
class HorarioSeguimientoServiceTest {

    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final String CORREO_ESTUDIANTE = "estudiante@correounivalle.edu.co";
    private static final String CORREO_DOCENTE = "docente@correounivalle.edu.co";

    @Mock
    private MatriculaRepository matriculas;
    @Mock
    private GrupoRepository grupos;
    @Mock
    private FranjaAcademicaRepository franjas;
    @Mock
    private AsignacionEspacioRepository asignaciones;
    @Mock
    private PeriodoAcademicoService periodos;
    @Mock
    private UsuarioRepository usuarios;
    @Mock
    private DisponibilidadEspacioService disponibilidad;
    @Captor
    private ArgumentCaptor<Iterable<Matricula>> nuevasMatriculas;

    private PeriodoAcademico periodo;

    @BeforeEach
    void preparar() {
        periodo = PeriodoAcademico.builder().id(3).nombre("2026-2")
                .fechaInicio(LocalDate.of(2026, 8, 3)).fechaFin(LocalDate.of(2026, 12, 18))
                .build();
    }

    //servicio con el reloj fijado en America/Bogota para controlar "hoy"
    private HorarioSeguimientoService nuevoServicio(Clock reloj) {
        return new HorarioSeguimientoService(matriculas, grupos, franjas,
                asignaciones, periodos, usuarios, disponibilidad, reloj);
    }

    private static Clock reloj(int anio, int mes, int dia, int hora, int minuto) {
        return Clock.fixed(LocalDateTime.of(anio, mes, dia, hora, minuto)
                .atZone(ZONA).toInstant(), ZONA);
    }

    private void responderEstudiante() {
        when(usuarios.findByCorreoInstitucional(CORREO_ESTUDIANTE))
                .thenReturn(Optional.of(usuario(CORREO_ESTUDIANTE, 7, "ESTUDIANTE")));
    }

    private static Usuario usuario(String correo, int id, String rol) {
        return Usuario.builder().id(id).nombre("Usuario " + id).correoInstitucional(correo)
                .rol(Rol.builder().nombre(rol).build()).build();
    }

    private Grupo grupo(int id) {
        return Grupo.builder().id(id).codigo("GRP-" + id).numeroGrupo("50")
                .asignatura(Asignatura.builder().id(1).codigo("111023C")
                        .nombre("MATEMÁTICAS BÁSICAS").build())
                .docente(Usuario.builder().id(9).nombre("EDWIN LOAIZA ACUÑA").build())
                .periodo(periodo).modalidad("PRESENCIAL").build();
    }

    private FranjaAcademica franja(Grupo g, int dia, String inicio, String fin) {
        return FranjaAcademica.builder().id(500).diaSemana(dia)
                .horaInicio(LocalTime.parse(inicio)).horaFin(LocalTime.parse(fin))
                .franja("AM").grupo(g).build();
    }

    // --- seleccion del estudiante (PUT) ---

    @Test
    void actualizarSeguimiento_reemplazaLaSeleccionDelPeriodo() {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(matriculas.findGruposSeguidos(7, 3)).thenReturn(List.of(101, 104));
        when(grupos.buscarEnPeriodo(eq(3), anyCollection()))
                .thenReturn(List.of(grupo(101), grupo(105)));

        SeguimientoResponse respuesta = nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .actualizarSeguimiento(CORREO_ESTUDIANTE, new SeguimientoRequest(List.of(101, 105)));

        assertThat(respuesta.grupoIds()).containsExactly(101, 105);
        assertThat(respuesta.total()).isEqualTo(2);
        verify(matriculas).eliminarSeguimiento(7, 3, Set.of(104));
        verify(matriculas).saveAll(nuevasMatriculas.capture());
        List<Matricula> guardadas = new ArrayList<>();
        nuevasMatriculas.getValue().forEach(guardadas::add);
        assertThat(guardadas).hasSize(1);
        assertThat(guardadas.get(0).getGrupo().getId()).isEqualTo(105);
        assertThat(guardadas.get(0).getEstudiante().getId()).isEqualTo(7);
    }

    @Test
    void actualizarSeguimiento_listaVacia_quitaTodosLosGrupos() {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(matriculas.findGruposSeguidos(7, 3)).thenReturn(List.of(101, 104));

        SeguimientoResponse respuesta = nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .actualizarSeguimiento(CORREO_ESTUDIANTE, new SeguimientoRequest(List.of()));

        assertThat(respuesta.grupoIds()).isEmpty();
        assertThat(respuesta.total()).isZero();
        verify(matriculas).eliminarSeguimiento(7, 3, Set.of(101, 104));
        verify(grupos, never()).buscarEnPeriodo(anyInt(), anyCollection());
        verify(matriculas, never()).saveAll(any());
    }

    @Test
    void actualizarSeguimiento_gruposDeOtroPeriodo_noEscribeNada() {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(matriculas.findGruposSeguidos(7, 3)).thenReturn(List.of());
        when(grupos.buscarEnPeriodo(eq(3), anyCollection())).thenReturn(List.of(grupo(101)));

        assertThatThrownBy(() -> nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .actualizarSeguimiento(CORREO_ESTUDIANTE, new SeguimientoRequest(List.of(101, 999))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("999");

        verify(matriculas, never()).eliminarSeguimiento(anyInt(), anyInt(), anyCollection());
        verify(matriculas, never()).saveAll(any());
    }

    @Test
    void actualizarSeguimiento_idsRepetidos_rechazaSinEscribir() {
        assertThatThrownBy(() -> nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .actualizarSeguimiento(CORREO_ESTUDIANTE, new SeguimientoRequest(List.of(101, 101))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("repetir");

        verifyNoInteractions(usuarios, periodos, matriculas, grupos, franjas, asignaciones);
    }

    @Test
    void actualizarSeguimiento_elementoNulo_rechaza() {
        assertThatThrownBy(() -> nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .actualizarSeguimiento(CORREO_ESTUDIANTE,
                        new SeguimientoRequest(Arrays.asList(101, null))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nulos");

        verifyNoInteractions(usuarios, periodos, matriculas, grupos, franjas, asignaciones);
    }

    @Test
    void actualizarSeguimiento_sinLista_rechaza() {
        assertThatThrownBy(() -> nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .actualizarSeguimiento(CORREO_ESTUDIANTE, new SeguimientoRequest(null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("grupoIds");

        verifyNoInteractions(usuarios, periodos, matriculas, grupos, franjas, asignaciones);
    }

    @Test
    void actualizarSeguimiento_sinPeriodo_respondeConflicto() {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .actualizarSeguimiento(CORREO_ESTUDIANTE, new SeguimientoRequest(List.of(101))))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));

        verifyNoInteractions(matriculas, grupos);
    }

    @Test
    void actualizarSeguimiento_docente_noPuedeGuardar() {
        when(usuarios.findByCorreoInstitucional(CORREO_DOCENTE))
                .thenReturn(Optional.of(usuario(CORREO_DOCENTE, 9, "DOCENTE")));

        assertThatThrownBy(() -> nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .actualizarSeguimiento(CORREO_DOCENTE, new SeguimientoRequest(List.of(101))))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

        verify(periodos, never()).vigente(any(LocalDate.class));
        verifyNoInteractions(matriculas, grupos);
    }

    // --- consulta del horario propio (GET) ---

    @Test
    void consultarMios_estudiante_devuelveSusSesionesEnCurso() {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(matriculas.findGruposSeguidos(7, 3)).thenReturn(List.of(101));
        when(franjas.findDelEstudianteDia(7, 3, 5))
                .thenReturn(List.of(franja(grupo(101), 5, "10:00", "12:00")));
        when(asignaciones.buscarPorPeriodo(3)).thenReturn(List.of());

        HorarioMiosResponse respuesta = nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .consultarMios(CORREO_ESTUDIANTE, null);

        assertThat(respuesta.diaSemana()).isEqualTo(5);
        assertThat(respuesta.periodo()).isEqualTo("2026-2");
        assertThat(respuesta.grupoIdsSeguimiento()).containsExactly(101);
        assertThat(respuesta.consultadoEn().getOffset()).isEqualTo(ZoneOffset.ofHours(-5));
        assertThat(respuesta.contenido()).hasSize(1);
        SesionMia sesion = respuesta.contenido().get(0);
        assertThat(sesion.grupoId()).isEqualTo(101);
        assertThat(sesion.grupo()).isEqualTo("50");
        assertThat(sesion.codigoGrupo()).isEqualTo("GRP-101");
        assertThat(sesion.asignatura()).isEqualTo("MATEMÁTICAS BÁSICAS");
        assertThat(sesion.diaNombre()).isEqualTo("Viernes");
        assertThat(sesion.horaInicio()).isEqualTo(LocalTime.of(10, 0));
        assertThat(sesion.horaFin()).isEqualTo(LocalTime.of(12, 0));
        assertThat(sesion.estado()).isEqualTo(EstadoSesionHorario.EN_CURSO);
        assertThat(sesion.periodo()).isEqualTo("2026-2");
        assertThat(sesion.sede()).isNull();
        assertThat(sesion.salon()).isNull();
    }

    @Test
    void consultarMios_franjaConAsignacion_traeLaUbicacion() {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(matriculas.findGruposSeguidos(7, 3)).thenReturn(List.of(101));
        FranjaAcademica sesion = franja(grupo(101), 5, "10:00", "12:00");
        when(franjas.findDelEstudianteDia(7, 3, 5)).thenReturn(List.of(sesion));
        Espacio espacio = Espacio.builder().id(2).codigo("109")
                .sede(Sede.builder().id(1).nombre("Palmira").build())
                .piso(Piso.builder().id(3).numero(1)
                        .bloque(Bloque.builder().id(4).nombre("Bloque A").build()).build())
                .build();
        when(asignaciones.buscarPorPeriodo(3)).thenReturn(List.of(
                AsignacionEspacio.builder().id(50).franja(sesion).espacio(espacio)
                        .vigenteDesde(LocalDate.of(2026, 8, 3))
                        .vigenteHasta(LocalDate.of(2026, 12, 18)).build()));

        SesionMia sesionMia = nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .consultarMios(CORREO_ESTUDIANTE, 5).contenido().get(0);

        assertThat(sesionMia.sede()).isEqualTo("Palmira");
        assertThat(sesionMia.salon()).isEqualTo("109");
        assertThat(sesionMia.bloque()).isEqualTo("Bloque A");
        assertThat(sesionMia.piso()).isEqualTo(1);
    }

    @Test
    void consultarMios_estudianteSinGrupos_devuelveListasVacias() {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(matriculas.findGruposSeguidos(7, 3)).thenReturn(List.of());
        when(franjas.findDelEstudianteDia(7, 3, 5)).thenReturn(List.of());
        when(asignaciones.buscarPorPeriodo(3)).thenReturn(List.of());

        HorarioMiosResponse respuesta = nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .consultarMios(CORREO_ESTUDIANTE, null);

        assertThat(respuesta.contenido()).isEmpty();
        assertThat(respuesta.grupoIdsSeguimiento()).isEmpty();
    }

    @Test
    void consultarMios_docente_veSusGruposSinSeguimiento() {
        when(usuarios.findByCorreoInstitucional(CORREO_DOCENTE))
                .thenReturn(Optional.of(usuario(CORREO_DOCENTE, 9, "DOCENTE")));
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(franjas.findDelDocenteDia(9, 3, 5))
                .thenReturn(List.of(franja(grupo(101), 5, "07:00", "09:00")));
        when(asignaciones.buscarPorPeriodo(3)).thenReturn(List.of());

        HorarioMiosResponse respuesta = nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .consultarMios(CORREO_DOCENTE, 5);

        assertThat(respuesta.grupoIdsSeguimiento()).isEmpty();
        assertThat(respuesta.contenido()).hasSize(1);
        assertThat(respuesta.contenido().get(0).estado()).isEqualTo(EstadoSesionHorario.FINALIZADA);
        verify(matriculas, never()).findGruposSeguidos(anyInt(), anyInt());
        verify(franjas, never()).findDelEstudianteDia(anyInt(), anyInt(), anyInt());
    }

    @Test
    void consultarMios_sinPeriodo_devuelveVacio() {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.empty());

        HorarioMiosResponse respuesta = nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .consultarMios(CORREO_ESTUDIANTE, null);

        assertThat(respuesta.diaSemana()).isEqualTo(5);
        assertThat(respuesta.periodo()).isNull();
        assertThat(respuesta.consultadoEn()).isNotNull();
        assertThat(respuesta.grupoIdsSeguimiento()).isEmpty();
        assertThat(respuesta.contenido()).isEmpty();
        verifyNoInteractions(matriculas, franjas, asignaciones, grupos);
    }

    @Test
    void consultarMios_diaFueraDeRango_rechaza() {
        responderEstudiante();

        assertThatThrownBy(() -> nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .consultarMios(CORREO_ESTUDIANTE, 9))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("diaSemana");

        verifyNoInteractions(periodos, matriculas, franjas, asignaciones);
    }

    @Test
    void consultarMios_rolNoPermitido_prohibido() {
        when(usuarios.findByCorreoInstitucional("tecnico@correounivalle.edu.co"))
                .thenReturn(Optional.of(usuario("tecnico@correounivalle.edu.co", 8, "TECNICO")));

        assertThatThrownBy(() -> nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .consultarMios("tecnico@correounivalle.edu.co", 5))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

        verifyNoInteractions(periodos, matriculas, franjas, asignaciones);
    }

    @Test
    void consultarMios_usuarioInexistente_noEncontrado() {
        when(usuarios.findByCorreoInstitucional("nadie@correounivalle.edu.co"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .consultarMios("nadie@correounivalle.edu.co", 5))
                .isInstanceOf(RecursoNoEncontradoException.class);

        verifyNoInteractions(periodos, matriculas, franjas, asignaciones);
    }

    // --- estados temporales con el reloj fijado ---

    private EstadoSesionHorario estadoDe(int hora, int minuto) {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(matriculas.findGruposSeguidos(7, 3)).thenReturn(List.of(101));
        when(franjas.findDelEstudianteDia(7, 3, 5))
                .thenReturn(List.of(franja(grupo(101), 5, "10:00", "12:00")));
        when(asignaciones.buscarPorPeriodo(3)).thenReturn(List.of());

        return nuevoServicio(reloj(2026, 11, 20, hora, minuto))
                .consultarMios(CORREO_ESTUDIANTE, 5)
                .contenido().get(0).estado();
    }

    @Test
    void estado_antesDeInicio_esProxima() {
        assertThat(estadoDe(9, 59)).isEqualTo(EstadoSesionHorario.PROXIMA);
    }

    @Test
    void estado_enInicioExacto_esEnCurso() {
        assertThat(estadoDe(10, 0)).isEqualTo(EstadoSesionHorario.EN_CURSO);
    }

    @Test
    void estado_justoAntesDeFin_esEnCurso() {
        assertThat(estadoDe(11, 59)).isEqualTo(EstadoSesionHorario.EN_CURSO);
    }

    @Test
    void estado_enFinExacto_esFinalizada() {
        assertThat(estadoDe(12, 0)).isEqualTo(EstadoSesionHorario.FINALIZADA);
    }

    @Test
    void consultarMios_otroDia_esProgramada() {
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(matriculas.findGruposSeguidos(7, 3)).thenReturn(List.of(101));
        when(franjas.findDelEstudianteDia(7, 3, 6))
                .thenReturn(List.of(franja(grupo(101), 6, "10:00", "12:00")));
        when(asignaciones.buscarPorPeriodo(3)).thenReturn(List.of());

        HorarioMiosResponse respuesta = nuevoServicio(reloj(2026, 11, 20, 10, 30))
                .consultarMios(CORREO_ESTUDIANTE, 6);

        assertThat(respuesta.diaSemana()).isEqualTo(6);
        assertThat(respuesta.contenido().get(0).estado())
                .isEqualTo(EstadoSesionHorario.PROGRAMADA);
    }

    @Test
    void consultarMios_sinDia_cuentaElDiaDeBogota() {
        //2026-11-21 04:30 UTC sigue siendo viernes 20 de noviembre en Bogota
        Clock enUtc = Clock.fixed(
                LocalDateTime.of(2026, 11, 21, 4, 30).atZone(ZoneId.of("UTC")).toInstant(),
                ZoneId.of("UTC"));
        responderEstudiante();
        when(periodos.vigente(any(LocalDate.class))).thenReturn(Optional.of(periodo));
        when(matriculas.findGruposSeguidos(7, 3)).thenReturn(List.of(101));
        when(franjas.findDelEstudianteDia(7, 3, 5))
                .thenReturn(List.of(franja(grupo(101), 5, "10:00", "12:00")));
        when(asignaciones.buscarPorPeriodo(3)).thenReturn(List.of());

        HorarioMiosResponse respuesta = nuevoServicio(enUtc).consultarMios(CORREO_ESTUDIANTE, null);

        assertThat(respuesta.diaSemana()).isEqualTo(5);
        assertThat(respuesta.consultadoEn().toLocalDateTime())
                .isEqualTo(LocalDateTime.of(2026, 11, 20, 23, 30));
        assertThat(respuesta.consultadoEn().getOffset()).isEqualTo(ZoneOffset.ofHours(-5));
        assertThat(respuesta.contenido().get(0).estado())
                .isEqualTo(EstadoSesionHorario.FINALIZADA);
    }
}
