package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.valley.ubicate.dto.EspacioResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.ReservaRepository;

@ExtendWith(MockitoExtension.class)
class EspacioServiceTest {

    @Mock
    private EspacioRepository espacioRepository;

    @Mock
    private ReservaRepository reservaRepository;

    @Mock
    private AsignacionEspacioRepository asignacionEspacioRepository;

    @Mock
    private SedeService sedeService;

    @InjectMocks
    private EspacioService espacioService;

    private final Pageable pageable = PageRequest.of(0, 20);

    private final LocalDateTime inicio = LocalDateTime.of(2026, 11, 2, 15, 0);
    private final LocalDateTime fin = LocalDateTime.of(2026, 11, 2, 16, 0);

    @Test
    void listar_sedeVacia_lanza404() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(false);

        assertThatThrownBy(() -> espacioService.listar(null, null, null, null, null, null, null, pageable))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void listar_filtroSinCoincidencias_retornaPaginaVacia() {
        when(sedeService.resolverSedeId(1)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Page<Espacio> empty = new PageImpl<>(List.of(), pageable, 0);
        when(espacioRepository.filtrarEspacios(1, 2, null, null, null, pageable)).thenReturn(empty);

        PageResponse<EspacioResponse> result =
                espacioService.listar(1, 2, null, null, null, null, null, pageable);

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    @Test
    void listar_conFiltros_pasaIdsAlRepository() {
        when(sedeService.resolverSedeId(1)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Page<Espacio> empty = new PageImpl<>(List.of(), pageable, 0);
        when(espacioRepository.filtrarEspacios(1, 2, 3, 4, "salon", pageable)).thenReturn(empty);

        espacioService.listar(1, 2, 3, 4, "salon", null, null, pageable);

        verify(espacioRepository).filtrarEspacios(1, 2, 3, 4, "salon", pageable);
    }

    @Test
    void listar_mapeaADto_conBloqueYPiso() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio espacio = espacioDePrueba();
        Page<Espacio> page = new PageImpl<>(List.of(espacio), pageable, 1);
        when(espacioRepository.filtrarEspacios(1, null, null, null, null, pageable)).thenReturn(page);

        EspacioResponse dto = espacioService.listar(null, null, null, null, null, null, null, pageable)
                .getContent().get(0);

        assertThat(dto.getCodigo()).isEqualTo("SAL-101");
        assertThat(dto.getTipoEspacioNombre()).isEqualTo("Salon");
        assertThat(dto.getPisoNumero()).isEqualTo(2);
        assertThat(dto.getBloqueNombre()).isEqualTo("A");
    }

    @Test
    void listar_sinPiso_dejaBloqueYPisoNull() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio espacio = espacioDePrueba();
        espacio.setPiso(null);
        Page<Espacio> page = new PageImpl<>(List.of(espacio), pageable, 1);
        when(espacioRepository.filtrarEspacios(1, null, null, null, null, pageable)).thenReturn(page);

        EspacioResponse dto = espacioService.listar(null, null, null, null, null, null, null, pageable)
                .getContent().get(0);

        assertThat(dto.getPisoId()).isNull();
        assertThat(dto.getPisoNumero()).isNull();
        assertThat(dto.getBloqueId()).isNull();
        assertThat(dto.getBloqueNombre()).isNull();
    }

    @Test
    void listar_conRango_espacioOcupadoPorReserva_marcaNoDisponible() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio espacio = espacioDePrueba();
        Page<Espacio> page = new PageImpl<>(List.of(espacio), pageable, 1);
        when(espacioRepository.filtrarEspacios(1, null, null, null, null, pageable)).thenReturn(page);
        when(reservaRepository.findEspaciosOcupadosPorReserva(List.of(10), inicio, fin))
                .thenReturn(List.of(10));

        EspacioResponse dto = espacioService
                .listar(null, null, null, null, null, inicio, fin, pageable)
                .getContent().get(0);

        assertThat(dto.getDisponible()).isFalse();
    }

    @Test
    void listar_conRango_espacioOcupadoPorAsignacion_marcaNoDisponible() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio espacio = espacioDePrueba();
        Page<Espacio> page = new PageImpl<>(List.of(espacio), pageable, 1);
        when(espacioRepository.filtrarEspacios(1, null, null, null, null, pageable)).thenReturn(page);
        LocalDate fecha = inicio.toLocalDate();
        when(asignacionEspacioRepository.findEspaciosOcupadosPorAsignacion(
                List.of(10), fecha, 1, LocalTime.of(15, 0), LocalTime.of(16, 0)))
                .thenReturn(List.of(10));

        EspacioResponse dto = espacioService
                .listar(null, null, null, null, null, inicio, fin, pageable)
                .getContent().get(0);

        assertThat(dto.getDisponible()).isFalse();
    }

    @Test
    void listar_conRango_sinOcupaciones_marcaDisponible() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio espacio = espacioDePrueba();
        Page<Espacio> page = new PageImpl<>(List.of(espacio), pageable, 1);
        when(espacioRepository.filtrarEspacios(1, null, null, null, null, pageable)).thenReturn(page);

        EspacioResponse dto = espacioService
                .listar(null, null, null, null, null, inicio, fin, pageable)
                .getContent().get(0);

        assertThat(dto.getDisponible()).isTrue();
    }

    @Test
    void listar_sinRango_dejaDisponibleNull() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio espacio = espacioDePrueba();
        Page<Espacio> page = new PageImpl<>(List.of(espacio), pageable, 1);
        when(espacioRepository.filtrarEspacios(1, null, null, null, null, pageable)).thenReturn(page);

        EspacioResponse dto = espacioService
                .listar(null, null, null, null, null, null, null, pageable)
                .getContent().get(0);

        assertThat(dto.getDisponible()).isNull();
    }

    private Espacio espacioDePrueba() {
        Sede sede = Sede.builder().id(1).nombre("Cali").build();
        TipoEspacio tipo = TipoEspacio.builder().id(2).nombre("Salon").build();
        Bloque bloque = Bloque.builder().id(3).nombre("A").sede(sede).build();
        Piso piso = Piso.builder().id(4).numero(2).bloque(bloque).build();

        return Espacio.builder()
                .id(10)
                .sede(sede)
                .tipoEspacio(tipo)
                .piso(piso)
                .codigo("SAL-101")
                .nombre("Salon 101")
                .estado("ACTIVO")
                .build();
    }
}
