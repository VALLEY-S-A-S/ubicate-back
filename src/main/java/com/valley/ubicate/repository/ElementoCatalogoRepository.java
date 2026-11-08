package com.valley.ubicate.repository;

import com.valley.ubicate.model.ElementoCatalogo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ElementoCatalogoRepository extends JpaRepository<ElementoCatalogo, Integer> {

    @Query("select e from ElementoCatalogo e join fetch e.categoria c order by e.nombre")
    List<ElementoCatalogo> listarTodos();

    @Query("select e from ElementoCatalogo e join fetch e.categoria c "
            + "where e.activo = true and c.activo = true order by e.nombre")
    List<ElementoCatalogo> listarActivos();

    @Query("select e from ElementoCatalogo e join fetch e.categoria c "
            + "where lower(e.nombre) like lower(concat('%', :q, '%')) order by e.nombre")
    List<ElementoCatalogo> buscarTodos(@Param("q") String q);

    @Query("select e from ElementoCatalogo e join fetch e.categoria c "
            + "where e.activo = true and c.activo = true "
            + "and lower(e.nombre) like lower(concat('%', :q, '%')) order by e.nombre")
    List<ElementoCatalogo> buscarActivos(@Param("q") String q);
}
