package com.valley.ubicate.repository;

import com.valley.ubicate.model.TipoEspacio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TipoEspacioRepository extends JpaRepository<TipoEspacio, Integer> {
    Optional<TipoEspacio> findByNombre(String nombre);
}