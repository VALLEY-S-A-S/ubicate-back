package com.valley.ubicate.service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.valley.ubicate.dto.ReservaRequest;
import com.valley.ubicate.dto.ReservaResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.ReservaConflictoException;
import com.valley.ubicate.exception.SolicitudReservaInvalidaException;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.EventoReserva;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.EventoReservaRepository;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
// @juan david - reglas de negocio para crear, consultar, cancelar y liberar reservas.
public class ReservaService {

    private final ReservaRepository reservaRepository;
    private final EspacioRepository espacioRepository;
    private final UsuarioRepository usuarioRepository;
    private final PeriodoAcademicoService periodoAcademicoService;
    private final ReservaCorreoService reservaCorreoService;
    private final AseoNotificacionService aseoNotificacionService;
    private final ReservaMailQueueService reservaMailQueueService;
    private final DisponibilidadEspacioService disponibilidad;
    private final EventoReservaRepository eventoReservaRepository;
    private final NotificacionReservaService notificacionReservaService;

    public ReservaService(ReservaRepository reservaRepository,
            EspacioRepository espacioRepository,
            UsuarioRepository usuarioRepository,
            PeriodoAcademicoService periodoAcademicoService,
            ReservaCorreoService reservaCorreoService,
            AseoNotificacionService aseoNotificacionService,
            ReservaMailQueueService reservaMailQueueService,
            DisponibilidadEspacioService disponibilidad,
            EventoReservaRepository eventoReservaRepository,
            NotificacionReservaService notificacionReservaService) {
        this.reservaRepository = reservaRepository;
        this.espacioRepository = espacioRepository;
        this.usuarioRepository = usuarioRepository;
        this.periodoAcademicoService = periodoAcademicoService;
        this.reservaCorreoService = reservaCorreoService;
        this.aseoNotificacionService = aseoNotificacionService;
        this.reservaMailQueueService = reservaMailQueueService;
        this.disponibilidad = disponibilidad;
        this.eventoReservaRepository = eventoReservaRepository;
        this.notificacionReservaService = notificacionReservaService;
    }

    @Transactional
    // @juan david - valida periodo, solicitud y registra una reserva confirmada.
    public ReservaResponse crear(ReservaRequest request, String correoUsuario) {
        HorarioReserva.validarFranja(request.getHoraInicio(), request.getHoraFin());
        HorarioReserva.validarFechaFutura(request.getFecha(), request.getHoraInicio());
        periodoAcademicoService.validarFechaEnPeriodoActual(request.getFecha());

        Usuario solicitante = usuarioRepository.findByCorreoInstitucional(correoUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));

        Espacio espacio = espacioRepository.findById(request.getEspacioId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Espacio no encontrado"));

        //@HU-25 - nunca se reserva directamente una Sala de sistemas: el
        //formulario externo solo se abre si además el horario solicitado está
        //libre, para no pedir una sala que no se puede entregar.
        boolean salaSistemas = espacio.getTipoEspacio() != null
                && CambioPuntualAulaService.TIPO_SALA_SISTEMAS
                        .equalsIgnoreCase(espacio.getTipoEspacio().getNombre());

        if (espacio.getEstado() != EstadoEspacio.DISPONIBLE) {
            throw new SolicitudReservaInvalidaException("espacioId",
                    "El espacio no se encuentra disponible para reservar");
        }

        LocalDateTime inicio = LocalDateTime.of(request.getFecha(), request.getHoraInicio());
        LocalDateTime fin = LocalDateTime.of(request.getFecha(), request.getHoraFin());

        //@HU-25 - candado pesimista del salón destino antes de validar y
        //escribir: dos solicitudes simultáneas al mismo salón se serializan y
        //la segunda ve el estado ya confirmado. La disponibilidad sale del
        //validador compartido (clases, reservas y doble bloqueo de cambios).
        espacioRepository.bloquearPorIds(List.of(espacio.getId()));

        if (!disponibilidad.ocupados(List.of(espacio.getId()), request.getFecha(),
                request.getHoraInicio(), request.getHoraFin()).isEmpty()) {
            throw new ReservaConflictoException("espacioId",
                    "El salón no está disponible en el horario seleccionado. " +
                            "Por favor selecciona otro salón u horario.");
        }

        if (salaSistemas) {
            throw new CambioPuntualAulaException(
                    CodigoErrorAula.REQUIERE_FORMULARIO_SALA_SISTEMAS);
        }

        if (reservaRepository.existeCruceSolicitante(solicitante.getId(), inicio, fin)) {
            throw new ReservaConflictoException("horaInicio",
                    "No puedes tener dos reservas que se crucen en el mismo horario.");
        }

        Reserva reserva = Reserva.builder()
                .solicitante(solicitante)
                .espacio(espacio)
                .inicio(inicio)
                .fin(fin)
                .descripcionEvento(normalizarDescripcion(request.getDescripcionEvento()))
                .estado("CONFIRMADA")
                .creadaEn(LocalDateTime.now())
                .build();

        Reserva creada = reservaRepository.saveAndFlush(reserva);
        aseoNotificacionService.registrarOcupacionReserva(creada);
        reservaCorreoService.programarConfirmacion(creada);
        registrarEvento(creada, solicitante, "CREADA", null);
        programarNotificacion(creada.getId(), NotificacionReservaService.CREACION);
        return toDto(creada);
    }

    @Transactional(readOnly = true)
    // @juan david - lista las reservas del solicitante.
    public List<ReservaResponse> listarMisReservas(String correoUsuario) {
        Usuario solicitante = usuarioRepository.findByCorreoInstitucional(correoUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));

        return reservaRepository.findMisReservas(solicitante.getId())
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    // @juan david - valida la propiedad y cancela una reserva futura.
    public ReservaResponse cancelar(Integer id, String correoUsuario) {
        Usuario solicitante = usuarioRepository.findByCorreoInstitucional(correoUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));

        Reserva reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Reserva no encontrada"));

        if (reserva.getSolicitante() == null
                || !reserva.getSolicitante().getId().equals(solicitante.getId())) {
            throw new RecursoNoEncontradoException("Reserva no encontrada");
        }

        if ("CANCELADA".equalsIgnoreCase(reserva.getEstado())) {
            throw new ReservaConflictoException("estado", "La reserva ya fue cancelada");
        }

        if ("LIBERADA".equalsIgnoreCase(reserva.getEstado())) {
            throw new ReservaConflictoException("estado", "La reserva ya fue liberada");
        }

        if (!reserva.getInicio().isAfter(LocalDateTime.now())) {
            throw new SolicitudReservaInvalidaException("id",
                    "Solo se pueden cancelar reservas futuras");
        }

        reserva.setEstado("CANCELADA");
        reserva.setCanceladaEn(LocalDateTime.now());

        Reserva cancelada = reservaRepository.saveAndFlush(reserva);
        aseoNotificacionService.cancelarOcupacionReserva(cancelada.getId());
        reservaMailQueueService.cancelarPendientesPorReserva(cancelada.getId());
        registrarEvento(cancelada, solicitante, "CANCELADA", Map.<String, Object>of("estado", "CONFIRMADA"));
        reservaCorreoService.programarCancelacion(cancelada);
        programarNotificacion(cancelada.getId(), NotificacionReservaService.CANCELACION);
        return toDto(cancelada);
    }

    // @juan david - libera una reserva en curso y deja disponible el resto del horario.
    @Transactional
    public ReservaResponse liberar(Integer id, String correoUsuario) {
        Usuario solicitante = usuarioRepository.findByCorreoInstitucional(correoUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));

        Reserva reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Reserva no encontrada"));

        if (reserva.getSolicitante() == null
                || !reserva.getSolicitante().getId().equals(solicitante.getId())) {
            throw new RecursoNoEncontradoException("Reserva no encontrada");
        }

        if ("CANCELADA".equalsIgnoreCase(reserva.getEstado())) {
            throw new ReservaConflictoException("estado", "La reserva ya fue cancelada");
        }

        if ("LIBERADA".equalsIgnoreCase(reserva.getEstado())) {
            throw new ReservaConflictoException("estado", "La reserva ya fue liberada");
        }

        LocalDateTime ahora = LocalDateTime.now();
        if (ahora.isBefore(reserva.getInicio())) {
            throw new SolicitudReservaInvalidaException("id",
                    "Solo se pueden liberar reservas en curso; para reservas futuras usa cancelar");
        }

        if (!ahora.isBefore(reserva.getFin())) {
            throw new SolicitudReservaInvalidaException("id", "La reserva ya finalizó");
        }

        reserva.setEstado("LIBERADA");
        reserva.setLiberadaEn(ahora);

        Reserva liberada = reservaRepository.saveAndFlush(reserva);
        aseoNotificacionService.notificarLiberacion(liberada);
        reservaMailQueueService.cancelarPendientesPorReserva(liberada.getId());
        registrarEvento(liberada, solicitante, "LIBERADA", Map.<String, Object>of("estado", "CONFIRMADA"));
        programarNotificacion(liberada.getId(), NotificacionReservaService.LIBERACION);
        return toDto(liberada);
    }

    private void programarNotificacion(Integer reservaId, String tipoEvento) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    ejecutarNotificacion(reservaId, tipoEvento);
                }
            });
            return;
        }
        ejecutarNotificacion(reservaId, tipoEvento);
    }

    private void ejecutarNotificacion(Integer reservaId, String tipoEvento) {
        try {
            notificacionReservaService.crearParaSolicitante(reservaId, tipoEvento);
        } catch (RuntimeException e) {
            log.warn("No se pudo crear la notificacion {} de la reserva {}: {}",
                    tipoEvento, reservaId, e.getClass().getSimpleName());
        }
        if (!NotificacionReservaService.RECORDATORIO.equals(tipoEvento)) {
            try {
                notificacionReservaService.crearParaOperativos(reservaId, tipoEvento);
            } catch (RuntimeException e) {
                log.warn("No se pudo crear la notificacion operativa {} de la reserva {}: {}",
                        tipoEvento, reservaId, e.getClass().getSimpleName());
            }
        }
    }

    private String normalizarDescripcion(String descripcion) {
        if (descripcion == null) {
            return null;
        }
        String limpia = descripcion.trim();
        return limpia.isEmpty() ? null : limpia;
    }

    private ReservaResponse toDto(Reserva reserva) {
        Espacio espacio = reserva.getEspacio();

        ReservaResponse.ReservaResponseBuilder builder = ReservaResponse.builder()
                .id(reserva.getId())
                .espacioId(espacio.getId())
                .espacioNombre(espacio.getNombre())
                .espacioCodigo(espacio.getCodigo())
                .tipoEspacioNombre(espacio.getTipoEspacio() != null
                        ? espacio.getTipoEspacio().getNombre()
                        : null)
                .sedeNombre(espacio.getSede() != null ? espacio.getSede().getNombre() : null)
                .fecha(reserva.getInicio().toLocalDate())
                .horaInicio(reserva.getInicio().toLocalTime())
                .horaFin(reserva.getFin().toLocalTime())
                .descripcionEvento(reserva.getDescripcionEvento())
                .estado(reserva.getEstado())
                .creadaEn(reserva.getCreadaEn())
                .canceladaEn(reserva.getCanceladaEn())
                .liberadaEn(reserva.getLiberadaEn());

        if (espacio.getPiso() != null) {
            builder.pisoNumero(espacio.getPiso().getNumero())
                    .bloqueNombre(espacio.getPiso().getBloque() != null
                            ? espacio.getPiso().getBloque().getNombre()
                            : null);
        }

        return builder.build();
    }

    // HU-09: registra un evento de trazabilidad de la reserva (actor = quien ejecuta la accion).
    private void registrarEvento(Reserva reserva, Usuario actor, String tipo, Map<String, Object> anteriores) {
        eventoReservaRepository.save(EventoReserva.builder()
                .reserva(reserva)
                .actor(actor)
                .tipoEvento(tipo)
                .fechaEvento(LocalDateTime.now())
                .datosAnteriores(anteriores)
                .datosNuevos(snapshot(reserva))
                .build());
    }

    private Map<String, Object> snapshot(Reserva reserva) {
        Espacio espacio = reserva.getEspacio();
        Usuario solicitante = reserva.getSolicitante();
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("reservaId", reserva.getId());
        datos.put("estado", reserva.getEstado());
        datos.put("inicio", reserva.getInicio() != null ? reserva.getInicio().toString() : null);
        datos.put("fin", reserva.getFin() != null ? reserva.getFin().toString() : null);
        datos.put("descripcion", reserva.getDescripcionEvento());
        if (solicitante != null) {
            datos.put("solicitanteNombre", solicitante.getNombre());
            datos.put("solicitanteCodigo", solicitante.getCodigoInstitucional() != null
                    ? solicitante.getCodigoInstitucional() : solicitante.getCedulaOCodigo());
        }
        if (espacio != null) {
            datos.put("espacioCodigo", espacio.getCodigo());
            datos.put("espacioNombre", espacio.getNombre());
            datos.put("tipoEspacio", espacio.getTipoEspacio() != null ? espacio.getTipoEspacio().getNombre() : null);
            if (espacio.getPiso() != null) {
                datos.put("piso", espacio.getPiso().getNumero());
                datos.put("torre", espacio.getPiso().getBloque() != null
                        ? espacio.getPiso().getBloque().getNombre() : null);
            }
        }
        return datos;
    }
}
