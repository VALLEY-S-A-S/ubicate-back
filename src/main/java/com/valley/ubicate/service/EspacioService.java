package com.valley.ubicate.service;

import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.EspacioRequest;
import com.valley.ubicate.dto.EspacioResponse;
import com.valley.ubicate.dto.PageResponse;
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

@Service
public class EspacioService {

    private final EspacioRepository espacioRepository;
    private final SedeService sedeService;
    private final TipoEspacioRepository tipoEspacioRepository;
    private final BloqueRepository bloqueRepository;
    private final PisoRepository pisoRepository;
    private final UsuarioRepository usuarioRepository;

    public EspacioService(EspacioRepository espacioRepository, SedeService sedeService,
            TipoEspacioRepository tipoEspacioRepository, BloqueRepository bloqueRepository,
            PisoRepository pisoRepository, UsuarioRepository usuarioRepository) {
        this.espacioRepository = espacioRepository;
        this.sedeService = sedeService;
        this.tipoEspacioRepository = tipoEspacioRepository;
        this.bloqueRepository = bloqueRepository;
        this.pisoRepository = pisoRepository;
        this.usuarioRepository = usuarioRepository;
    }

    //@esteban moreno
    //lista los espacios de la sede aplicando los filtros opcionales; si la
    //sede no tiene espacios lanza 404, si el filtro no coincide devuelve 200
    //con pagina vacia para que el movil muestre su empty-state
    @Transactional(readOnly = true)
    public PageResponse<EspacioResponse> listar(Integer sedeId, Integer tipoEspacioId,
            Integer pisoId, Integer bloqueId, Pageable pageable) {
        Integer idSedeResuelta = sedeService.resolverSedeId(sedeId);
        if (!espacioRepository.existsBySedeId(idSedeResuelta)) {
            throw new RecursoNoEncontradoException("No hay espacios en el sistema");
        }
        Page<EspacioResponse> page = espacioRepository
                .filtrarEspacios(idSedeResuelta, tipoEspacioId, pisoId, bloqueId, pageable)
                .map(this::toDto);
        return PageResponse.of(page);
    }

    @Transactional
    public EspacioResponse crear(EspacioRequest request, String correoAdmin) {
        Sede sede = resolverSedeAdmin(correoAdmin);
        Piso piso = resolverPiso(request, sede);

        TipoEspacio tipoEspacio = tipoEspacioRepository.findById(request.getTipoEspacioId())
                .orElseThrow(() -> new EspacioReferenciaNoEncontradaException(
                        "tipoEspacioId", "Tipo de espacio no encontrado"));

        String codigo = request.getCodigo().trim().toUpperCase(Locale.ROOT);
        if (espacioRepository.existsBySedeIdAndCodigo(sede.getId(), codigo)) {
            throw new EspacioDuplicadoException();
        }

        Espacio espacio = Espacio.builder()
                .sede(sede)
                .piso(piso)
                .tipoEspacio(tipoEspacio)
                .codigo(codigo)
                .nombre(request.getNombre().trim())
                .estado("DISPONIBLE")
                .build();

        try {
            espacio = espacioRepository.saveAndFlush(espacio);
        } catch (DataIntegrityViolationException e) {
            throw new EspacioDuplicadoException();
        }

        return toDto(espacio);
    }

    @Transactional
    public EspacioResponse editar(Integer id, EspacioRequest request, String correoAdmin) {
        Sede sede = resolverSedeAdmin(correoAdmin);
        Espacio espacio = resolverEspacio(id, sede);

        TipoEspacio tipoEspacio = tipoEspacioRepository.findById(request.getTipoEspacioId())
                .orElseThrow(() -> new EspacioReferenciaNoEncontradaException(
                        "tipoEspacioId", "Tipo de espacio no encontrado"));

        Piso piso = resolverPiso(request, sede);

        String codigo = request.getCodigo().trim().toUpperCase(Locale.ROOT);
        if (espacioRepository.existsBySedeIdAndCodigoAndIdNot(sede.getId(), codigo, id)) {
            throw new EspacioDuplicadoException();
        }

        espacio.setTipoEspacio(tipoEspacio);
        espacio.setPiso(piso);
        espacio.setCodigo(codigo);
        espacio.setNombre(request.getNombre().trim());

        try {
            espacio = espacioRepository.saveAndFlush(espacio);
        } catch (DataIntegrityViolationException e) {
            throw new EspacioDuplicadoException();
        }

        return toDto(espacio);
    }

    @Transactional
    public EspacioResponse cambiarEstado(Integer id, String estado, String correoAdmin) {
        Sede sede = resolverSedeAdmin(correoAdmin);
        Espacio espacio = resolverEspacio(id, sede);

        String estadoNormalizado = estado == null ? "" : estado.trim().toUpperCase(Locale.ROOT);
        if (!"DISPONIBLE".equals(estadoNormalizado) && !"DESHABILITADO".equals(estadoNormalizado)) {
            throw new SolicitudEspacioInvalidaException("estado",
                    "El estado debe ser DISPONIBLE o DESHABILITADO");
        }

        espacio.setEstado(estadoNormalizado);
        return toDto(espacioRepository.saveAndFlush(espacio));
    }

    @Transactional
    public void eliminar(Integer id, String correoAdmin) {
        Sede sede = resolverSedeAdmin(correoAdmin);
        Espacio espacio = resolverEspacio(id, sede);

        try {
            espacioRepository.delete(espacio);
            espacioRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new EspacioEnUsoException();
        }
    }

    private Espacio resolverEspacio(Integer id, Sede sede) {
        Espacio espacio = espacioRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Espacio no encontrado"));

        if (espacio.getSede() == null || !espacio.getSede().getId().equals(sede.getId())) {
            throw new RecursoNoEncontradoException("Espacio no encontrado");
        }

        return espacio;
    }

    private Sede resolverSedeAdmin(String correoAdmin) {
        Usuario admin = usuarioRepository.findByCorreoInstitucional(correoAdmin)
                .orElseThrow(() -> new EspacioReferenciaNoEncontradaException(
                        "admin", "Usuario administrador no encontrado"));

        if (admin.getSede() == null) {
            throw new AdminSinSedeException();
        }

        return admin.getSede();
    }

    private Piso resolverPiso(EspacioRequest request, Sede sede) {
        boolean tieneBloque = request.getBloqueId() != null;
        boolean tienePiso = request.getPiso() != null;

        if (tieneBloque != tienePiso) {
            String campo = tieneBloque ? "piso" : "bloqueId";
            throw new SolicitudEspacioInvalidaException(campo, "Debes indicar bloque y piso juntos");
        }

        if (!tieneBloque) {
            return null;
        }

        Bloque bloque = bloqueRepository.findById(request.getBloqueId())
                .orElseThrow(() -> new EspacioReferenciaNoEncontradaException(
                        "bloqueId", "Bloque no encontrado"));

        if (bloque.getSede() == null || !bloque.getSede().getId().equals(sede.getId())) {
            throw new EspacioReferenciaNoEncontradaException("bloqueId", "Bloque no encontrado");
        }

        if (request.getPiso() < 1 || request.getPiso() > bloque.getPisos()) {
            throw new SolicitudEspacioInvalidaException("piso",
                    "El piso debe estar entre 1 y " + bloque.getPisos());
        }

        pisoRepository.insertarSiNoExiste(bloque.getId(), request.getPiso());

        return pisoRepository.findByBloqueIdAndNumero(bloque.getId(), request.getPiso())
                .orElseThrow(() -> new EspacioReferenciaNoEncontradaException(
                        "piso", "No se pudo crear el piso"));
    }

    //@esteban moreno
    //mapea la entidad a dto incluyendo ids y nombres de sus relaciones,
    //con piso y bloque nulos cuando el espacio no tiene piso asignado
    private EspacioResponse toDto(Espacio e) {
        EspacioResponse.EspacioResponseBuilder b = EspacioResponse.builder()
                .id(e.getId())
                .codigo(e.getCodigo())
                .nombre(e.getNombre())
                .estado(e.getEstado())
                .sedeId(e.getSede().getId())
                .sedeNombre(e.getSede().getNombre())
                .tipoEspacioId(e.getTipoEspacio().getId())
                .tipoEspacioNombre(e.getTipoEspacio().getNombre());
        if (e.getPiso() != null) {
            b.pisoId(e.getPiso().getId())
                    .pisoNumero(e.getPiso().getNumero())
                    .bloqueId(e.getPiso().getBloque().getId())
                    .bloqueNombre(e.getPiso().getBloque().getNombre());
        }
        return b.build();
    }
}
