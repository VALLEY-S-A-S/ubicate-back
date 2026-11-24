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
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.SolicitudBloqueInvalidaException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.BloqueRepository;
import com.valley.ubicate.repository.PisoRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class BloqueServiceTest {

    private static final String CORREO_ADMIN = "admin@correounivalle.edu.co";

    @Mock
    private BloqueRepository bloqueRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PisoRepository pisoRepository;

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

    @Test
    void editar_actualizaNombreYPisos() {
        Bloque bloque = bloqueDePrueba(10, "A", 2);
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(10)).thenReturn(Optional.of(bloque));
        when(bloqueRepository.existsBySedeIdAndNombreNormalizadoAndIdNot(2, "b", 10)).thenReturn(false);
        when(pisoRepository.findByBloqueId(10)).thenReturn(List.of());
        when(bloqueRepository.saveAndFlush(any(Bloque.class))).thenAnswer(inv -> inv.getArgument(0));

        BloqueRequest request = BloqueRequest.builder().nombre("B").pisos(5).build();
        BloqueAdminResponse result = bloqueService.editar(10, request, CORREO_ADMIN);

        assertThat(result.getNombre()).isEqualTo("B");
        assertThat(result.getPisos()).isEqualTo(5);
    }

    @Test
    void editar_noExistente_lanza404() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(99)).thenReturn(Optional.empty());

        BloqueRequest request = BloqueRequest.builder().nombre("B").pisos(2).build();

        assertThatThrownBy(() -> bloqueService.editar(99, request, CORREO_ADMIN))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("Bloque no encontrado");
    }

    @Test
    void editar_deOtraSede_lanza404() {
        Bloque bloque = Bloque.builder().id(10).nombre("A").pisos(2)
                .sede(Sede.builder().id(99).nombre("Otra").build()).build();
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(10)).thenReturn(Optional.of(bloque));

        BloqueRequest request = BloqueRequest.builder().nombre("B").pisos(2).build();

        assertThatThrownBy(() -> bloqueService.editar(10, request, CORREO_ADMIN))
                .isInstanceOf(RecursoNoEncontradoException.class);
    }

    @Test
    void editar_nombreDuplicado_lanzaBloqueDuplicado() {
        Bloque bloque = bloqueDePrueba(10, "A", 2);
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(10)).thenReturn(Optional.of(bloque));
        when(bloqueRepository.existsBySedeIdAndNombreNormalizadoAndIdNot(2, "b", 10)).thenReturn(true);

        BloqueRequest request = BloqueRequest.builder().nombre("B").pisos(2).build();

        assertThatThrownBy(() -> bloqueService.editar(10, request, CORREO_ADMIN))
                .isInstanceOf(BloqueDuplicadoException.class);
    }

    @Test
    void editar_reducePisosDebajoDelPisoMasAlto_lanzaSolicitudInvalida() {
        Bloque bloque = bloqueDePrueba(10, "A", 5);
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(10)).thenReturn(Optional.of(bloque));
        when(bloqueRepository.existsBySedeIdAndNombreNormalizadoAndIdNot(2, "a", 10)).thenReturn(false);
        when(pisoRepository.findByBloqueId(10))
                .thenReturn(List.of(Piso.builder().id(1).numero(4).bloque(bloque).build()));

        BloqueRequest request = BloqueRequest.builder().nombre("A").pisos(3).build();

        assertThatThrownBy(() -> bloqueService.editar(10, request, CORREO_ADMIN))
                .isInstanceOf(SolicitudBloqueInvalidaException.class)
                .hasMessage("El número de pisos no puede ser menor al piso más alto del bloque (4)");
    }

    @Test
    void editar_adminSinSede_lanzaAdminSinSede() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminSinSede()));

        BloqueRequest request = BloqueRequest.builder().nombre("B").pisos(2).build();

        assertThatThrownBy(() -> bloqueService.editar(10, request, CORREO_ADMIN))
                .isInstanceOf(AdminSinSedeException.class);
    }

    private Bloque bloqueDePrueba(Integer id, String nombre, Integer pisos) {
        return Bloque.builder()
                .id(id)
                .nombre(nombre)
                .nombreNormalizado(nombre.toLowerCase())
                .pisos(pisos)
                .sede(Sede.builder().id(2).nombre("Palmira").build())
                .build();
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
