package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.dto.HistorialDtos.Alcance;
import com.valley.ubicate.dto.HistorialProyecciones;
import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.ReporteRepository;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class HistorialServiceTest {

    static final String ADMIN = "admin@correounivalle.edu.co";

    @Mock ReservaRepository reservas;
    @Mock ReporteRepository reportes;
    @Mock UsuarioRepository usuarios;
    @Mock HistorialExcel excel;

    HistorialService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-19T15:00:00Z"), ZoneId.of("America/Bogota"));
        service = new HistorialService(reservas, reportes, usuarios, excel, clock);
        var admin = Usuario.builder().id(1).correoInstitucional(ADMIN)
                .rol(Rol.builder().nombre("ADMIN").build())
                .sede(Sede.builder().id(2).nombre("Palmira").build())
                .estadoUsuario(EstadoUsuario.VERIFICADO).activo(true).build();
        lenient().when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
    }

    @Test
    void reservasMaquetaLasProyeccionesDelRango() {
        var resumen = mock(HistorialProyecciones.ResumenReservas.class);
        when(resumen.getTotal()).thenReturn(12L);
        when(resumen.getCanceladas()).thenReturn(2L);
        when(resumen.getLiberadas()).thenReturn(1L);
        when(resumen.getHoras()).thenReturn(30.5);
        when(reservas.historialResumen(eq(2), any(), any(), any(), any())).thenReturn(resumen);
        var uso = mock(HistorialProyecciones.UsoEspacio.class);
        when(uso.getEspacioId()).thenReturn(7);
        when(uso.getNombre()).thenReturn("A-101");
        when(uso.getBloque()).thenReturn("Bloque A");
        when(uso.getTotal()).thenReturn(9L);
        when(uso.getHoras()).thenReturn(20.0);
        when(reservas.historialTopEspacios(eq(2), any(), any(), any(), any(), anyInt())).thenReturn(List.of(uso));
        when(reservas.historialPorEstado(eq(2), any(), any(), any(), any())).thenReturn(List.of());
        when(reservas.historialPorRol(eq(2), any(), any(), any(), any())).thenReturn(List.of());
        when(reservas.historialPorHora(eq(2), any(), any(), any(), any())).thenReturn(List.of());
        when(reservas.historialPorMes(eq(2), any(), any(), any(), any())).thenReturn(List.of());

        var resultado = service.reservas(ADMIN, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), null, "");

        assertThat(resultado.total()).isEqualTo(12);
        assertThat(resultado.canceladas()).isEqualTo(2);
        assertThat(resultado.horas()).isEqualTo(30.5);
        assertThat(resultado.topEspacios()).singleElement()
                .satisfies(espacio -> {
                    assertThat(espacio.nombre()).isEqualTo("A-101");
                    assertThat(espacio.total()).isEqualTo(9);
                });
        assertThat(resultado.desde()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(resultado.hasta()).isEqualTo(LocalDate.of(2026, 1, 31));
    }

    @Test
    void exportarResumenNoConsultaElDetalle() {
        var resumen = mock(HistorialProyecciones.ResumenReservas.class);
        when(reservas.historialResumen(eq(2), any(), any(), any(), any())).thenReturn(resumen);
        when(reservas.historialTopEspacios(eq(2), any(), any(), any(), any(), anyInt())).thenReturn(List.of());
        when(reservas.historialPorEstado(eq(2), any(), any(), any(), any())).thenReturn(List.of());
        when(reservas.historialPorRol(eq(2), any(), any(), any(), any())).thenReturn(List.of());
        when(reservas.historialPorHora(eq(2), any(), any(), any(), any())).thenReturn(List.of());
        when(reservas.historialPorMes(eq(2), any(), any(), any(), any())).thenReturn(List.of());
        when(excel.reservas(any(), any(), any())).thenReturn(new byte[]{1});

        service.exportarReservas(ADMIN, null, null, null, null, Alcance.RESUMEN);

        verify(reservas, never()).historialDetalle(any(), any(), any(), any(), any(), anyInt());
        verify(excel).reservas(any(), eq(List.of()), eq(Alcance.RESUMEN));
    }

    @Test
    void rangoInvertidoSeRechaza() {
        assertThatThrownBy(() -> service.reportes(ADMIN, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 1, 1), null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fecha inicial");
    }

    @Test
    void cuentaSinRolAdministrativoNoConsulta() {
        var estudiante = Usuario.builder().id(2).correoInstitucional("est@correounivalle.edu.co")
                .rol(Rol.builder().nombre("ESTUDIANTE").build())
                .sede(Sede.builder().id(2).build())
                .estadoUsuario(EstadoUsuario.VERIFICADO).activo(true).build();
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(estudiante));

        assertThatThrownBy(() -> service.reservas("est@correounivalle.edu.co", null, null, null, null))
                .isInstanceOf(com.valley.ubicate.exception.BootstrapException.class);
        verify(reservas, never()).historialResumen(any(), any(), any(), any(), any());
    }
}
