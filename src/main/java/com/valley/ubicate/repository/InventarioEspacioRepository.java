package com.valley.ubicate.repository;

import com.valley.ubicate.model.InventarioEspacio;
import com.valley.ubicate.model.InventarioEspacioId;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventarioEspacioRepository extends JpaRepository<InventarioEspacio, InventarioEspacioId> {

    @Query("select i from InventarioEspacio i "
            + "join fetch i.elemento e join fetch e.categoria "
            + "where i.espacio.id = :espacioId order by e.nombre")
    List<InventarioEspacio> findByEspacioId(@Param("espacioId") Integer espacioId);

    @Query("select i from InventarioEspacio i "
            + "where i.espacio.id = :espacioId and i.elemento.id = :elementoId")
    Optional<InventarioEspacio> findOne(@Param("espacioId") Integer espacioId,
            @Param("elementoId") Integer elementoId);
}
