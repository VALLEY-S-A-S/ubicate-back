package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.enums.TipoEventoCambioAula;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.model.CambioPuntualAula;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.CambioPuntualAulaRepository;
import com.valley.ubicate.repository.ReservaRepository;

//@HU-25 - reglas de solape, doble bloqueo y elegibilidad del validador único
//de disponibilidad.
@ExtendWith(MockitoExtension.class)
class DisponibilidadEspacioServiceTest {

    private static final LocalDate FECHA = LocalDate.of(2026, 12, 1); // martes
    private static final LocalTime INICIO = LocalTime.of(8, 0);
    private static final LocalTime FIN = LocalTime.of(10, 0);

    @Mock
    private AsignacionEspacioRepository asignaciones;

    @Mock
    private ReservaRepository reservas;

    @Mock
    private CambioPuntualAulaRepository cambios;

    @InjectMocks
    private DisponibilidadEspacioService servicio;

    @Test
    void solapan_intervalosSolapados_retornaTrue() {
        assertThat(DisponibilidadEspacioService.solapan(
                LocalDateTime.of(2026, 12, 1, 8, 0), LocalDateTime.of(2026, 12, 1, 10, 0),
                LocalDateTime.of(2026, 12, 1, 9, 0), LocalDateTime.of(2026, 12, 1, 11, 0)))
                .isTrue();
    }

    @Test
    void solapan_intervalosContiguos_noChocan() {
        assertThat(DisponibilidadEspacioService.solapan(
                LocalTime.of(8, 0), LocalTime.of(10, 0),
                LocalTime.of(10, 0), LocalTime.of(12, 0))).isFalse();
        assertThat(DisponibilidadEspacioService.solapan(
                LocalTime.of(10, 0), LocalTime.of(12, 0),
                LocalTime.of(8, 0), LocalTime.of(10, 0))).isFalse();
    }

    @Test
    void solapan_unoContenidoEnOtro_retornaTrue() {
        assertThat(DisponibilidadEspacioService.solapan(
                LocalTime.of(8, 0), LocalTime.of(12, 0),
                LocalTime.of(9, 0), LocalTime.of(10, 0))).isTrue();
    }

    @Test
    void ocupados_agregaClasesReservasYCambios() {
        when(asignaciones.findEspaciosOcupadosPorClases(
                List.of(10, 11), FECHA, 2, INICIO, FIN, null)).thenReturn(List.of(10));
        when(reservas.findEspaciosOcupadosPorReserva(eq(List.of(10, 11)),
                eq(LocalDateTime.of(FECHA, INICIO)), eq(LocalDateTime.of(FECHA, FIN))))
                .thenReturn(List.of(11));
        when(cambios.findCambiosVigentes(FECHA, 2, INICIO, FIN, List.of(10, 11),
                null, TipoEventoCambioAula.CAMBIO)).thenReturn(List.of());

        assertThat(servicio.ocupados(List.of(10, 11), FECHA, INICIO, FIN))
                .containsExactlyInAnyOrder(10, 11);
    }

    @Test
    void ocupados_conCambioVigente_bloqueaSalonHabitualYNuevo() {
        when(asignaciones.findEspaciosOcupadosPorClases(
                any(), any(), any(), any(), any(), any())).thenReturn(List.of());
        when(reservas.findEspaciosOcupadosPorReserva(any(), any(), any())).thenReturn(List.of());
        when(cambios.findCambiosVigentes(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(cambio(101, 213)));

        assertThat(servicio.ocupados(List.of(101, 213, 999), FECHA, INICIO, FIN))
                .containsExactlyInAnyOrder(101, 213);
    }

    @Test
    void ocupados_sinCambioVigente_soloCuentaLaAsignacionHabitual() {
        when(asignaciones.findEspaciosOcupadosPorClases(
                any(), any(), any(), any(), any(), any())).thenReturn(List.of(101));
        when(reservas.findEspaciosOcupadosPorReserva(any(), any(), any())).thenReturn(List.of());
        when(cambios.findCambiosVigentes(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());

        assertThat(servicio.ocupados(List.of(101, 213), FECHA, INICIO, FIN))
                .containsExactly(101);
    }

    @Test
    void ocupados_excluyeLaPropiaFranjaDelCambio() {
        when(asignaciones.findEspaciosOcupadosPorClases(
                List.of(213), FECHA, 2, INICIO, FIN, 55)).thenReturn(List.of());
        when(reservas.findEspaciosOcupadosPorReserva(any(), any(), any())).thenReturn(List.of());
        when(cambios.findCambiosVigentes(FECHA, 2, INICIO, FIN, List.of(213), 55,
                TipoEventoCambioAula.CAMBIO)).thenReturn(List.of());

        assertThat(servicio.ocupados(List.of(213), FECHA, INICIO, FIN, 55)).isEmpty();
    }

    @Test
    void ocupados_sinIds_retornaVaciaSinConsultar() {
        assertThat(servicio.ocupados(List.of(), FECHA, INICIO, FIN)).isEmpty();
        assertThat(servicio.ocupados(null, FECHA, INICIO, FIN)).isEmpty();
    }

    @Test
    void bloqueosNoAcademicos_ignoraLasClases() {
        when(reservas.findEspaciosOcupadosPorReserva(any(), any(), any())).thenReturn(List.of());
        when(cambios.findCambiosVigentes(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());

        assertThat(servicio.bloqueosNoAcademicos(List.of(10), FECHA, INICIO, FIN, null))
                .isEmpty();
        verify(asignaciones, never()).findEspaciosOcupadosPorClases(
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void bloqueosNoAcademicos_cuentaReservasYCambiosSinClases() {
        when(reservas.findEspaciosOcupadosPorReserva(eq(List.of(10, 11, 101, 213)),
                eq(LocalDateTime.of(FECHA, INICIO)), eq(LocalDateTime.of(FECHA, FIN))))
                .thenReturn(List.of(10));
        when(cambios.findCambiosVigentes(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(cambio(101, 213)));

        assertThat(servicio.bloqueosNoAcademicos(
                List.of(10, 11, 101, 213), FECHA, INICIO, FIN, null))
                .containsExactlyInAnyOrder(10, 101, 213);
        verify(asignaciones, never()).findEspaciosOcupadosPorClases(
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void validarDisponible_ocupado_lanzaSalonNoDisponible() {
        when(asignaciones.findEspaciosOcupadosPorClases(
                any(), any(), any(), any(), any(), any())).thenReturn(List.of(213));
        when(reservas.findEspaciosOcupadosPorReserva(any(), any(), any())).thenReturn(List.of());
        when(cambios.findCambiosVigentes(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of());

        assertThatThrownBy(() -> servicio.validarDisponible(
                List.of(213), FECHA, INICIO, FIN, null))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.SALON_NO_DISPONIBLE))
                .hasMessage("Salón no disponible");
    }

    @Test
    void validarElegible_deshabilitado_lanzaSalonNoHabilitado() {
        assertThatThrownBy(() -> servicio.validarElegible(
                espacio(10, EstadoEspacio.DESHABILITADO, 1), 1))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.SALON_NO_HABILITADO));
    }

    @Test
    void validarElegible_deOtraSede_lanzaSedeIncorrecta() {
        assertThatThrownBy(() -> servicio.validarElegible(
                espacio(10, EstadoEspacio.DISPONIBLE, 99), 1))
                .isInstanceOfSatisfying(CambioPuntualAulaException.class,
                        e -> assertThat(e.getCodigo()).isEqualTo(CodigoErrorAula.SEDE_INCORRECTA));
    }

    @Test
    void validarElegible_habilitadoYDeLaSede_noLanza() {
        servicio.validarElegible(espacio(10, EstadoEspacio.DISPONIBLE, 1), 1);
    }

    @Test
    void proximaFechaConDia_devuelveElPrimerDiaCoincidente() {
        assertThat(DisponibilidadEspacioService.proximaFechaConDia(FECHA, 2)).isEqualTo(FECHA);
        assertThat(DisponibilidadEspacioService.proximaFechaConDia(FECHA, 3))
                .isEqualTo(FECHA.plusDays(1));
        assertThat(DisponibilidadEspacioService.proximaFechaConDia(FECHA, 1))
                .isEqualTo(FECHA.plusDays(6));
    }

    private CambioPuntualAula cambio(int habitual, int nuevo) {
        FranjaAcademica franja = FranjaAcademica.builder()
                .id(55).diaSemana(2).horaInicio(INICIO).horaFin(FIN).activa(true).build();
        return CambioPuntualAula.builder()
                .id(1)
                .franja(franja)
                .fechaClase(FECHA)
                .tipoEvento(TipoEventoCambioAula.CAMBIO)
                .espacioHabitual(espacio(habitual, EstadoEspacio.DISPONIBLE, 1))
                .espacioNuevo(espacio(nuevo, EstadoEspacio.DISPONIBLE, 1))
                .build();
    }

    private Espacio espacio(int id, EstadoEspacio estado, int sedeId) {
        return Espacio.builder()
                .id(id)
                .estado(estado)
                .sede(Sede.builder().id(sedeId).nombre("Palmira").build())
                .build();
    }
}
