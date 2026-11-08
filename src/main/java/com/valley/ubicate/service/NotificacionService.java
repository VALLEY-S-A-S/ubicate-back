package com.valley.ubicate.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.NotificacionReporteResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.NotificacionReporte;
import com.valley.ubicate.model.Reporte;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EvidenciaReporteRepository;
import com.valley.ubicate.repository.NotificacionReporteRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

@Service
public class NotificacionService {

    private static final String PENDIENTE = "PENDIENTE";
    private static final String COMPLETADO = "COMPLETADO";

    private final NotificacionReporteRepository notificacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final EvidenciaReporteRepository evidenciaRepository;

    public NotificacionService(NotificacionReporteRepository notificacionRepository,
            UsuarioRepository usuarioRepository,
            EvidenciaReporteRepository evidenciaRepository) {
        this.notificacionRepository = notificacionRepository;
        this.usuarioRepository = usuarioRepository;
        this.evidenciaRepository = evidenciaRepository;
    }

    @Transactional
    public void crearParaReporte(Reporte reporte) {
        if (reporte.getEspacio() == null || reporte.getEspacio().getSede() == null
                || reporte.getReportadoPor() == null) {
            return;
        }
        Integer sedeId = reporte.getEspacio().getSede().getId();
        List<Usuario> destinatarios = usuarioRepository.findNotificables(
                sedeId, RolesUsuario.REPORTES_ATENCION, reporte.getReportadoPor().getId());
        LocalDateTime ahora = LocalDateTime.now();
        List<NotificacionReporte> notificaciones = destinatarios.stream()
                .map(destinatario -> NotificacionReporte.builder()
                        .reporte(reporte)
                        .destinatario(destinatario)
                        .creadaEn(ahora)
                        .build())
                .toList();
        if (!notificaciones.isEmpty()) {
            notificacionRepository.saveAll(notificaciones);
        }
    }

    @Transactional
    public void marcarLeidasPorReporte(Integer reporteId) {
        List<NotificacionReporte> notificaciones = notificacionRepository.findByReporteId(reporteId);
        LocalDateTime ahora = LocalDateTime.now();
        notificaciones.stream()
                .filter(notificacion -> notificacion.getLeidaEn() == null)
                .forEach(notificacion -> notificacion.setLeidaEn(ahora));
        if (!notificaciones.isEmpty()) {
            notificacionRepository.saveAll(notificaciones);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificacionReporteResponse> listar(String correoUsuario,
            LocalDateTime desde, LocalDateTime hasta, String estado, Boolean leida, int page, int size) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario);
        LocalDateTime desdeConsulta = desde != null ? desde : LocalDateTime.of(1970, 1, 1, 0, 0);
        LocalDateTime hastaConsulta = hasta != null ? hasta : LocalDateTime.of(9999, 12, 31, 23, 59, 59);
        Page<NotificacionReporteResponse> resultado = notificacionRepository
                .findMisNotificaciones(usuario.getId(), desdeConsulta, hastaConsulta,
                        normalizarEstado(estado), leida, PageRequest.of(page, size))
                .map(this::toResponse);
        return PageResponse.of(resultado);
    }

    @Transactional(readOnly = true)
    public long contarNoLeidas(String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario);
        return notificacionRepository.countByDestinatarioIdAndLeidaEnIsNull(usuario.getId());
    }

    @Transactional
    public NotificacionReporteResponse marcarLeida(Integer id, String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario);
        NotificacionReporte notificacion = notificacionRepository.findByIdAndDestinatarioId(id, usuario.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Notificacion no encontrada"));
        if (notificacion.getLeidaEn() == null) {
            notificacion.setLeidaEn(LocalDateTime.now());
            notificacion = notificacionRepository.saveAndFlush(notificacion);
        }
        return toResponse(notificacion);
    }

    @Transactional
    public void marcarTodasLeidas(String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario);
        List<NotificacionReporte> pendientes = notificacionRepository
                .findByDestinatarioIdAndLeidaEnIsNull(usuario.getId());
        LocalDateTime ahora = LocalDateTime.now();
        pendientes.forEach(notificacion -> notificacion.setLeidaEn(ahora));
        if (!pendientes.isEmpty()) {
            notificacionRepository.saveAll(pendientes);
        }
    }

    private Usuario buscarUsuario(String correoUsuario) {
        return usuarioRepository.findByCorreoInstitucional(correoUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
    }

    private void validarRol(Usuario usuario) {
        String rol = usuario.getRol() == null ? null : usuario.getRol().getNombre();
        if (rol == null || !RolesUsuario.REPORTES_ATENCION.contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No tienes permisos para consultar notificaciones.");
        }
    }

    private String normalizarEstado(String estado) {
        if (estado == null || estado.isBlank()) {
            return null;
        }
        String normalizado = estado.trim().toUpperCase(Locale.ROOT);
        if (!PENDIENTE.equals(normalizado) && !COMPLETADO.equals(normalizado)) {
            throw new IllegalArgumentException("Estado permitido: PENDIENTE o COMPLETADO.");
        }
        return normalizado;
    }

    private NotificacionReporteResponse toResponse(NotificacionReporte notificacion) {
        Reporte reporte = notificacion.getReporte();
        Espacio espacio = reporte.getEspacio();
        Bloque bloque = espacio.getPiso() == null ? null : espacio.getPiso().getBloque();
        Usuario completadoPor = reporte.getCompletadoPor();
        return NotificacionReporteResponse.builder()
                .id(notificacion.getId())
                .reporteId(reporte.getId())
                .espacioNombre(espacio.getNombre())
                .espacioCodigo(espacio.getCodigo())
                .bloqueNombre(bloque == null ? null : bloque.getNombre())
                .pisoNumero(espacio.getPiso() == null ? null : espacio.getPiso().getNumero())
                .sedeNombre(espacio.getSede() == null ? null : espacio.getSede().getNombre())
                .tipoAnomaliaId(reporte.getTipoAnomalia().getId())
                .tipoAnomaliaNombre(reporte.getTipoAnomalia().getNombre())
                .elementoNombre(reporte.getElementoNombre())
                .descripcion(reporte.getDescripcion())
                .estado(reporte.getEstado())
                .reportadoPorNombre(reporte.getReportadoPor() == null ? null : reporte.getReportadoPor().getNombre())
                .reporteCreadoEn(reporte.getCreadoEn())
                .creadaEn(notificacion.getCreadaEn())
                .leidaEn(notificacion.getLeidaEn())
                .completadoPorNombre(completadoPor == null ? null : completadoPor.getNombre())
                .completadoEn(reporte.getCompletadoEn())
                .tieneEvidencia(evidenciaRepository.existsByReporteId(reporte.getId()))
                .build();
    }
}
