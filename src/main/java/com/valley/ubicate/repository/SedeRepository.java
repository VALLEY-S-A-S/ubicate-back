package com.valley.ubicate.repository;

import com.valley.ubicate.model.Sede;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SedeRepository extends JpaRepository<Sede, Integer> {
    //@esteban moreno
    //busca la sede por nombre exacto, se usa para resolver la sede por defecto
    Optional<Sede> findByNombre(String nombre);
}
