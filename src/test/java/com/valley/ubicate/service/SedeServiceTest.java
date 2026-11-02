package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.repository.SedeRepository;

@ExtendWith(MockitoExtension.class)
class SedeServiceTest {

    @Mock
    private SedeRepository sedeRepository;

    private SedeService sedeService;

    @BeforeEach
    void setUp() {
        sedeService = new SedeService(sedeRepository, "Cali");
    }

    @Test
    void resolverSedeId_conIdValido_retornaId() {
        when(sedeRepository.findById(1)).thenReturn(Optional.of(Sede.builder().id(1).nombre("Cali").build()));

        Integer result = sedeService.resolverSedeId(1);

        assertThat(result).isEqualTo(1);
    }

    @Test
    void resolverSedeId_conIdInexistente_lanzaRecursoNoEncontrado() {
        when(sedeRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sedeService.resolverSedeId(99))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void resolverSedeId_sinId_usaSedeDefault() {
        when(sedeRepository.findByNombre("Cali"))
                .thenReturn(Optional.of(Sede.builder().id(5).nombre("Cali").build()));

        Integer result = sedeService.resolverSedeId(null);

        assertThat(result).isEqualTo(5);
    }
}
