package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.SolicitudReservaInvalidaException;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.repository.PeriodoAcademicoRepository;

@ExtendWith(MockitoExtension.class)
class PeriodoAcademicoServiceTest {

    @Mock
    private PeriodoAcademicoRepository periodoAcademicoRepository;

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

    private PeriodoAcademico periodo(String nombre, String inicio, String fin) {
        return PeriodoAcademico.builder()
                .id(2)
                .nombre(nombre)
                .fechaInicio(LocalDate.parse(inicio))
                .fechaFin(LocalDate.parse(fin))
                .build();
    }
}
