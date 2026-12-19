package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.dto.PeriodoAcademicoRequest;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.SolicitudReservaInvalidaException;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.PeriodoAcademicoRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class PeriodoAcademicoServiceTest {

    @Mock
    private PeriodoAcademicoRepository periodoAcademicoRepository;

    @Mock
    private AsignacionEspacioRepository asignacionEspacioRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @InjectMocks
    private PeriodoAcademicoService periodoAcademicoService;

    @Test
    void obtenerActual_devuelveElPeriodoVigente() {
        LocalDate hoy = LocalDate.of(2026, 11, 4);
        PeriodoAcademico periodo = periodo("2026-2", "2026-08-01", "2026-12-15");

        when(periodoAcademicoRepository.findVigentes(hoy)).thenReturn(List.of(periodo));

        assertThat(periodoAcademicoService.obtenerActual(hoy)).isEqualTo(periodo);
    }

    @Test
    void obtenerActual_sinPeriodo_lanza404() {
        LocalDate hoy = LocalDate.of(2027, 1, 10);

        when(periodoAcademicoRepository.findVigentes(hoy)).thenReturn(List.of());

        assertThatThrownBy(() -> periodoAcademicoService.obtenerActual(hoy))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("periodo académico activo");
    }

    @Test
    void validarFecha_dentroDelPeriodo_permite() {
        LocalDate hoy = LocalDate.of(2026, 11, 4);
        PeriodoAcademico periodo = periodo("2026-2", "2026-08-01", "2026-12-15");

        when(periodoAcademicoRepository.findFirstByActivoTrue()).thenReturn(java.util.Optional.of(periodo));

        assertThatCode(() -> periodoAcademicoService.validarFechaEnPeriodoActual(
                LocalDate.of(2026, 12, 15), hoy))
                .doesNotThrowAnyException();
    }

    @Test
    void validarFecha_fueraDelPeriodo_lanza400() {
        LocalDate hoy = LocalDate.of(2026, 11, 4);
        PeriodoAcademico periodo = periodo("2026-2", "2026-08-01", "2026-12-15");

        when(periodoAcademicoRepository.findFirstByActivoTrue()).thenReturn(java.util.Optional.of(periodo));

        assertThatThrownBy(() -> periodoAcademicoService.validarFechaEnPeriodoActual(
                LocalDate.of(2027, 1, 15), hoy))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("2026-2");
    }

    @Test
    void validarFecha_sinPeriodo_lanza400() {
        LocalDate hoy = LocalDate.of(2027, 1, 10);

        when(periodoAcademicoRepository.findFirstByActivoTrue()).thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> periodoAcademicoService.validarFechaEnPeriodoActual(
                LocalDate.of(2027, 1, 15), hoy))
                .isInstanceOf(SolicitudReservaInvalidaException.class)
                .hasMessageContaining("No hay un periodo académico activo");
    }

    //@fix-santiago - extender el periodo debe reflejarse en la vigencia de
    //sus asignaciones para que proximas siga encontrando las clases.
    @Test
    void editar_cambioDeFechas_sincronizaVigenciaDeAsignaciones() {
        PeriodoAcademico existente = periodo("2026-2", "2026-08-01", "2026-12-15");
        existente.setActivo(true);
        PeriodoAcademicoRequest request = PeriodoAcademicoRequest.builder()
                .nombre("2026-2")
                .fechaInicio(LocalDate.of(2026, 8, 1))
                .fechaFin(LocalDate.of(2026, 12, 31))
                .build();

        when(periodoAcademicoRepository.findById(2)).thenReturn(Optional.of(existente));
        when(periodoAcademicoRepository.findByNombreIgnoreCase("2026-2"))
                .thenReturn(Optional.empty());
        when(periodoAcademicoRepository.findSolapados(eq(2), any(LocalDate.class),
                any(LocalDate.class))).thenReturn(List.of());
        when(periodoAcademicoRepository.save(any(PeriodoAcademico.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        periodoAcademicoService.editar(2, request);

        verify(asignacionEspacioRepository).actualizarVigenciaPorPeriodo(
                2, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 31));
    }

    //@fix-santiago - al activar un periodo sus asignaciones quedan con la
    //vigencia del periodo activado.
    @Test
    void activar_sincronizaVigenciaDeAsignaciones() {
        PeriodoAcademico activo = periodo("2026-2", "2026-08-01", "2026-12-15");
        activo.setActivo(true);
        PeriodoAcademico objetivo = PeriodoAcademico.builder()
                .id(3)
                .nombre("2027-1")
                .fechaInicio(LocalDate.of(2027, 2, 1))
                .fechaFin(LocalDate.of(2027, 6, 30))
                .activo(false)
                .build();

        when(periodoAcademicoRepository.findById(3)).thenReturn(Optional.of(objetivo));
        when(periodoAcademicoRepository.findAll()).thenReturn(List.of(activo, objetivo));
        when(periodoAcademicoRepository.save(any(PeriodoAcademico.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        PeriodoAcademico guardado = periodoAcademicoService.activar(3);

        assertThat(guardado.isActivo()).isTrue();
        assertThat(activo.isActivo()).isFalse();
        verify(asignacionEspacioRepository).actualizarVigenciaPorPeriodo(
                3, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 6, 30));
        // Al cambiar de periodo se desactivan las cuentas no administrativas.
        verify(usuarioRepository).desactivarExceptoRoles(
                eq(RolesUsuario.ADMINISTRACION), any(LocalDateTime.class), eq("PERIODO_ACADEMICO"));
    }

    @Test
    void activar_elPeriodoYaActivo_noVuelveADesactivarCuentas() {
        PeriodoAcademico objetivo = periodo("2026-2", "2026-08-01", "2026-12-15");
        objetivo.setActivo(true);

        when(periodoAcademicoRepository.findById(2)).thenReturn(Optional.of(objetivo));
        when(periodoAcademicoRepository.findAll()).thenReturn(List.of(objetivo));
        when(periodoAcademicoRepository.save(any(PeriodoAcademico.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));

        periodoAcademicoService.activar(2);

        verify(usuarioRepository, never()).desactivarExceptoRoles(any(), any(), any());
    }

    //@fix-santiago - al arrancar el backend se reparan las asignaciones que
    //quedaron desfasadas respecto a su periodo, sin migracion.
    @Test
    void generarPeriodosAlIniciar_sincronizaVigenciasExistentes() {
        PeriodoAcademico existente = periodo("2026-2", "2026-08-01", "2026-12-31");

        when(periodoAcademicoRepository.findByNombreIgnoreCase(anyString()))
                .thenReturn(Optional.empty());
        when(periodoAcademicoRepository.save(any(PeriodoAcademico.class)))
                .thenAnswer(invocacion -> invocacion.getArgument(0));
        when(periodoAcademicoRepository.findAll()).thenReturn(List.of(existente));

        periodoAcademicoService.generarPeriodosAlIniciar();

        verify(asignacionEspacioRepository).actualizarVigenciaPorPeriodo(
                2, LocalDate.of(2026, 8, 1), LocalDate.of(2026, 12, 31));
    }

    private PeriodoAcademico periodo(String nombre, String inicio, String fin) {
        return PeriodoAcademico.builder()
                .id(2)
                .nombre(nombre)
                .fechaInicio(LocalDate.parse(inicio))
                .fechaFin(LocalDate.parse(fin))
                .build();
    }
}
