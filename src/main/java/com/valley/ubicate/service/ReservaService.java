package com.valley.ubicate.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.ReservaRequest;
import com.valley.ubicate.dto.ReservaResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.ReservaConflictoException;
import com.valley.ubicate.exception.SolicitudReservaInvalidaException;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@Service
// @juan david - reglas de negocio para crear, consultar y cancelar reservas.
public class ReservaService {

    private final ReservaRepository reservaRepository;
    private final EspacioRepository espacioRepository;
    private final UsuarioRepository usuarioRepository;

    public ReservaService(ReservaRepository reservaRepository,
            EspacioRepository espacioRepository,
            UsuarioRepository usuarioRepository) {
        this.reservaRepository = reservaRepository;
        this.espacioRepository = espacioRepository;
        this.usuarioRepository = usuarioRepository;
    }

    @Transactional
    // @juan david - valida la solicitud y registra una reserva confirmada.
    public ReservaResponse crear(ReservaRequest request, String correoUsuario) {
        HorarioReserva.validarFranja(request.getHoraInicio(), request.getHoraFin());
        HorarioReserva.validarFechaFutura(request.getFecha(), request.getHoraInicio());

        Usuario solicitante = usuarioRepository.findByCorreoInstitucional(correoUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));

        Espacio espacio = espacioRepository.findById(request.getEspacioId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Espacio no encontrado"));

        // @juan david - un usuario solo puede reservar espacios de su propia sede
        if (espacio.getSede() == null
                || solicitante.getSede() == null
                || !espacio.getSede().getId().equals(solicitante.getSede().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No puedes reservar espacios de otra sede");
        }

        if (!"DISPONIBLE".equalsIgnoreCase(espacio.getEstado())) {
            throw new SolicitudReservaInvalidaException("espacioId",
                    "El espacio no se encuentra disponible para reservar");
        }

        LocalDateTime inicio = LocalDateTime.of(request.getFecha(), request.getHoraInicio());
        LocalDateTime fin = LocalDateTime.of(request.getFecha(), request.getHoraFin());

        if (reservaRepository.existeCruceEspacio(espacio.getId(), inicio, fin)) {
            throw new ReservaConflictoException("espacioId",
                    "El salón no está disponible en el horario seleccionado. " +
                            "Por favor selecciona otro salón u horario.");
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

        return toDto(reservaRepository.saveAndFlush(reserva));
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

        if (!reserva.getInicio().isAfter(LocalDateTime.now())) {
            throw new SolicitudReservaInvalidaException("id",
                    "Solo se pueden cancelar reservas futuras");
        }

        reserva.setEstado("CANCELADA");
        reserva.setCanceladaEn(LocalDateTime.now());

        return toDto(reservaRepository.saveAndFlush(reserva));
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
                .sedeNombre(espacio.getSede() != null ? espacio.getSede().getNombre() : null)
                .fecha(reserva.getInicio().toLocalDate())
                .horaInicio(reserva.getInicio().toLocalTime())
                .horaFin(reserva.getFin().toLocalTime())
                .descripcionEvento(reserva.getDescripcionEvento())
                .estado(reserva.getEstado())
                .creadaEn(reserva.getCreadaEn())
                .canceladaEn(reserva.getCanceladaEn());

        if (espacio.getPiso() != null) {
            builder.pisoNumero(espacio.getPiso().getNumero())
                    .bloqueNombre(espacio.getPiso().getBloque() != null
                            ? espacio.getPiso().getBloque().getNombre()
                            : null);
        }

        return builder.build();
    }
}
