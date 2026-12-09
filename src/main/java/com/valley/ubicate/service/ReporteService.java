package com.valley.ubicate.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.EvidenciaReporteResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.dto.ReporteRequest;
import com.valley.ubicate.dto.ReporteResponse;
import com.valley.ubicate.dto.TipoAnomaliaResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.ElementoCatalogo;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.EvidenciaReporte;
import com.valley.ubicate.model.Reporte;
import com.valley.ubicate.model.TipoAnomalia;
import com.valley.ubicate.model.UnidadElemento;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.ElementoCatalogoRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.EvidenciaReporteRepository;
import com.valley.ubicate.repository.MatriculaRepository;
import com.valley.ubicate.repository.ReporteRepository;
import com.valley.ubicate.repository.TipoAnomaliaRepository;
import com.valley.ubicate.repository.UnidadElementoRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

@Service
// HU-33: reglas de creacion, consulta, atencion y evidencia de reportes.
public class ReporteService {

    private static final String PENDIENTE = "PENDIENTE";
    private static final String COMPLETADO = "COMPLETADO";
    private static final String LOGISTICA = "LOGISTICA";
    private static final String TIPO_ASEO = "FALTA DE ASEO";

    private final ReporteRepository reporteRepository;
    private final EvidenciaReporteRepository evidenciaRepository;
    private final TipoAnomaliaRepository tipoAnomaliaRepository;
    private final EspacioRepository espacioRepository;
    private final UsuarioRepository usuarioRepository;
    private final MatriculaRepository matriculaRepository;
    private final UnidadElementoRepository unidadRepository;
    private final ElementoCatalogoRepository elementoRepository;
    private final NotificacionService notificacionService;
    private final CloudinaryEvidenciaStorage evidenciaStorage;

    public ReporteService(ReporteRepository reporteRepository,
            EvidenciaReporteRepository evidenciaRepository,
            TipoAnomaliaRepository tipoAnomaliaRepository,
            EspacioRepository espacioRepository,
            UsuarioRepository usuarioRepository,
            MatriculaRepository matriculaRepository,
            UnidadElementoRepository unidadRepository,
            ElementoCatalogoRepository elementoRepository,
            NotificacionService notificacionService,
            CloudinaryEvidenciaStorage evidenciaStorage) {
        this.reporteRepository = reporteRepository;
        this.evidenciaRepository = evidenciaRepository;
        this.tipoAnomaliaRepository = tipoAnomaliaRepository;
        this.espacioRepository = espacioRepository;
        this.usuarioRepository = usuarioRepository;
        this.matriculaRepository = matriculaRepository;
        this.unidadRepository = unidadRepository;
        this.elementoRepository = elementoRepository;
        this.notificacionService = notificacionService;
        this.evidenciaStorage = evidenciaStorage;
    }

    @Transactional
    // Crea el reporte para el usuario autenticado y guarda las evidencias opcionales.
    public ReporteResponse crear(ReporteRequest request, List<MultipartFile> evidencias, String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        Integer sedeId = sedeDe(usuario);

        Espacio espacio = espacioRepository.findById(request.getEspacioId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Espacio no encontrado"));

        if (espacio.getSede() == null || !sedeId.equals(espacio.getSede().getId())) {
            throw new RecursoNoEncontradoException("Espacio no encontrado");
        }
        if (espacio.getPiso() == null || !request.getPisoId().equals(espacio.getPiso().getId())) {
            throw new IllegalArgumentException("El piso no corresponde al espacio seleccionado.");
        }
        Bloque bloque = espacio.getPiso().getBloque();
        if (bloque == null || !request.getBloqueId().equals(bloque.getId())) {
            throw new IllegalArgumentException("El bloque no corresponde al espacio seleccionado.");
        }

        TipoAnomalia tipoAnomalia = tipoAnomaliaRepository.findById(request.getTipoAnomaliaId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Tipo de anomalia no encontrado"));

        ElementoCatalogo elemento = resolverElemento(espacio, tipoAnomalia, request.getElementoId());

        String descripcion = request.getDescripcion() == null ? "" : request.getDescripcion().trim();
        if (descripcion.isEmpty()) {
            throw new IllegalArgumentException("La descripcion es obligatoria.");
        }

        List<MultipartFile> archivos = evidencias == null
                ? List.of()
                : evidencias.stream()
                        .filter(archivo -> archivo != null && !archivo.isEmpty())
                        .toList();
        if (archivos.size() > ReporteEvidenciaStorage.MAX_EVIDENCIAS) {
            throw new IllegalArgumentException("Puedes adjuntar máximo 3 imágenes.");
        }
        long totalBytes = archivos.stream().mapToLong(MultipartFile::getSize).sum();
        if (totalBytes > ReporteEvidenciaStorage.MAX_TOTAL_BYTES) {
            throw new IllegalArgumentException("Las imágenes superan el tamaño total permitido.");
        }

        Reporte reporte = reporteRepository.saveAndFlush(Reporte.builder()
                .espacio(espacio)
                .tipoAnomalia(tipoAnomalia)
                .elemento(elemento)
                .elementoNombre(elemento == null ? null : elemento.getNombre())
                .reportadoPor(usuario)
                .descripcion(descripcion)
                .estado(PENDIENTE)
                .creadoEn(LocalDateTime.now())
                .build());

        List<CloudinaryEvidenciaStorage.StoredEvidence> almacenadas = new ArrayList<>();
        try {
            for (MultipartFile archivo : archivos) {
                CloudinaryEvidenciaStorage.StoredEvidence almacenada = evidenciaStorage.guardar(archivo);
                almacenadas.add(almacenada);
                evidenciaRepository.saveAndFlush(EvidenciaReporte.builder()
                        .reporte(reporte)
                        .publicId(almacenada.publicId())
                        .formato(almacenada.formato())
                        .urlSegura(almacenada.urlSegura())
                        .tipoArchivo(almacenada.tipoArchivo())
                        .creadoEn(LocalDateTime.now())
                        .build());
            }
        } catch (RuntimeException e) {
            for (CloudinaryEvidenciaStorage.StoredEvidence almacenada : almacenadas) {
                evidenciaStorage.eliminar(almacenada.publicId());
            }
            throw e;
        }

        notificacionService.crearParaReporte(reporte);
        return toResponse(reporte);
    }

    private ElementoCatalogo resolverElemento(Espacio espacio, TipoAnomalia tipoAnomalia, Integer elementoId) {
        if (!Boolean.TRUE.equals(tipoAnomalia.getRequiereElemento())) {
            if (elementoId != null) {
                throw new IllegalArgumentException("Este tipo de anomalia no requiere un elemento del inventario.");
            }
            return null;
        }
        if (elementoId == null) {
            throw new IllegalArgumentException("Selecciona el elemento del inventario.");
        }
        if (!unidadRepository.existsByEspacioIdAndElementoIdAndActivoTrue(espacio.getId(), elementoId)) {
            throw new IllegalArgumentException("El elemento no pertenece al inventario del espacio.");
        }
        return elementoRepository.findById(elementoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Elemento no encontrado"));
    }

    @Transactional(readOnly = true)
    // Historial del usuario autenticado.
    public List<ReporteResponse> listarMisReportes(String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        return reporteRepository.findMisReportes(usuario.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    // Cola de reportes pendientes de la sede para administracion y Logistica.
    public List<ReporteResponse> listarPendientes(String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario, RolesUsuario.REPORTES_PENDIENTES);
        Integer sedeId = sedeDe(usuario);
        return reporteRepository.findPendientesPorSede(sedeId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    // Historial global de la sede para administradores; Logistica solo consulta activos.
    public PageResponse<ReporteResponse> listarAdministracion(String correoUsuario, String estado,
            LocalDateTime desde, LocalDateTime hasta, String q, Integer tipoAnomaliaId,
            String rolReportante, String responsable, Integer espacioId, Integer bloqueId,
            Integer pisoId, int page, int size) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario, RolesUsuario.REPORTES_ATENCION);
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final.");
        }
        String estadoConsulta = normalizarEstado(estado);
        if (LOGISTICA.equals(rolDe(usuario))) {
            if (estadoConsulta != null && !PENDIENTE.equals(estadoConsulta)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Logistica solo puede consultar reportes pendientes.");
            }
            estadoConsulta = PENDIENTE;
        }
        Integer sedeId = sedeDe(usuario);
        LocalDateTime desdeConsulta = desde != null ? desde : LocalDateTime.of(1970, 1, 1, 0, 0);
        LocalDateTime hastaConsulta = hasta != null ? hasta : LocalDateTime.of(9999, 12, 31, 23, 59, 59);
        Page<ReporteResponse> resultado = reporteRepository
                .findAdministracion(sedeId, estadoConsulta, desdeConsulta, hastaConsulta,
                        normalizarTexto(q), tipoAnomaliaId, normalizarRol(rolReportante),
                        normalizarTexto(responsable), espacioId, bloqueId, pisoId,
                        PageRequest.of(page, size))
                .map(this::toResponse);
        return PageResponse.of(resultado);
    }

    @Transactional(readOnly = true)
    // Detalle permitido al dueño, administradores y personal de atencion de la sede.
    public ReporteResponse obtener(Integer id, String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        Reporte reporte = reporteRepository.findDetallePorId(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Reporte no encontrado"));
        validarLectura(reporte, usuario);
        return toDetalleResponse(reporte, puedeVerDatosPersonales(usuario));
    }

    @Transactional
    // Marca un reporte pendiente como completado. Logistica solo puede cerrar reportes de aseo.
    public ReporteResponse completar(Integer id, String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario, RolesUsuario.REPORTES_COMPLETAR);
        Reporte reporte = reporteRepository.findDetallePorId(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Reporte no encontrado"));
        validarMismaSede(reporte, usuario);

        if (COMPLETADO.equals(reporte.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El reporte ya fue completado.");
        }
        if (!PENDIENTE.equals(reporte.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El reporte no esta pendiente.");
        }
        if (LOGISTICA.equals(rolDe(usuario)) && !esReporteDeAseo(reporte)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Logistica solo puede completar reportes de aseo.");
        }

        reporte.setEstado(COMPLETADO);
        reporte.setCompletadoPor(usuario);
        reporte.setCompletadoEn(LocalDateTime.now());
        Reporte completado = reporteRepository.saveAndFlush(reporte);
        notificacionService.marcarLeidasPorReporte(completado.getId());
        notificacionService.notificarReporteCompletado(completado);
        return toResponse(completado);
    }

    @Transactional
    // Asigna (o quita, si unidadId es null) la unidad fisica que atiende el reporte.
    public ReporteResponse asignarUnidad(Integer id, Integer unidadId, String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario, RolesUsuario.REPORTES_COMPLETAR);
        Reporte reporte = reporteRepository.findDetallePorId(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Reporte no encontrado"));
        validarMismaSede(reporte, usuario);

        if (unidadId == null) {
            reporte.setUnidad(null);
        } else {
            UnidadElemento unidad = unidadRepository.findById(unidadId)
                    .orElseThrow(() -> new RecursoNoEncontradoException("Unidad no encontrada"));
            if (reporte.getEspacio() == null || unidad.getEspacio() == null
                    || !unidad.getEspacio().getId().equals(reporte.getEspacio().getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "La unidad no pertenece al espacio del reporte.");
            }
            reporte.setUnidad(unidad);
        }
        return toResponse(reporteRepository.saveAndFlush(reporte));
    }

    @Transactional(readOnly = true)
    // Devuelve la primera evidencia disponible si el usuario puede consultar el reporte.
    public EvidenciaDescargable obtenerEvidencia(Integer id, String correoUsuario) {
        validarAccesoReporte(id, correoUsuario);
        List<EvidenciaReporte> evidencias = evidenciaRepository.findByReporteIdOrderByIdAsc(id);
        if (evidencias.isEmpty()) {
            throw new RecursoNoEncontradoException("Evidencia no encontrada");
        }
        EvidenciaReporte evidencia = evidencias.stream()
                .filter(this::disponible)
                .findFirst()
                .orElseThrow(this::evidenciaExpirada);
        return evidenciaStorage.cargar(evidencia);
    }

    @Transactional(readOnly = true)
    // Devuelve una evidencia concreta validando que pertenezca al reporte.
    public EvidenciaDescargable obtenerEvidencia(Integer id, Integer evidenciaId, String correoUsuario) {
        validarAccesoReporte(id, correoUsuario);
        EvidenciaReporte evidencia = evidenciaRepository.findByIdAndReporteId(evidenciaId, id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Evidencia no encontrada"));
        if (!disponible(evidencia)) {
            throw evidenciaExpirada();
        }
        return evidenciaStorage.cargar(evidencia);
    }

    // La imagen ya fue borrada de Cloudinary; el reporte sigue disponible.
    private boolean disponible(EvidenciaReporte evidencia) {
        return evidencia.getExpiradaEn() == null;
    }

    private ResponseStatusException evidenciaExpirada() {
        return new ResponseStatusException(HttpStatus.GONE,
                "La imagen de la evidencia ya no esta disponible.");
    }

    private void validarAccesoReporte(Integer id, String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        Reporte reporte = reporteRepository.findDetallePorId(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Reporte no encontrado"));
        validarLectura(reporte, usuario);
    }

    @Transactional(readOnly = true)
    // Catalogo de tipos de anomalia usado por el formulario movil.
    public List<TipoAnomaliaResponse> listarTiposAnomalia() {
        return tipoAnomaliaRepository.findAllByOrderByNombreAsc().stream()
                .map(tipo -> TipoAnomaliaResponse.builder()
                        .id(tipo.getId())
                        .nombre(tipo.getNombre())
                        .requiereElemento(Boolean.TRUE.equals(tipo.getRequiereElemento()))
                        .build())
                .toList();
    }

    private Usuario buscarUsuario(String correoUsuario) {
        return usuarioRepository.findByCorreoInstitucional(correoUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
    }

    private Integer sedeDe(Usuario usuario) {
        if (usuario.getSede() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El usuario no tiene sede asignada.");
        }
        return usuario.getSede().getId();
    }

    private void validarRol(Usuario usuario, java.util.Set<String> roles) {
        String rol = usuario.getRol() == null ? null : usuario.getRol().getNombre();
        if (rol == null || !roles.contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tienes permisos para realizar esta accion.");
        }
    }

    private void validarMismaSede(Reporte reporte, Usuario usuario) {
        Integer sedeId = sedeDe(usuario);
        if (reporte.getEspacio() == null || reporte.getEspacio().getSede() == null
                || !sedeId.equals(reporte.getEspacio().getSede().getId())) {
            throw new RecursoNoEncontradoException("Reporte no encontrado");
        }
    }

    private void validarLectura(Reporte reporte, Usuario usuario) {
        boolean propietario = reporte.getReportadoPor() != null
                && reporte.getReportadoPor().getId().equals(usuario.getId());
        if (propietario) {
            return;
        }

        String rol = usuario.getRol() == null ? null : usuario.getRol().getNombre();
        if (rol == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tienes permisos para realizar esta accion.");
        }

        if (RolesUsuario.REPORTES_ATENCION.contains(rol)) {
            validarMismaSede(reporte, usuario);
            if (LOGISTICA.equals(rol) && COMPLETADO.equals(reporte.getEstado())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Logistica solo puede consultar reportes pendientes.");
            }
            return;
        }

        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No tienes permisos para realizar esta accion.");
    }

    private boolean puedeVerDatosPersonales(Usuario usuario) {
        String rol = usuario.getRol() == null ? null : usuario.getRol().getNombre();
        return rol != null && RolesUsuario.REPORTES_ATENCION.contains(rol);
    }

    private boolean esReporteDeAseo(Reporte reporte) {
        return reporte.getTipoAnomalia() != null
                && reporte.getTipoAnomalia().getNombre() != null
                && TIPO_ASEO.equals(reporte.getTipoAnomalia().getNombre().trim().toUpperCase(java.util.Locale.ROOT));
    }

    private String normalizarEstado(String estado) {
        if (estado == null || estado.isBlank()) {
            return null;
        }
        String normalizado = estado.trim().toUpperCase(java.util.Locale.ROOT);
        if (!PENDIENTE.equals(normalizado) && !COMPLETADO.equals(normalizado)) {
            throw new IllegalArgumentException("Estado permitido: PENDIENTE o COMPLETADO.");
        }
        return normalizado;
    }

    private String normalizarTexto(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        return valor.trim();
    }

    private String normalizarRol(String rol) {
        String normalizado = normalizarTexto(rol);
        if (normalizado == null) {
            return null;
        }
        normalizado = normalizado.toUpperCase(java.util.Locale.ROOT);
        if (!RolesUsuario.CONOCIDOS.contains(normalizado)) {
            throw new IllegalArgumentException("Rol de reportante inválido.");
        }
        return normalizado;
    }

    private ReporteResponse toResponse(Reporte reporte) {
        Espacio espacio = reporte.getEspacio();
        Bloque bloque = espacio.getPiso() == null ? null : espacio.getPiso().getBloque();
        Usuario completadoPor = reporte.getCompletadoPor();

        return ReporteResponse.builder()
                .id(reporte.getId())
                .espacioId(espacio.getId())
                .espacioNombre(espacio.getNombre())
                .espacioCodigo(espacio.getCodigo())
                .bloqueId(bloque == null ? null : bloque.getId())
                .bloqueNombre(bloque == null ? null : bloque.getNombre())
                .pisoId(espacio.getPiso() == null ? null : espacio.getPiso().getId())
                .pisoNumero(espacio.getPiso() == null ? null : espacio.getPiso().getNumero())
                .sedeNombre(espacio.getSede() == null ? null : espacio.getSede().getNombre())
                .tipoAnomaliaId(reporte.getTipoAnomalia().getId())
                .tipoAnomaliaNombre(reporte.getTipoAnomalia().getNombre())
                .elementoId(reporte.getElemento() == null ? null : reporte.getElemento().getId())
                .elementoNombre(reporte.getElementoNombre())
                .unidadId(reporte.getUnidad() == null ? null : reporte.getUnidad().getId())
                .unidadCodigo(reporte.getUnidad() == null ? null : reporte.getUnidad().getCodigo())
                .descripcion(reporte.getDescripcion())
                .estado(reporte.getEstado())
                .creadoEn(reporte.getCreadoEn())
                .reportadoPorId(reporte.getReportadoPor().getId())
                .reportadoPorNombre(reporte.getReportadoPor().getNombre())
                .reportadoPorCodigoInstitucional(reporte.getReportadoPor().getCodigoInstitucional())
                .reportadoPorRol(rolDe(reporte.getReportadoPor()))
                .completadoPorId(completadoPor == null ? null : completadoPor.getId())
                .completadoPorNombre(completadoPor == null ? null : completadoPor.getNombre())
                .completadoEn(reporte.getCompletadoEn())
                .tieneEvidencia(evidenciaRepository.existsByReporteIdAndExpiradaEnIsNull(reporte.getId()))
                .build();
    }

    private ReporteResponse toDetalleResponse(Reporte reporte, boolean incluirDatosPersonales) {
        ReporteResponse response = toResponse(reporte);
        List<EvidenciaReporte> evidencias = evidenciaRepository.findByReporteIdOrderByIdAsc(reporte.getId());
        response.setTieneEvidencia(evidencias.stream().anyMatch(this::disponible));
        response.setEvidencias(evidencias.stream()
                .map(evidencia -> new EvidenciaReporteResponse(
                        evidencia.getId(), evidencia.getTipoArchivo(), evidencia.getFormato(),
                        disponible(evidencia)))
                .toList());
        if (!incluirDatosPersonales) {
            response.setReportadoPorId(null);
            response.setReportadoPorNombre(null);
            response.setReportadoPorCodigoInstitucional(null);
            response.setReportadoPorRol(null);
            response.setCompletadoPorId(null);
            response.setCompletadoPorNombre(null);
            return response;
        }

        Usuario reportadoPor = reporte.getReportadoPor();
        response.setReportadoPorCorreo(reportadoPor.getCorreoInstitucional());
        response.setReportadoPorCodigoInstitucional(reportadoPor.getCodigoInstitucional());
        response.setReportadoPorRol(rolDe(reportadoPor));
        response.setReportadoPorPrograma(programaDe(reportadoPor));

        Usuario completadoPor = reporte.getCompletadoPor();
        if (completadoPor != null) {
            response.setCompletadoPorCorreo(completadoPor.getCorreoInstitucional());
            response.setCompletadoPorCodigoInstitucional(completadoPor.getCodigoInstitucional());
            response.setCompletadoPorRol(rolDe(completadoPor));
            response.setCompletadoPorPrograma(programaDe(completadoPor));
        }
        return response;
    }

    private String rolDe(Usuario usuario) {
        return usuario.getRol() == null ? null : usuario.getRol().getNombre();
    }

    private String programaDe(Usuario usuario) {
        return matriculaRepository.findProgramasByEstudianteId(usuario.getId())
                .stream()
                .findFirst()
                .orElse(null);
    }

}
