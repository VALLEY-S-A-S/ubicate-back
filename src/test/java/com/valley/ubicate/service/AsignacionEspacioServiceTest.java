package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.AsignacionCambioRequest;
import com.valley.ubicate.dto.GuardarAsignacionesRequest;
import com.valley.ubicate.dto.GuardarAsignacionesResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Programa;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class AsignacionEspacioServiceTest {

    private static final Integer PERIODO_ID = 1;
    private static final String CORREO_ADMIN = "admin@correounivalle.edu.co";

    @Mock
    private AsignacionEspacioRepository asignacionEspacioRepository;

    @Mock
    private FranjaAcademicaRepository franjaAcademicaRepository;

    @Mock
    private EspacioRepository espacioRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PeriodoAcademicoService periodoAcademicoService;

    @Mock
    private DisponibilidadEspacioService disponibilidad;

    @InjectMocks
    private AsignacionEspacioService asignacionEspacioService;

    @Test
    void guardar_creaAsignacionConVigenciaDelPeriodoYAdministrador() {
        stubContexto();
        when(franjaAcademicaRepository.findById(10)).thenReturn(Optional.of(franja(10)));
        when(espacioRepository.findById(20)).thenReturn(Optional.of(espacio()));
        when(asignacionEspacioRepository.existsByFranjaId(10)).thenReturn(false);

        GuardarAsignacionesResponse response = asignacionEspacioService.guardar(
                request(List.of(cambio(10, 20)), List.of()), CORREO_ADMIN);

        ArgumentCaptor<AsignacionEspacio> captor =
                ArgumentCaptor.forClass(AsignacionEspacio.class);
        verify(asignacionEspacioRepository).save(captor.capture());
        AsignacionEspacio asignacion = captor.getValue();

        assertThat(asignacion.getFranja().getId()).isEqualTo(10);
        assertThat(asignacion.getEspacio().getId()).isEqualTo(20);
        assertThat(asignacion.getAsignadoPor().getCorreoInstitucional()).isEqualTo(CORREO_ADMIN);
        assertThat(asignacion.getVigenteDesde()).isEqualTo(periodo().getFechaInicio());
        assertThat(asignacion.getVigenteHasta()).isEqualTo(periodo().getFechaFin());
        assertThat(response.getCreadas()).isEqualTo(1);
        assertThat(response.getEliminadas()).isZero();
    }

    @Test
    void guardar_eliminaAsignacionDevueltaAlPanel() {
        stubContexto();
        AsignacionEspacio asignacion = asignacion(100, franja(10), espacio());
        when(asignacionEspacioRepository.findById(100)).thenReturn(Optional.of(asignacion));

        GuardarAsignacionesResponse response = asignacionEspacioService.guardar(
                request(List.of(), List.of(100)), CORREO_ADMIN);

        verify(asignacionEspacioRepository).delete(asignacion);
        assertThat(response.getEliminadas()).isEqualTo(1);
        assertThat(response.getCreadas()).isZero();
    }

    @Test
    void guardar_franjaYaAsignada_retornaConflicto() {
        stubContexto();
        when(franjaAcademicaRepository.findById(10)).thenReturn(Optional.of(franja(10)));
        when(asignacionEspacioRepository.existsByFranjaId(10)).thenReturn(true);

        assertThatThrownBy(() -> asignacionEspacioService.guardar(
                request(List.of(cambio(10, 20)), List.of()), CORREO_ADMIN))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void guardar_espacioOcupado_retornaConflicto() {
        stubContexto();
        when(franjaAcademicaRepository.findById(10)).thenReturn(Optional.of(franja(10)));
        when(espacioRepository.findById(20)).thenReturn(Optional.of(espacio()));
        when(asignacionEspacioRepository.existsByFranjaId(10)).thenReturn(false);
        when(disponibilidad.bloqueosNoAcademicos(any(), any(), any(), any(), any()))
                .thenReturn(java.util.Set.of(20));

        assertThatThrownBy(() -> asignacionEspacioService.guardar(
                request(List.of(cambio(10, 20)), List.of()), CORREO_ADMIN))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void guardar_conClaseSolapada_enElMismoEspacio_permite() {
        stubContexto();
        when(franjaAcademicaRepository.findById(10)).thenReturn(Optional.of(franja(10)));
        when(espacioRepository.findById(20)).thenReturn(Optional.of(espacio()));
        when(asignacionEspacioRepository.existsByFranjaId(10)).thenReturn(false);

        GuardarAsignacionesResponse response = asignacionEspacioService.guardar(
                request(List.of(cambio(10, 20)), List.of()), CORREO_ADMIN);

        //las clases del horario oficial no bloquean: solo los bloqueos duros
        assertThat(response.getCreadas()).isEqualTo(1);
        verify(disponibilidad, never()).ocupados(any(), any(), any(), any());
        verify(disponibilidad).bloqueosNoAcademicos(any(), any(), any(), any(), any());
    }

    @Test
    void candidatos_clasificaLibreYConSolapamiento() {
        stubContexto();
        when(franjaAcademicaRepository.findById(10)).thenReturn(Optional.of(franja(10)));
        when(espacioRepository.filtrarEspaciosParaHorario(1, null, null, null, null))
                .thenReturn(List.of(espacioCon(30, "CANCHA CUB."), espacioCon(20, "Aula 102")));
        when(disponibilidad.bloqueosNoAcademicos(any(), any(), any(), any(), any()))
                .thenReturn(java.util.Set.of());
        when(asignacionEspacioRepository.findClasesSolapadas(
                any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(asignacion(55, 30)));

        var candidatos = asignacionEspacioService.candidatos(10, 1, CORREO_ADMIN);

        assertThat(candidatos.franjaId()).isEqualTo(10);
        assertThat(candidatos.candidatos()).hasSize(2);
        //el orden es alfabético por nombre del espacio
        var aula = candidatos.candidatos().get(0);
        assertThat(aula.espacioId()).isEqualTo(20);
        assertThat(aula.estado()).isEqualTo("LIBRE");
        assertThat(aula.conflictos()).isEmpty();
        var cancha = candidatos.candidatos().get(1);
        assertThat(cancha.espacioId()).isEqualTo(30);
        assertThat(cancha.estado()).isEqualTo("SOLAPAMIENTO_ACADEMICO");
        assertThat(cancha.conflictos()).hasSize(1);
        assertThat(cancha.conflictos().get(0).franjaId()).isEqualTo(55);
        assertThat(cancha.conflictos().get(0).asignatura()).isEqualTo("Programación Orientada a Objetos");
        assertThat(cancha.conflictos().get(0).docente()).isEqualTo("Andrea Valle");
    }

    @Test
    void candidatos_omiteEspaciosBloqueadosYDeshabilitados() {
        stubContexto();
        when(franjaAcademicaRepository.findById(10)).thenReturn(Optional.of(franja(10)));
        Espacio bloqueado = espacioCon(40, "Auditorio");
        Espacio deshabilitado = Espacio.builder()
                .id(50).codigo("E-50").nombre("Laboratorio")
                .estado(EstadoEspacio.DESHABILITADO).build();
        when(espacioRepository.filtrarEspaciosParaHorario(1, null, null, null, null))
                .thenReturn(List.of(bloqueado, deshabilitado));
        when(disponibilidad.bloqueosNoAcademicos(any(), any(), any(), any(), any()))
                .thenReturn(java.util.Set.of(40));
        when(asignacionEspacioRepository.findClasesSolapadas(
                any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());

        var candidatos = asignacionEspacioService.candidatos(10, 1, CORREO_ADMIN);

        assertThat(candidatos.candidatos()).isEmpty();
    }

    @Test
    void guardar_franjaDeOtroPeriodo_retornaBadRequest() {
        stubContexto();
        when(franjaAcademicaRepository.findById(10))
                .thenReturn(Optional.of(franja(10, periodo(2, "2026-1"))));

        assertThatThrownBy(() -> asignacionEspacioService.guardar(
                request(List.of(cambio(10, 20)), List.of()), CORREO_ADMIN))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void guardar_sinCambios_lanzaIllegalArgument() {
        assertThatThrownBy(() -> asignacionEspacioService.guardar(
                request(List.of(), List.of()), CORREO_ADMIN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("No hay cambios para guardar");
    }

    private void stubContexto() {
        when(periodoAcademicoService.obtenerActual()).thenReturn(periodo());
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(admin()));
    }

    private GuardarAsignacionesRequest request(List<AsignacionCambioRequest> crear,
            List<Integer> eliminar) {
        return GuardarAsignacionesRequest.builder()
                .crear(crear)
                .eliminar(eliminar)
                .build();
    }

    private AsignacionCambioRequest cambio(Integer franjaId, Integer espacioId) {
        return AsignacionCambioRequest.builder()
                .franjaId(franjaId)
                .espacioId(espacioId)
                .build();
    }

    private PeriodoAcademico periodo() {
        return periodo(PERIODO_ID, "2026-2");
    }

    private PeriodoAcademico periodo(Integer id, String nombre) {
        return PeriodoAcademico.builder()
                .id(id)
                .nombre(nombre)
                .fechaInicio(LocalDate.of(2026, 8, 1))
                .fechaFin(LocalDate.of(2026, 12, 15))
                .build();
    }

    private Usuario admin() {
        return Usuario.builder()
                .id(7)
                .nombre("Administrador")
                .correoInstitucional(CORREO_ADMIN)
                .build();
    }

    private FranjaAcademica franja(Integer id) {
        return franja(id, periodo());
    }

    private FranjaAcademica franja(Integer id, PeriodoAcademico periodo) {
        Asignatura asignatura = Asignatura.builder()
                .id(1)
                .codigo("IS-201")
                .nombre("Programación Orientada a Objetos")
                .build();
        Programa programa = Programa.builder()
                .id(2)
                .nombre("Ingeniería de Sistemas")
                .build();
        Usuario docente = Usuario.builder()
                .id(3)
                .nombre("Andrea Valle")
                .build();
        Grupo grupo = Grupo.builder()
                .id(4)
                .codigo("GRP-POO-2026-2")
                .asignatura(asignatura)
                .programa(programa)
                .periodo(periodo)
                .docente(docente)
                .build();

        return FranjaAcademica.builder()
                .id(id)
                .grupo(grupo)
                .diaSemana(4)
                .horaInicio(LocalTime.of(8, 0))
                .horaFin(LocalTime.of(10, 0))
                .build();
    }

    private Espacio espacio() {
        return Espacio.builder()
                .id(20)
                .codigo("AULA-102")
                .nombre("Aula 102")
                .estado(EstadoEspacio.DISPONIBLE)
                .build();
    }

    private Espacio espacioCon(int id, String nombre) {
        return Espacio.builder()
                .id(id)
                .codigo("E-" + id)
                .nombre(nombre)
                .estado(EstadoEspacio.DISPONIBLE)
                .build();
    }

    private AsignacionEspacio asignacion(int franjaId, int espacioId) {
        return AsignacionEspacio.builder()
                .franja(franja(franjaId))
                .espacio(Espacio.builder().id(espacioId).build())
                .build();
    }

    private AsignacionEspacio asignacion(Integer id, FranjaAcademica franja, Espacio espacio) {
        return AsignacionEspacio.builder()
                .id(id)
                .franja(franja)
                .espacio(espacio)
                .asignadoPor(admin())
                .vigenteDesde(LocalDate.of(2026, 8, 1))
                .vigenteHasta(LocalDate.of(2026, 12, 15))
                .build();
    }
}
