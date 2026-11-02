package com.valley.ubicate.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.EspacioResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.repository.EspacioRepository;

@Service
public class EspacioService {

    private final EspacioRepository espacioRepository;
    private final SedeService sedeService;

    public EspacioService(EspacioRepository espacioRepository, SedeService sedeService) {
        this.espacioRepository = espacioRepository;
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
