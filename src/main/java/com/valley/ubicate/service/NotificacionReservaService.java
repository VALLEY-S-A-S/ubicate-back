package com.valley.ubicate.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.NotificacionReservaResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.NotificacionReserva;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.NotificacionReservaRepository;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class NotificacionReservaService {
    private final com.valley.ubicate.push.PushQueue pushQueue;

    public static final String CREACION = "CREACION";
    public static final String CANCELACION = "CANCELACION";
    public static final String LIBERACION = "LIBERACION";
    public static final String RECORDATORIO = "RECORDATORIO";
    private static final Set<String> EVENTOS = Set.of(CREACION, CANCELACION, LIBERACION, RECORDATORIO);

    private final NotificacionReservaRepository notificacionRepository;
    private final ReservaRepository reservaRepository;
    private final UsuarioRepository usuarioRepository;

    public NotificacionReservaService(NotificacionReservaRepository notificacionRepository,
            ReservaRepository reservaRepository,
            UsuarioRepository usuarioRepository, com.valley.ubicate.push.PushQueue pushQueue) {
        this.pushQueue = pushQueue;
        this.notificacionRepository = notificacionRepository;
        this.reservaRepository = reservaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void crearParaSolicitante(Integer reservaId, String tipoEvento) {
        if (reservaId == null || !EVENTOS.contains(tipoEvento)) {
            return;
        }
        Reserva reserva = reservaRepository.findById(reservaId).orElse(null);
        if (reserva == null || reserva.getSolicitante() == null) {
            log.warn("No se pudo crear notificacion de reserva {}: reserva o solicitante ausente", reservaId);
            return;
        }
        int insertadas = notificacionRepository.insertarSiNoExiste(
                reservaId, reserva.getSolicitante().getId(), tipoEvento, LocalDateTime.now());
        if (insertadas > 0) pushQueue.reserva(reservaId, tipoEvento);
    }

    // @juan david - administracion y logistica tambien reciben los cambios de reservas de su sede.
    @Transactional(propagation = Propagation.REQUIRED)
    public void crearParaOperativos(Integer reservaId, String tipoEvento) {
        if (reservaId == null || !EVENTOS.contains(tipoEvento)) {
            return;
        }
        Reserva reserva = reservaRepository.findById(reservaId).orElse(null);
        if (reserva == null || reserva.getEspacio() == null
                || reserva.getEspacio().getSede() == null
                || reserva.getSolicitante() == null) {
            return;
        }
        Integer sedeId = reserva.getEspacio().getSede().getId();
        Integer solicitanteId = reserva.getSolicitante().getId();
        var destinatarios = usuarioRepository.findNotificables(
                sedeId, RolesUsuario.REPORTES_ATENCION, solicitanteId);
        LocalDateTime ahora = LocalDateTime.now();
        for (Usuario destinatario : destinatarios) {
            notificacionRepository.insertarSiNoExiste(
                    reservaId, destinatario.getId(), tipoEvento, ahora);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificacionReservaResponse> listar(String correoUsuario,
            LocalDateTime desde, LocalDateTime hasta, String tipoEvento, Boolean leida,
            int page, int size) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario);
        LocalDateTime desdeConsulta = desde != null ? desde : LocalDateTime.of(1970, 1, 1, 0, 0);
        LocalDateTime hastaConsulta = hasta != null ? hasta : LocalDateTime.of(9999, 12, 31, 23, 59, 59);
        Page<NotificacionReservaResponse> resultado = notificacionRepository
                .findMisNotificaciones(usuario.getId(), desdeConsulta, hastaConsulta,
                        normalizarEvento(tipoEvento), leida, PageRequest.of(page, size))
                .map(this::toResponse);
        return PageResponse.of(resultado);
    }

    @Transactional(readOnly = true)
    public long contarNoLeidas(String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario);
        return notificacionRepository.countByDestinatarioIdAndLeidaEnIsNull(usuario.getId());
    }

    @Transactional(readOnly = true)
    public NotificacionReservaResponse obtener(Integer id, String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario);
        return toResponse(notificacionRepository.findByIdAndDestinatarioId(id, usuario.getId())
            .orElseThrow(() -> new RecursoNoEncontradoException("Notificacion no encontrada")));
    }

    @Transactional
    public NotificacionReservaResponse marcarLeida(Integer id, String correoUsuario) {
        Usuario usuario = buscarUsuario(correoUsuario);
        validarRol(usuario);
        NotificacionReserva notificacion = notificacionRepository
                .findByIdAndDestinatarioId(id, usuario.getId())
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
        List<NotificacionReserva> pendientes = notificacionRepository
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
        if (rol == null || !RolesUsuario.RESERVAS.contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No tienes permisos para consultar notificaciones de reservas.");
        }
    }

    private String normalizarEvento(String tipoEvento) {
        if (tipoEvento == null || tipoEvento.isBlank()) {
            return null;
        }
        String normalizado = tipoEvento.trim().toUpperCase(Locale.ROOT);
        if (!EVENTOS.contains(normalizado)) {
            throw new IllegalArgumentException("Tipo de evento permitido: CREACION, CANCELACION, LIBERACION o RECORDATORIO.");
        }
        return normalizado;
    }

    private NotificacionReservaResponse toResponse(NotificacionReserva notificacion) {
        Reserva reserva = notificacion.getReserva();
        Espacio espacio = reserva.getEspacio();
        Bloque bloque = espacio.getPiso() == null ? null : espacio.getPiso().getBloque();
        return NotificacionReservaResponse.builder()
                .id(notificacion.getId())
                .reservaId(reserva.getId())
                .espacioId(espacio.getId())
                .espacioNombre(espacio.getNombre())
                .espacioCodigo(espacio.getCodigo())
                .tipoEspacioNombre(espacio.getTipoEspacio() == null ? null : espacio.getTipoEspacio().getNombre())
                .bloqueNombre(bloque == null ? null : bloque.getNombre())
                .pisoNumero(espacio.getPiso() == null ? null : espacio.getPiso().getNumero())
                .sedeNombre(espacio.getSede() == null ? null : espacio.getSede().getNombre())
                .fecha(reserva.getInicio().toLocalDate())
                .horaInicio(reserva.getInicio().toLocalTime())
                .horaFin(reserva.getFin().toLocalTime())
                .estadoReserva(reserva.getEstado())
                .tipoEvento(notificacion.getTipoEvento())
                .descripcionEvento(reserva.getDescripcionEvento())
                .creadaEn(notificacion.getCreadaEn())
                .leidaEn(notificacion.getLeidaEn())
                .build();
    }
}
