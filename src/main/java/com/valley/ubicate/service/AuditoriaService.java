package com.valley.ubicate.service;

import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.AuditoriaReservaEventoResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.EventoReserva;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EventoReservaRepository;

@Service
// HU-09: consulta de auditoria/trazabilidad de reservas (solo lectura, admin).
public class AuditoriaService {

    private final EventoReservaRepository eventoReservaRepository;

    public AuditoriaService(EventoReservaRepository eventoReservaRepository) {
        this.eventoReservaRepository = eventoReservaRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditoriaReservaEventoResponse> listarReservas(
            LocalDateTime desde, LocalDateTime hasta, Integer bloqueId, Integer pisoId,
            Integer tipoEspacioId, String rol, String tipoEvento, String situacion, String q,
            int pagina, int tamano) {
        LocalDateTime ahora = LocalDateTime.now();

        Page<EventoReserva> page = eventoReservaRepository.buscarAuditoria(
                desde, hasta, bloqueId, pisoId, tipoEspacioId,
                vacioANull(rol), vacioANull(tipoEvento), vacioANull(situacion), vacioANull(q),
                ahora, PageRequest.of(pagina, tamano));

        return PageResponse.of(page.map(ev -> toDto(ev, ahora)));
    }

    private AuditoriaReservaEventoResponse toDto(EventoReserva ev, LocalDateTime ahora) {
        Reserva r = ev.getReserva();
        Usuario u = r.getSolicitante();
        Espacio e = r.getEspacio();
        Piso piso = e != null ? e.getPiso() : null;
        Bloque bloque = piso != null ? piso.getBloque() : null;

        return AuditoriaReservaEventoResponse.builder()
                .eventoId(ev.getId())
                .reservaId(r.getId())
                .tipoEvento(ev.getTipoEvento())
                .fechaEvento(ev.getFechaEvento())
                .responsableNombre(u != null ? u.getNombre() : null)
                .responsableCodigo(u != null ? codigo(u) : null)
                .rol(u != null && u.getRol() != null ? u.getRol().getNombre() : null)
                .inicio(r.getInicio())
                .fin(r.getFin())
                .torre(bloque != null ? bloque.getNombre() : null)
                .piso(piso != null ? piso.getNumero() : null)
                .aula(e != null ? e.getNombre() : null)
                .espacioCodigo(e != null ? e.getCodigo() : null)
                .tipoEspacio(e != null && e.getTipoEspacio() != null ? e.getTipoEspacio().getNombre() : null)
                .descripcion(r.getDescripcionEvento())
                .situacion(situacion(r, ahora))
                .actorNombre(ev.getActor() != null ? ev.getActor().getNombre() : null)
                .build();
    }

    private String codigo(Usuario u) {
        if (u.getCodigoInstitucional() != null && !u.getCodigoInstitucional().isBlank()) {
            return u.getCodigoInstitucional();
        }
        return u.getCedulaOCodigo();
    }

    private String situacion(Reserva r, LocalDateTime ahora) {
        String estado = r.getEstado();
        if ("CANCELADA".equalsIgnoreCase(estado)) {
            return "CANCELADA";
        }
        if ("LIBERADA".equalsIgnoreCase(estado)) {
            return "LIBERADA";
        }
        if (r.getInicio() != null && r.getInicio().isAfter(ahora)) {
            return "PROXIMA";
        }
        if (r.getFin() != null && r.getFin().isBefore(ahora)) {
            return "FINALIZADA";
        }
        return "EN_PROCESO";
    }

    private static String vacioANull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
