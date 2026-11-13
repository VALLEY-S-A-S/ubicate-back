package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.dto.BloqueResponse;
import com.valley.ubicate.dto.PisoResponse;
import com.valley.ubicate.dto.TipoEspacioResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.repository.BloqueRepository;
import com.valley.ubicate.repository.PisoRepository;
import com.valley.ubicate.repository.TipoEspacioRepository;

@ExtendWith(MockitoExtension.class)
class EspacioFiltroServiceTest {

    @Mock
    private TipoEspacioRepository tipoEspacioRepository;

    @Mock
    private BloqueRepository bloqueRepository;

    @Mock
    private PisoRepository pisoRepository;

    @Mock
    private SedeService sedeService;

    @InjectMocks
    private EspacioFiltroService espacioFiltroService;

    @Test
    void listarTiposEspacio_vacio_lanza404() {
        when(tipoEspacioRepository.findAll()).thenReturn(List.of());

        assertThatThrownBy(() -> espacioFiltroService.listarTiposEspacio())
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void listarTiposEspacio_retornaLista() {
        when(tipoEspacioRepository.findAll())
                .thenReturn(List.of(TipoEspacio.builder().id(1).nombre("Salon").build()));

        List<TipoEspacioResponse> result = espacioFiltroService.listarTiposEspacio();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getNombre()).isEqualTo("Salon");
    }

    @Test
    void listarBloques_sinSedeId_usaDefault() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        Sede sede = Sede.builder().id(1).nombre("Cali").build();
        when(bloqueRepository.findBySedeId(1))
                .thenReturn(List.of(Bloque.builder().id(10).nombre("A").sede(sede).build()));

        List<BloqueResponse> result = espacioFiltroService.listarBloques(null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getNombre()).isEqualTo("A");
        assertThat(result.get(0).getSedeId()).isEqualTo(1);
    }

    @Test
    void listarBloques_vacio_lanza404() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(bloqueRepository.findBySedeId(1)).thenReturn(List.of());

        assertThatThrownBy(() -> espacioFiltroService.listarBloques(null))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void listarPisos_conBloqueInexistente_lanza404() {
        when(bloqueRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> espacioFiltroService.listarPisos(99, null))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void listarPisos_conBloqueId_retornaPisos() {
        Sede sede = Sede.builder().id(1).nombre("Cali").build();
        Bloque bloque = Bloque.builder().id(3).nombre("A").sede(sede).build();
        when(bloqueRepository.findById(3)).thenReturn(Optional.of(bloque));
        when(pisoRepository.findByBloqueId(3))
                .thenReturn(List.of(Piso.builder().id(7).numero(2).bloque(bloque).build()));

        List<PisoResponse> result = espacioFiltroService.listarPisos(3, 1);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getNumero()).isEqualTo(2);
        assertThat(result.get(0).getBloqueNombre()).isEqualTo("A");
    }

    @Test
    void listarPisos_sinBloque_filtraPorSede() {
        Sede sede = Sede.builder().id(2).nombre("Cali").build();
        Bloque bloque = Bloque.builder().id(3).nombre("A").sede(sede).build();
        when(pisoRepository.findByBloqueSedeId(2))
                .thenReturn(List.of(Piso.builder().id(7).numero(2).bloque(bloque).build()));

        List<PisoResponse> result = espacioFiltroService.listarPisos(null, 2);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getBloqueId()).isEqualTo(3);
    }
}
