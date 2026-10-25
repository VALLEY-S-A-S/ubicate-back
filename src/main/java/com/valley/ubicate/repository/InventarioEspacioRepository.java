package com.valley.ubicate.repository;

import com.valley.ubicate.model.InventarioEspacio;
import com.valley.ubicate.model.InventarioEspacioId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventarioEspacioRepository extends JpaRepository<InventarioEspacio, InventarioEspacioId> {
}