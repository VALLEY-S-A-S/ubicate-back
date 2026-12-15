package com.valley.ubicate.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

@Service
public class EspacioService {

    private final EspacioRepository espacioRepository;
    private final DisponibilidadEspacioService disponibilidad;
    private final SedeService sedeService;
    private final TipoEspacioRepository tipoEspacioRepository;
    private final BloqueRepository bloqueRepository;
    private final PisoRepository pisoRepository;
    private final UsuarioRepository usuarioRepository;

    public EspacioService(EspacioRepository espacioRepository,
            DisponibilidadEspacioService disponibilidad,
            SedeService sedeService,
            TipoEspacioRepository tipoEspacioRepository,
            BloqueRepository bloqueRepository,
            PisoRepository pisoRepository,
            UsuarioRepository usuarioRepository) {
        this.espacioRepository = espacioRepository;
        this.disponibilidad = disponibilidad;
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
    //@esteban moreno
    //@Transactional abre la sesion durante el mapeo para evitar
    //LazyInitializationException; luego se cambiara por @EntityGraph en el repo
    @Transactional(readOnly = true)
    public PageResponse<EspacioResponse> listar(Integer sedeId, Integer tipoEspacioId,
            Integer pisoId, Integer bloqueId, String q,
            LocalDateTime inicio, LocalDateTime fin, Pageable pageable) {
        return listar(sedeId, tipoEspacioId, pisoId, bloqueId, q, inicio, fin, pageable, false);
    }

    @Transactional(readOnly = true)
    public PageResponse<EspacioResponse> listar(Integer sedeId, Integer tipoEspacioId,
            Integer pisoId, Integer bloqueId, String q,
            LocalDateTime inicio, LocalDateTime fin, Pageable pageable, boolean soloDisponibles) {
        Integer idSedeResuelta = sedeService.resolverSedeId(sedeId);
        if (!espacioRepository.existsBySedeId(idSedeResuelta)) {
            // La sede no tiene espacios registrados: devolver pagina vacia (200)
            // en lugar de 404, para que el panel muestre su estado vacio (HU-13 #9)
            // y el boton de crear siga disponible.
            return PageResponse.of(Page.<EspacioResponse>empty(pageable));
        }
        if (!soloDisponibles) {
            Page<EspacioResponse> page = espacioRepository
                    .filtrarEspacios(idSedeResuelta, tipoEspacioId, pisoId, bloqueId, q, pageable)
                    .map(this::toDto);

            if (inicio != null && fin != null) {
                marcarDisponibilidad(page.getContent(), inicio, fin);
            }
            return PageResponse.of(page);
        }
        if (inicio == null || fin == null) {
            throw new SolicitudEspacioInvalidaException("inicio",
                    "inicio y fin son obligatorios cuando soloDisponibles=true");
        }

        // La disponibilidad depende de clases, reservas y cambios puntuales:
        // se resuelve antes de paginar para que el total y las paginas solo
        // cuenten espacios realmente disponibles en el rango consultado.
        Pageable sinLimite = PageRequest.of(0, Integer.MAX_VALUE, pageable.getSort());
        List<EspacioResponse> disponibles = new ArrayList<>(espacioRepository
                .filtrarEspacios(idSedeResuelta, tipoEspacioId, pisoId, bloqueId, q, sinLimite)
                .getContent().stream().map(this::toDto).toList());
        marcarDisponibilidad(disponibles, inicio, fin);
        disponibles.removeIf(espacio -> !Boolean.TRUE.equals(espacio.getDisponible()));

        int pageNumber = pageable.isPaged() ? pageable.getPageNumber() : 0;
        int pageSize = pageable.isPaged() ? pageable.getPageSize() : disponibles.size();
        int total = disponibles.size();
        int from = (int) Math.min((long) pageNumber * pageSize, total);
        int to = Math.min(from + pageSize, total);
        List<EspacioResponse> contenido = pageSize <= 0 || from >= to
                ? List.of()
                : disponibles.subList(from, to);
        int totalPages = pageSize <= 0 ? 0 : (int) Math.ceil((double) total / pageSize);
        return PageResponse.<EspacioResponse>builder()
                .content(contenido)
                .page(pageNumber)
                .size(pageSize)
                .totalElements(total)
                .totalPages(totalPages)
                .build();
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
                .estado(EstadoEspacio.DISPONIBLE)
                .capacidad(request.getCapacidad())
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
        espacio.setCapacidad(request.getCapacidad());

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

        espacio.setEstado(EstadoEspacio.valueOf(estadoNormalizado));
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
    //calcula que espacios de la pagina estan ocupados en el rango consultado.
    //@HU-25 - delega en el validador compartido: clases, reservas y cambios
    //puntuales vigentes (doble bloqueo) se resuelven en un solo lugar.
    private void marcarDisponibilidad(List<EspacioResponse> espacios,
            LocalDateTime inicio, LocalDateTime fin) {
        List<Integer> ids = espacios.stream().map(EspacioResponse::getId).toList();
        if (ids.isEmpty()) {
            return;
        }
        Set<Integer> ocupados = disponibilidad.ocupados(
                ids, inicio.toLocalDate(), inicio.toLocalTime(), fin.toLocalTime());
        //@HU-25 - un salón deshabilitado nunca se anuncia como disponible, ni
        //aunque no tenga cruces en el rango consultado.
        espacios.forEach(e -> e.setDisponible(!ocupados.contains(e.getId())
                && !EstadoEspacio.DESHABILITADO.name().equals(e.getEstado())));
    }

    //@esteban moreno
    //mapea la entidad a dto incluyendo ids y nombres de sus relaciones,
    //con piso y bloque nulos cuando el espacio no tiene piso asignado
    private EspacioResponse toDto(Espacio e) {
        EspacioResponse.EspacioResponseBuilder b = EspacioResponse.builder()
                .id(e.getId())
                .codigo(e.getCodigo())
                .nombre(e.getNombre())
                .estado(e.getEstado() == null ? null : e.getEstado().name())
                .sedeId(e.getSede().getId())
                .sedeNombre(e.getSede().getNombre())
                .tipoEspacioId(e.getTipoEspacio().getId())
                .tipoEspacioNombre(e.getTipoEspacio().getNombre())
                .capacidad(e.getCapacidad());
        if (e.getPiso() != null) {
            b.pisoId(e.getPiso().getId())
                    .pisoNumero(e.getPiso().getNumero())
                    .bloqueId(e.getPiso().getBloque().getId())
                    .bloqueNombre(e.getPiso().getBloque().getNombre());
        }
        return b.build();
    }
}
