package com.valley.ubicate.repository;

import com.valley.ubicate.model.Programa;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProgramaRepository extends JpaRepository<Programa, Integer> {
    Optional<Programa> findByCodigo(String codigo);
}