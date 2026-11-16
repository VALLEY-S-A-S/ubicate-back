package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.dto.FranjaPendienteResponse;
import com.valley.ubicate.dto.FranjasPendientesResponse;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Programa;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.FranjaAcademicaRepository;

@ExtendWith(MockitoExtension.class)
class FranjaPendienteServiceTest {

    private static final Integer PERIODO_ID = 1;

    @Mock
    private FranjaAcademicaRepository franjaAcademicaRepository;

    @Mock
    private PeriodoAcademicoService periodoAcademicoService;

    @InjectMocks
    private FranjaPendienteService franjaPendienteService;

    @Test
    void consultar_mapeaFranjasPendientesDelPeriodoActual() {
        FranjaAcademica franja = franja(11, 2, "Omar Flores");
        when(periodoAcademicoService.obtenerActual()).thenReturn(periodo());
        when(franjaAcademicaRepository.buscarCandidatasPendientes(
                PERIODO_ID, null, null, null, null, 0, LocalTime.MIN, LocalTime.of(23, 59, 59)))
                .thenReturn(List.of(franja));

        FranjasPendientesResponse response = franjaPendienteService.consultar(
                null, null, null, null, null, null, null);

        assertThat(response.getFranjas()).extracting(FranjaPendienteResponse::getId)
                .containsExactly(11);
        assertThat(response.getFranjas().get(0).getDocenteNombre()).isEqualTo("Omar Flores");
        assertThat(response.getFranjas().get(0).getEstado()).isEqualTo("PENDIENTE");
        assertThat(response.getFranjas().get(0).getDiaNombre()).isEqualTo("Martes");
        assertThat(response.getFranjas().get(0).getEtiqueta()).isEqualTo("08:00 - 10:00");
        assertThat(response.getMensaje()).isNull();
        assertThat(response.getPeriodoNombre()).isEqualTo("2026-2");
    }

    @Test
    void consultar_sinCandidatas_retornaMensaje() {
        when(periodoAcademicoService.obtenerActual()).thenReturn(periodo());
        when(franjaAcademicaRepository.buscarCandidatasPendientes(
                PERIODO_ID, null, null, null, null, 0, LocalTime.MIN, LocalTime.of(23, 59, 59)))
                .thenReturn(List.of());

        FranjasPendientesResponse response = franjaPendienteService.consultar(
                null, null, null, null, null, null, null);

        assertThat(response.getFranjas()).isEmpty();
        assertThat(response.getMensaje())
                .isEqualTo("No hay franjas pendientes que cumplan con los criterios seleccionados");
    }

    @Test
    void consultar_excluyeFranjasVirtualesDelPanelDeAsignacion() {
        FranjaAcademica fisica = franja(11, 2, "Docente físico");
        FranjaAcademica virtual = franja(12, 2, "Docente virtual");
        virtual.getGrupo().setModalidad("VIRTUAL");
        when(periodoAcademicoService.obtenerActual()).thenReturn(periodo());
        when(franjaAcademicaRepository.buscarCandidatasPendientes(
                PERIODO_ID, null, null, null, null, 0, LocalTime.MIN, LocalTime.of(23, 59, 59)))
                .thenReturn(List.of(fisica, virtual));

        FranjasPendientesResponse response = franjaPendienteService.consultar(
                null, null, null, null, null, null, null);

        assertThat(response.getFranjas()).extracting(FranjaPendienteResponse::getId)
                .containsExactly(11);
    }

    @Test
    void consultar_pasaFiltrosNormalizadosAlRepository() {
        when(periodoAcademicoService.obtenerActual()).thenReturn(periodo());
        when(franjaAcademicaRepository.buscarCandidatasPendientes(
                eq(PERIODO_ID), eq("Andrea"), eq("Programación"), eq("GRP"),
                eq("Ingeniería"), eq(4), eq(LocalTime.of(8, 0)), eq(LocalTime.of(12, 0))))
                .thenReturn(List.of());

        franjaPendienteService.consultar(" Andrea ", " Programación ", " GRP ",
                " Ingeniería ", 4, LocalTime.of(8, 0), LocalTime.of(12, 0));

        verify(franjaAcademicaRepository).buscarCandidatasPendientes(
                PERIODO_ID, "Andrea", "Programación", "GRP", "Ingeniería",
                4, LocalTime.of(8, 0), LocalTime.of(12, 0));
    }

    @Test
    void consultar_rangoInvalido_lanzaIllegalArgument() {
        assertThatThrownBy(() -> franjaPendienteService.consultar(
                null, null, null, null, null,
                LocalTime.of(12, 0), LocalTime.of(8, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("horaInicio debe ser anterior a horaFin");
    }

    @Test
    void consultar_diaInvalido_lanzaIllegalArgument() {
        assertThatThrownBy(() -> franjaPendienteService.consultar(
                null, null, null, null, 7, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("diaSemana debe estar entre 1 y 6");
    }

    private PeriodoAcademico periodo() {
        return PeriodoAcademico.builder()
                .id(PERIODO_ID)
                .nombre("2026-2")
                .fechaInicio(LocalDate.of(2026, 8, 1))
                .fechaFin(LocalDate.of(2026, 12, 15))
                .build();
    }

    private FranjaAcademica franja(int id, int diaSemana, String docenteNombre) {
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
                .nombre(docenteNombre)
                .build();
        Grupo grupo = Grupo.builder()
                .id(4)
                .codigo("GRP-POO-2026-2")
                .asignatura(asignatura)
                .programa(programa)
                .periodo(periodo())
                .docente(docente)
                .build();

        return FranjaAcademica.builder()
                .id(id)
                .grupo(grupo)
                .diaSemana(diaSemana)
                .horaInicio(LocalTime.of(8, 0))
                .horaFin(LocalTime.of(10, 0))
                .build();
    }
}
