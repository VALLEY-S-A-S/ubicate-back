package com.valley.ubicate.repository;

import com.valley.ubicate.model.CategoriaElemento;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoriaElementoRepository extends JpaRepository<CategoriaElemento, Integer> {

    List<CategoriaElemento> findAllByOrderByNombre();

    List<CategoriaElemento> findByActivoTrueOrderByNombre();

    Optional<CategoriaElemento> findByNombreIgnoreCase(String nombre);
}
