package com.valley.ubicate.repository;

import com.valley.ubicate.model.Grupo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GrupoRepository extends JpaRepository<Grupo, Integer> {
    Optional<Grupo> findByCodigo(String codigo);
}