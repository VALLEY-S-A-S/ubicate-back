package com.valley.ubicate.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.EspacioResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.ReservaRepository;

@Service
public class EspacioService {

    private final EspacioRepository espacioRepository;
    private final ReservaRepository reservaRepository;
    private final AsignacionEspacioRepository asignacionEspacioRepository;
    private final SedeService sedeService;

    public EspacioService(EspacioRepository espacioRepository,
            ReservaRepository reservaRepository,
            AsignacionEspacioRepository asignacionEspacioRepository,
            SedeService sedeService) {
        this.espacioRepository = espacioRepository;
        this.reservaRepository = reservaRepository;
        this.asignacionEspacioRepository = asignacionEspacioRepository;
        this.sedeService = sedeService;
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
        Integer idSedeResuelta = sedeService.resolverSedeId(sedeId);
        if (!espacioRepository.existsBySedeId(idSedeResuelta)) {
            throw new RecursoNoEncontradoException("No hay espacios en el sistema");
        }
        Page<EspacioResponse> page = espacioRepository
                .filtrarEspacios(idSedeResuelta, tipoEspacioId, pisoId, bloqueId, q, pageable)
                .map(this::toDto);

        if (inicio != null && fin != null) {
            marcarDisponibilidad(page.getContent(), inicio, fin);
        }
        return PageResponse.of(page);
    }

    //@esteban moreno
    //calcula que espacios de la pagina estan ocupados en el rango consultado,
    //uniendo las reservas activas y el horario academico (asignaciones), y
    //marca disponible=false en los que coinciden
    private void marcarDisponibilidad(List<EspacioResponse> espacios,
            LocalDateTime inicio, LocalDateTime fin) {
        List<Integer> ids = espacios.stream().map(EspacioResponse::getId).toList();
        if (ids.isEmpty()) {
            return;
        }
        Set<Integer> ocupados = new HashSet<>();
        ocupados.addAll(reservaRepository.findEspaciosOcupadosPorReserva(ids, inicio, fin));

        LocalDate fecha = inicio.toLocalDate();
        int diaSemana = fecha.getDayOfWeek().getValue();
        ocupados.addAll(asignacionEspacioRepository.findEspaciosOcupadosPorAsignacion(
                ids, fecha, diaSemana, inicio.toLocalTime(), fin.toLocalTime()));

        espacios.forEach(e -> e.setDisponible(!ocupados.contains(e.getId())));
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
