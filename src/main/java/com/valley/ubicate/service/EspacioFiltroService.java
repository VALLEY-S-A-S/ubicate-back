package com.valley.ubicate.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.BloqueResponse;
import com.valley.ubicate.dto.PisoResponse;
import com.valley.ubicate.dto.TipoEspacioResponse;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.repository.BloqueRepository;
import com.valley.ubicate.repository.PisoRepository;
import com.valley.ubicate.repository.TipoEspacioRepository;

@Service
public class EspacioFiltroService {

    private final TipoEspacioRepository tipoEspacioRepository;
    private final BloqueRepository bloqueRepository;
    private final PisoRepository pisoRepository;
    private final SedeService sedeService;

    public EspacioFiltroService(TipoEspacioRepository tipoEspacioRepository,
            BloqueRepository bloqueRepository, PisoRepository pisoRepository,
            SedeService sedeService) {
        this.tipoEspacioRepository = tipoEspacioRepository;
        this.bloqueRepository = bloqueRepository;
        this.pisoRepository = pisoRepository;
        this.sedeService = sedeService;
    }

    //@esteban moreno
    //tipos de espacio para el filtro, 404 si no hay datos registrados
    public List<TipoEspacioResponse> listarTiposEspacio() {
        List<TipoEspacioResponse> r = tipoEspacioRepository.findAll().stream()
                .map(t -> new TipoEspacioResponse(t.getId(), t.getNombre()))
                .toList();
        if (r.isEmpty()) {
            throw new RecursoNoEncontradoException("No hay tipos de espacio registrados");
        }
        return r;
    }

    //@esteban moreno
    //bloques de la sede (default si no viene sedeId), 404 si no hay
    public List<BloqueResponse> listarBloques(Integer sedeId) {
        Integer idSede = sedeService.resolverSedeId(sedeId);
        List<BloqueResponse> r = bloqueRepository.findBySedeId(idSede).stream()
                .map(b -> new BloqueResponse(b.getId(), b.getNombre(), idSede))
                .toList();
        if (r.isEmpty()) {
            throw new RecursoNoEncontradoException("No hay bloques registrados para esta sede");
        }
        return r;
    }

    //@esteban moreno
    //pisos, opcionalmente filtrados por bloque; 404 si el bloque no existe
    //o si no hay pisos
    //@esteban moreno
    //@Transactional abre la sesion durante el mapeo para evitar
    //LazyInitializationException; luego se cambiara por @EntityGraph en el repo
    @Transactional(readOnly = true)
    public List<PisoResponse> listarPisos(Integer bloqueId, Integer sedeId) {
        List<Piso> pisos;
        if (bloqueId != null) {
            Bloque bloque = bloqueRepository.findById(bloqueId)
                    .orElseThrow(() -> new RecursoNoEncontradoException("Bloque no encontrado"));
            if (sedeId != null && (bloque.getSede() == null || !sedeId.equals(bloque.getSede().getId()))) {
                throw new RecursoNoEncontradoException("Bloque no encontrado");
            }
            pisos = pisoRepository.findByBloqueId(bloqueId);
        } else if (sedeId != null) {
            pisos = pisoRepository.findByBloqueSedeId(sedeId);
        } else {
            pisos = pisoRepository.findAll();
        }
        if (pisos.isEmpty()) {
            throw new RecursoNoEncontradoException("No hay pisos registrados");
        }
        return pisos.stream()
                .map(p -> new PisoResponse(p.getId(), p.getNumero(),
                        p.getBloque().getId(), p.getBloque().getNombre()))
                .toList();
    }
}
