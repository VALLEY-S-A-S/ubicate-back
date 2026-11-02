package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.valley.ubicate.dto.BloqueAdminResponse;
import com.valley.ubicate.dto.BloqueRequest;
import com.valley.ubicate.exception.AdminSinSedeException;
import com.valley.ubicate.exception.BloqueDuplicadoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.BloqueRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class BloqueServiceTest {

    private static final String CORREO_ADMIN = "admin@correounivalle.edu.co";

    @Mock
    private BloqueRepository bloqueRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @InjectMocks
    private BloqueService bloqueService;

    @Test
    void listar_adminConSede_retornaBloquesOrdenadosYMapeados() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findBySedeIdOrderByNombreAsc(2))
                .thenReturn(List.of(
                        Bloque.builder().id(1).nombre("A").pisos(2).build(),
                        Bloque.builder().id(2).nombre("B").pisos(3).build()));

        List<BloqueAdminResponse> result = bloqueService.listar(CORREO_ADMIN);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).getNombre()).isEqualTo("A");
        assertThat(result.get(1).getPisos()).isEqualTo(3);
        verify(bloqueRepository).findBySedeIdOrderByNombreAsc(2);
    }

    @Test
    void listar_adminSinSede_lanzaAdminSinSedeException() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminSinSede()));

        assertThatThrownBy(() -> bloqueService.listar(CORREO_ADMIN))
                .isInstanceOf(AdminSinSedeException.class)
                .hasMessage("El administrador no tiene una sede asignada");
    }

    @Test
    void crear_normalizaNombreYGuardaSedeDelAdmin() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.existsBySedeIdAndNombreNormalizado(2, "bloque a")).thenReturn(false);
        when(bloqueRepository.saveAndFlush(any(Bloque.class))).thenAnswer(invocation -> {
            Bloque guardado = invocation.getArgument(0);
            guardado.setId(10);
            return guardado;
        });

        BloqueRequest request = BloqueRequest.builder()
                .nombre(" Bloque  A ")
                .pisos(3)
                .build();

        BloqueAdminResponse result = bloqueService.crear(request, CORREO_ADMIN);

        ArgumentCaptor<Bloque> captor = ArgumentCaptor.forClass(Bloque.class);
        verify(bloqueRepository).saveAndFlush(captor.capture());
        Bloque guardado = captor.getValue();

        assertThat(result.getId()).isEqualTo(10);
        assertThat(result.getNombre()).isEqualTo("Bloque  A");
        assertThat(result.getPisos()).isEqualTo(3);
        assertThat(guardado.getNombreNormalizado()).isEqualTo("bloque a");
        assertThat(guardado.getSede().getId()).isEqualTo(2);
    }

    @Test
    void crear_duplicadoEnLaMismaSede_lanzaBloqueDuplicadoException() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.existsBySedeIdAndNombreNormalizado(2, "bloque a")).thenReturn(true);

        BloqueRequest request = BloqueRequest.builder()
                .nombre("Bloque A")
                .pisos(2)
                .build();

        assertThatThrownBy(() -> bloqueService.crear(request, CORREO_ADMIN))
                .isInstanceOf(BloqueDuplicadoException.class);
    }

    @Test
    void crear_mismoNombreEnOtraSede_permiteCrear() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.existsBySedeIdAndNombreNormalizado(2, "bloque a")).thenReturn(false);
        when(bloqueRepository.saveAndFlush(any(Bloque.class))).thenAnswer(invocation -> {
            Bloque guardado = invocation.getArgument(0);
            guardado.setId(20);
            return guardado;
        });

        BloqueRequest request = BloqueRequest.builder()
                .nombre("bloque a")
                .pisos(1)
                .build();

        BloqueAdminResponse result = bloqueService.crear(request, CORREO_ADMIN);

        assertThat(result.getId()).isEqualTo(20);
        verify(bloqueRepository).existsBySedeIdAndNombreNormalizado(2, "bloque a");
    }

    @Test
    void crear_dataIntegrityViolation_seConvierteEnDuplicado() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.existsBySedeIdAndNombreNormalizado(2, "bloque a")).thenReturn(false);
        when(bloqueRepository.saveAndFlush(any(Bloque.class)))
                .thenThrow(new DataIntegrityViolationException("duplicado"));

        BloqueRequest request = BloqueRequest.builder()
                .nombre("Bloque A")
                .pisos(2)
                .build();

        assertThatThrownBy(() -> bloqueService.crear(request, CORREO_ADMIN))
                .isInstanceOf(BloqueDuplicadoException.class);
    }

    @Test
    void crear_adminSinSede_lanzaAdminSinSedeException() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminSinSede()));

        BloqueRequest request = BloqueRequest.builder()
                .nombre("Bloque A")
                .pisos(2)
                .build();

        assertThatThrownBy(() -> bloqueService.crear(request, CORREO_ADMIN))
                .isInstanceOf(AdminSinSedeException.class)
                .hasMessage("El administrador no tiene una sede asignada");
    }

    private Usuario adminConSede() {
        return Usuario.builder()
                .id(3)
                .correoInstitucional(CORREO_ADMIN)
                .sede(Sede.builder().id(2).nombre("Palmira").build())
                .build();
    }

    private Usuario adminSinSede() {
        return Usuario.builder()
                .id(4)
                .correoInstitucional(CORREO_ADMIN)
                .build();
    }
}
