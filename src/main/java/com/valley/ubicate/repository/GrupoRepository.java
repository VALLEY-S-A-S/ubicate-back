package com.valley.ubicate.repository;

import com.valley.ubicate.model.Grupo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GrupoRepository extends JpaRepository<Grupo, Integer> {
    Optional<Grupo> findByCodigo(String codigo);

    //@esteban moreno
    //trae los grupos pedidos que existen y pertenecen al periodo indicado;
    //permite validar toda la lista de seguimiento antes de escribir nada
    @Query("""
            SELECT g FROM Grupo g
            WHERE g.periodo.id = :periodoId
              AND g.id IN :ids
            """)
    List<Grupo> buscarEnPeriodo(@Param("periodoId") Integer periodoId,
            @Param("ids") Collection<Integer> ids);
}