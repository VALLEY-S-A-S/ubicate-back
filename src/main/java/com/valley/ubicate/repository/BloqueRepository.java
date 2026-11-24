package com.valley.ubicate.repository;

import com.valley.ubicate.model.Bloque;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BloqueRepository extends JpaRepository<Bloque, Integer> {
    List<Bloque> findBySedeId(Integer sedeId);

    List<Bloque> findBySedeIdOrderByNombreAsc(Integer sedeId);

    boolean existsBySedeIdAndNombreNormalizado(Integer sedeId, String nombreNormalizado);

    boolean existsBySedeIdAndNombreNormalizadoAndIdNot(Integer sedeId, String nombreNormalizado, Integer id);
}