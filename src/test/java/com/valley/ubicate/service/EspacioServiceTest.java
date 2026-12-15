package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.valley.ubicate.dto.EspacioRequest;
import com.valley.ubicate.dto.EspacioResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.AdminSinSedeException;
import com.valley.ubicate.exception.EspacioDuplicadoException;
import com.valley.ubicate.exception.EspacioEnUsoException;
import com.valley.ubicate.exception.EspacioReferenciaNoEncontradaException;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.SolicitudEspacioInvalidaException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.BloqueRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.PisoRepository;
import com.valley.ubicate.repository.TipoEspacioRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class EspacioServiceTest {

    private static final String CORREO_ADMIN = "admin@correounivalle.edu.co";

    @Mock
    private EspacioRepository espacioRepository;

    @Mock
    private DisponibilidadEspacioService disponibilidad;

    @Mock
    private SedeService sedeService;

    @Mock
    private TipoEspacioRepository tipoEspacioRepository;

    @Mock
    private BloqueRepository bloqueRepository;

    @Mock
    private PisoRepository pisoRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @InjectMocks
    private EspacioService espacioService;

    private final Pageable pageable = PageRequest.of(0, 20);

    private final LocalDateTime inicio = LocalDateTime.of(2026, 11, 2, 15, 0);
    private final LocalDateTime fin = LocalDateTime.of(2026, 11, 2, 16, 0);

    @Test
    void listar_sedeVacia_retornaPaginaVacia() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(false);

        PageResponse<EspacioResponse> result =
                espacioService.listar(null, null, null, null, null, null, null, pageable);

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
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
        when(disponibilidad.ocupados(List.of(10), inicio.toLocalDate(),
                inicio.toLocalTime(), fin.toLocalTime())).thenReturn(Set.of(10));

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
        when(disponibilidad.ocupados(List.of(10), inicio.toLocalDate(),
                inicio.toLocalTime(), fin.toLocalTime())).thenReturn(Set.of(10));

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

    //@HU-25 - el doble bloqueo de un cambio vigente se refleja en la
    //disponibilidad pública: habitual y nuevo quedan no disponibles.
    @Test
    void listar_conRango_cambioVigenteMarcaAmbosSalonesNoDisponibles() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio uno = espacioDePrueba();
        Espacio dos = espacioDePrueba();
        dos.setId(11);
        dos.setCodigo("SAL-102");
        dos.setNombre("Salon 102");
        Page<Espacio> page = new PageImpl<>(List.of(uno, dos), pageable, 2);
        when(espacioRepository.filtrarEspacios(1, null, null, null, null, pageable)).thenReturn(page);
        when(disponibilidad.ocupados(List.of(10, 11), inicio.toLocalDate(),
                inicio.toLocalTime(), fin.toLocalTime())).thenReturn(Set.of(10, 11));

        List<EspacioResponse> dtos = espacioService
                .listar(null, null, null, null, null, inicio, fin, pageable).getContent();

        assertThat(dtos).hasSize(2)
                .allMatch(dto -> Boolean.FALSE.equals(dto.getDisponible()));
    }

    //@HU-25 - tras cancelar el cambio el salón nuevo vuelve a estar libre y
    //solo sigue ocupado el habitual de la clase.
    @Test
    void listar_conRango_cancelacionDejaDisponibleElSalonNuevo() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio uno = espacioDePrueba();
        Espacio dos = espacioDePrueba();
        dos.setId(11);
        dos.setCodigo("SAL-102");
        dos.setNombre("Salon 102");
        Page<Espacio> page = new PageImpl<>(List.of(uno, dos), pageable, 2);
        when(espacioRepository.filtrarEspacios(1, null, null, null, null, pageable)).thenReturn(page);
        when(disponibilidad.ocupados(List.of(10, 11), inicio.toLocalDate(),
                inicio.toLocalTime(), fin.toLocalTime())).thenReturn(Set.of(10));

        List<EspacioResponse> dtos = espacioService
                .listar(null, null, null, null, null, inicio, fin, pageable).getContent();

        assertThat(dtos.get(0).getDisponible()).isFalse();
        assertThat(dtos.get(1).getDisponible()).isTrue();
    }

    @Test
    void listar_conRango_salonDeshabilitadoNoSeAnunciaDisponible() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio espacio = espacioDePrueba();
        espacio.setEstado(EstadoEspacio.DESHABILITADO);
        Page<Espacio> page = new PageImpl<>(List.of(espacio), pageable, 1);
        when(espacioRepository.filtrarEspacios(1, null, null, null, null, pageable)).thenReturn(page);
        when(disponibilidad.ocupados(List.of(10), inicio.toLocalDate(),
                inicio.toLocalTime(), fin.toLocalTime())).thenReturn(Set.of());

        EspacioResponse dto = espacioService
                .listar(null, null, null, null, null, inicio, fin, pageable)
                .getContent().get(0);

        assertThat(dto.getDisponible()).isFalse();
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

    @Test
    void listar_soloDisponibles_ocultaOcupadosYDeshabilitadosYRecalculaTotal() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio ocupado = espacioDePrueba();
        Espacio libre = espacioDePrueba();
        libre.setId(11);
        libre.setCodigo("SAL-102");
        Espacio deshabilitado = espacioDePrueba();
        deshabilitado.setId(12);
        deshabilitado.setCodigo("SAL-103");
        deshabilitado.setEstado(EstadoEspacio.DESHABILITADO);
        Page<Espacio> page = new PageImpl<>(List.of(ocupado, libre, deshabilitado), pageable, 3);
        when(espacioRepository.filtrarEspacios(eq(1), isNull(), isNull(), isNull(), isNull(),
                any(Pageable.class))).thenReturn(page);
        when(disponibilidad.ocupados(List.of(10, 11, 12), inicio.toLocalDate(),
                inicio.toLocalTime(), fin.toLocalTime())).thenReturn(Set.of(10));

        PageResponse<EspacioResponse> result = espacioService.listar(null, null, null, null,
                null, inicio, fin, PageRequest.of(0, 20), true);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getCodigo()).isEqualTo("SAL-102");
        assertThat(result.getContent().get(0).getDisponible()).isTrue();
        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getTotalPages()).isEqualTo(1);
    }

    @Test
    void listar_soloDisponibles_paginaSobreResultadosFiltrados() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);
        Espacio primero = espacioDePrueba();
        Espacio segundo = espacioDePrueba();
        segundo.setId(11);
        segundo.setCodigo("SAL-102");
        Page<Espacio> page = new PageImpl<>(List.of(primero, segundo), pageable, 2);
        when(espacioRepository.filtrarEspacios(eq(1), isNull(), isNull(), isNull(), isNull(),
                any(Pageable.class))).thenReturn(page);
        when(disponibilidad.ocupados(List.of(10, 11), inicio.toLocalDate(),
                inicio.toLocalTime(), fin.toLocalTime())).thenReturn(Set.of());

        PageResponse<EspacioResponse> paginaDos = espacioService.listar(null, null, null, null,
                null, inicio, fin, PageRequest.of(1, 1), true);

        assertThat(paginaDos.getContent()).hasSize(1);
        assertThat(paginaDos.getContent().get(0).getCodigo()).isEqualTo("SAL-102");
        assertThat(paginaDos.getTotalElements()).isEqualTo(2);
        assertThat(paginaDos.getTotalPages()).isEqualTo(2);
        assertThat(paginaDos.getPage()).isEqualTo(1);
    }

    @Test
    void listar_soloDisponibles_sinRangoLanzaSolicitudInvalida() {
        when(sedeService.resolverSedeId(null)).thenReturn(1);
        when(espacioRepository.existsBySedeId(1)).thenReturn(true);

        assertThatThrownBy(() -> espacioService.listar(null, null, null, null, null,
                null, null, pageable, true))
                .isInstanceOf(SolicitudEspacioInvalidaException.class)
                .hasMessage("inicio y fin son obligatorios cuando soloDisponibles=true");
    }

    @Test
    void crear_sinUbicacion_guardaPisoNullYEstadoDisponible() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(tipoEspacioRepository.findById(1)).thenReturn(Optional.of(tipoEspacio()));
        when(espacioRepository.existsBySedeIdAndCodigo(2, "CANCHA-1")).thenReturn(false);
        when(espacioRepository.saveAndFlush(any(Espacio.class))).thenAnswer(invocation -> {
            Espacio guardado = invocation.getArgument(0);
            guardado.setId(10);
            return guardado;
        });

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo(" cancha-1 ")
                .nombre(" Cancha principal ")
                .build();

        EspacioResponse result = espacioService.crear(request, CORREO_ADMIN);

        ArgumentCaptor<Espacio> captor = ArgumentCaptor.forClass(Espacio.class);
        verify(espacioRepository).saveAndFlush(captor.capture());
        Espacio guardado = captor.getValue();

        assertThat(result.getId()).isEqualTo(10);
        assertThat(guardado.getPiso()).isNull();
        assertThat(guardado.getCodigo()).isEqualTo("CANCHA-1");
        assertThat(guardado.getNombre()).isEqualTo("Cancha principal");
        assertThat(guardado.getEstado()).isEqualTo(EstadoEspacio.DISPONIBLE);
        assertThat(guardado.getSede().getId()).isEqualTo(2);
        verify(pisoRepository, never()).insertarSiNoExiste(any(), any());
    }

    @Test
    void crear_conBloqueYPisoNuevo_creaPisoOnDemand() {
        Sede sede = adminConSede().getSede();
        Bloque bloque = bloque(3, "A", 4, sede);
        Piso piso = Piso.builder().id(20).numero(2).bloque(bloque).build();

        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(3)).thenReturn(Optional.of(bloque));
        when(pisoRepository.findByBloqueIdAndNumero(3, 2)).thenReturn(Optional.of(piso));
        when(tipoEspacioRepository.findById(1)).thenReturn(Optional.of(tipoEspacio()));
        when(espacioRepository.existsBySedeIdAndCodigo(2, "SAL-201")).thenReturn(false);
        when(espacioRepository.saveAndFlush(any(Espacio.class))).thenAnswer(invocation -> {
            Espacio guardado = invocation.getArgument(0);
            guardado.setId(11);
            return guardado;
        });

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("sal-201")
                .nombre("Salón 201")
                .bloqueId(3)
                .piso(2)
                .build();

        EspacioResponse result = espacioService.crear(request, CORREO_ADMIN);

        verify(pisoRepository).insertarSiNoExiste(3, 2);
        verify(pisoRepository).findByBloqueIdAndNumero(3, 2);
        assertThat(result.getPisoId()).isEqualTo(20);
        assertThat(result.getPisoNumero()).isEqualTo(2);
        assertThat(result.getBloqueId()).isEqualTo(3);
        assertThat(result.getBloqueNombre()).isEqualTo("A");
    }

    @Test
    void crear_conPisoExistente_reutilizaElMismoPiso() {
        Sede sede = adminConSede().getSede();
        Bloque bloque = bloque(3, "A", 4, sede);
        Piso piso = Piso.builder().id(20).numero(2).bloque(bloque).build();

        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(3)).thenReturn(Optional.of(bloque));
        when(pisoRepository.findByBloqueIdAndNumero(3, 2)).thenReturn(Optional.of(piso));
        when(tipoEspacioRepository.findById(1)).thenReturn(Optional.of(tipoEspacio()));
        when(espacioRepository.existsBySedeIdAndCodigo(2, "SAL-202")).thenReturn(false);
        when(espacioRepository.saveAndFlush(any(Espacio.class))).thenAnswer(invocation -> {
            Espacio guardado = invocation.getArgument(0);
            guardado.setId(12);
            return guardado;
        });

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-202")
                .nombre("Salón 202")
                .bloqueId(3)
                .piso(2)
                .build();

        EspacioResponse result = espacioService.crear(request, CORREO_ADMIN);

        verify(pisoRepository).insertarSiNoExiste(3, 2);
        assertThat(result.getPisoId()).isEqualTo(20);
    }

    @Test
    void crear_soloBloque_lanzaSolicitudInvalida() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-301")
                .nombre("Salón 301")
                .bloqueId(3)
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(SolicitudEspacioInvalidaException.class)
                .hasMessage("Debes indicar bloque y piso juntos");
    }

    @Test
    void crear_soloPiso_lanzaSolicitudInvalida() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-302")
                .nombre("Salón 302")
                .piso(2)
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(SolicitudEspacioInvalidaException.class)
                .hasMessage("Debes indicar bloque y piso juntos");
    }

    @Test
    void crear_pisoMayorQueBloque_lanzaSolicitudInvalida() {
        Sede sede = adminConSede().getSede();
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(3))
                .thenReturn(Optional.of(bloque(3, "A", 4, sede)));

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-501")
                .nombre("Salón 501")
                .bloqueId(3)
                .piso(5)
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(SolicitudEspacioInvalidaException.class)
                .hasMessage("El piso debe estar entre 1 y 4");
    }

    @Test
    void crear_pisoCero_lanzaSolicitudInvalida() {
        Sede sede = adminConSede().getSede();
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(3))
                .thenReturn(Optional.of(bloque(3, "A", 4, sede)));

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-000")
                .nombre("Salón 000")
                .bloqueId(3)
                .piso(0)
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(SolicitudEspacioInvalidaException.class)
                .hasMessage("El piso debe estar entre 1 y 4");
    }

    @Test
    void crear_bloqueDeOtraSede_lanzaReferenciaNoEncontrada() {
        Sede otraSede = Sede.builder().id(99).nombre("Otra").build();
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(3))
                .thenReturn(Optional.of(bloque(3, "A", 4, otraSede)));

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-401")
                .nombre("Salón 401")
                .bloqueId(3)
                .piso(2)
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(EspacioReferenciaNoEncontradaException.class)
                .hasMessage("Bloque no encontrado");
    }

    @Test
    void crear_bloqueInexistente_lanzaReferenciaNoEncontrada() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(bloqueRepository.findById(3)).thenReturn(Optional.empty());

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-402")
                .nombre("Salón 402")
                .bloqueId(3)
                .piso(2)
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(EspacioReferenciaNoEncontradaException.class)
                .hasMessage("Bloque no encontrado");
    }

    @Test
    void crear_tipoInexistente_lanzaReferenciaNoEncontrada() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(tipoEspacioRepository.findById(99)).thenReturn(Optional.empty());

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(99)
                .codigo("SAL-403")
                .nombre("Salón 403")
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(EspacioReferenciaNoEncontradaException.class)
                .hasMessage("Tipo de espacio no encontrado");
    }

    @Test
    void crear_codigoDuplicado_lanzaEspacioDuplicado() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(tipoEspacioRepository.findById(1)).thenReturn(Optional.of(tipoEspacio()));
        when(espacioRepository.existsBySedeIdAndCodigo(2, "SAL-101")).thenReturn(true);

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo(" sal-101 ")
                .nombre("Salón 101")
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(EspacioDuplicadoException.class);
    }

    @Test
    void crear_dataIntegrityViolation_lanzaEspacioDuplicado() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(tipoEspacioRepository.findById(1)).thenReturn(Optional.of(tipoEspacio()));
        when(espacioRepository.existsBySedeIdAndCodigo(2, "SAL-102")).thenReturn(false);
        when(espacioRepository.saveAndFlush(any(Espacio.class)))
                .thenThrow(new DataIntegrityViolationException("duplicado"));

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-102")
                .nombre("Salón 102")
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(EspacioDuplicadoException.class);
    }

    @Test
    void crear_adminSinSede_lanzaAdminSinSede() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminSinSede()));

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-103")
                .nombre("Salón 103")
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(AdminSinSedeException.class);
    }

    @Test
    void crear_adminInexistente_lanzaReferenciaNoEncontrada() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.empty());

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1)
                .codigo("SAL-104")
                .nombre("Salón 104")
                .build();

        assertThatThrownBy(() -> espacioService.crear(request, CORREO_ADMIN))
                .isInstanceOf(EspacioReferenciaNoEncontradaException.class)
                .hasMessage("Usuario administrador no encontrado");
    }

    @Test
    void editar_actualizaCodigoNombreTipoYUbicacion() {
        Sede sede = adminConSede().getSede();
        Bloque bloque = bloque(3, "A", 4, sede);
        Piso piso = Piso.builder().id(20).numero(2).bloque(bloque).build();
        Espacio espacio = espacioAdmin(5, piso);

        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(espacioRepository.findById(5)).thenReturn(Optional.of(espacio));
        when(tipoEspacioRepository.findById(2))
                .thenReturn(Optional.of(TipoEspacio.builder().id(2).nombre("Laboratorio").build()));
        when(bloqueRepository.findById(3)).thenReturn(Optional.of(bloque));
        when(pisoRepository.findByBloqueIdAndNumero(3, 2)).thenReturn(Optional.of(piso));
        when(espacioRepository.existsBySedeIdAndCodigoAndIdNot(2, "LAB-201", 5)).thenReturn(false);
        when(espacioRepository.saveAndFlush(any(Espacio.class))).thenAnswer(inv -> inv.getArgument(0));

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(2)
                .codigo("lab-201")
                .nombre("Laboratorio 201")
                .bloqueId(3)
                .piso(2)
                .build();

        EspacioResponse result = espacioService.editar(5, request, CORREO_ADMIN);

        assertThat(result.getCodigo()).isEqualTo("LAB-201");
        assertThat(result.getNombre()).isEqualTo("Laboratorio 201");
        assertThat(result.getTipoEspacioId()).isEqualTo(2);
        assertThat(result.getPisoId()).isEqualTo(20);
    }

    @Test
    void editar_noExistente_lanza404() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(espacioRepository.findById(99)).thenReturn(Optional.empty());

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1).codigo("SAL-1").nombre("S").build();

        assertThatThrownBy(() -> espacioService.editar(99, request, CORREO_ADMIN))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("Espacio no encontrado");
    }

    @Test
    void editar_codigoDuplicado_lanzaEspacioDuplicado() {
        Sede sede = adminConSede().getSede();
        Espacio espacio = espacioAdmin(5, null);
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(espacioRepository.findById(5)).thenReturn(Optional.of(espacio));
        when(tipoEspacioRepository.findById(1)).thenReturn(Optional.of(tipoEspacio()));
        when(espacioRepository.existsBySedeIdAndCodigoAndIdNot(2, "SAL-999", 5)).thenReturn(true);

        EspacioRequest request = EspacioRequest.builder()
                .tipoEspacioId(1).codigo("SAL-999").nombre("Salón").build();

        assertThatThrownBy(() -> espacioService.editar(5, request, CORREO_ADMIN))
                .isInstanceOf(EspacioDuplicadoException.class);
    }

    @Test
    void cambiarEstado_valido_actualizaEstado() {
        Sede sede = adminConSede().getSede();
        Espacio espacio = espacioAdmin(5, null);
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(espacioRepository.findById(5)).thenReturn(Optional.of(espacio));
        when(espacioRepository.saveAndFlush(any(Espacio.class))).thenAnswer(inv -> inv.getArgument(0));

        EspacioResponse result = espacioService.cambiarEstado(5, "deshabilitado", CORREO_ADMIN);

        assertThat(result.getEstado()).isEqualTo("DESHABILITADO");
    }

    @Test
    void cambiarEstado_invalido_lanzaSolicitudInvalida() {
        Sede sede = adminConSede().getSede();
        Espacio espacio = espacioAdmin(5, null);
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(espacioRepository.findById(5)).thenReturn(Optional.of(espacio));

        assertThatThrownBy(() -> espacioService.cambiarEstado(5, "ROTO", CORREO_ADMIN))
                .isInstanceOf(SolicitudEspacioInvalidaException.class)
                .hasMessage("El estado debe ser DISPONIBLE o DESHABILITADO");
    }

    @Test
    void eliminar_sinDependencias_borra() {
        Sede sede = adminConSede().getSede();
        Espacio espacio = espacioAdmin(5, null);
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(espacioRepository.findById(5)).thenReturn(Optional.of(espacio));

        espacioService.eliminar(5, CORREO_ADMIN);

        verify(espacioRepository).delete(espacio);
        verify(espacioRepository).flush();
    }

    @Test
    void eliminar_enUso_lanzaEspacioEnUso() {
        Sede sede = adminConSede().getSede();
        Espacio espacio = espacioAdmin(5, null);
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(espacioRepository.findById(5)).thenReturn(Optional.of(espacio));
        doThrow(new DataIntegrityViolationException("fk")).when(espacioRepository).flush();

        assertThatThrownBy(() -> espacioService.eliminar(5, CORREO_ADMIN))
                .isInstanceOf(EspacioEnUsoException.class);
    }

    @Test
    void eliminar_noExistente_lanza404() {
        when(usuarioRepository.findByCorreoInstitucional(CORREO_ADMIN))
                .thenReturn(Optional.of(adminConSede()));
        when(espacioRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> espacioService.eliminar(99, CORREO_ADMIN))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("Espacio no encontrado");
    }

    private Espacio espacioAdmin(Integer id, Piso piso) {
        return Espacio.builder()
                .id(id)
                .sede(Sede.builder().id(2).nombre("Palmira").build())
                .tipoEspacio(tipoEspacio())
                .piso(piso)
                .codigo("SAL-" + id)
                .nombre("Salón " + id)
                .estado(EstadoEspacio.DISPONIBLE)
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

    private TipoEspacio tipoEspacio() {
        return TipoEspacio.builder().id(1).nombre("Salón").build();
    }

    private Bloque bloque(Integer id, String nombre, Integer pisos, Sede sede) {
        return Bloque.builder().id(id).nombre(nombre).pisos(pisos).sede(sede).build();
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
                .estado(EstadoEspacio.DISPONIBLE)
                .build();
    }
}
