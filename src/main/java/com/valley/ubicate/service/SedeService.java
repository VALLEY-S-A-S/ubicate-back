package com.valley.ubicate.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.repository.SedeRepository;

@Service
public class SedeService {

    private final SedeRepository sedeRepository;
    private final String sedeDefaultNombre;

    //@esteban moreno
    //sede por defecto cuando el cliente no envia sedeId; es temporal mientras
    //existe una sola sede, al escalar a varias sedes el movil debera enviar
    //sedeId (o se derivara del usuario logueado)
    public SedeService(SedeRepository sedeRepository,
                       @Value("${ubicate.sede-default:Cali}") String sedeDefaultNombre) {
        this.sedeRepository = sedeRepository;
        this.sedeDefaultNombre = sedeDefaultNombre;
    }

    //@esteban moreno
    //resuelve la sede: si viene id lo valida, si no usa la sede por defecto
    public Integer resolverSedeId(Integer sedeId) {
        if (sedeId != null) {
            return sedeRepository.findById(sedeId)
                    .orElseThrow(() -> new RecursoNoEncontradoException("Sede no encontrada"))
                    .getId();
        }
        return sedeRepository.findByNombre(sedeDefaultNombre)
                .orElseThrow(() -> new RecursoNoEncontradoException("Sede por defecto no encontrada"))
                .getId();
    }
}
