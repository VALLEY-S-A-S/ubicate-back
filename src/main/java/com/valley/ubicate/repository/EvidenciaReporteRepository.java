package com.valley.ubicate.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.valley.ubicate.model.EvidenciaReporte;

public interface EvidenciaReporteRepository extends JpaRepository<EvidenciaReporte, Integer> {

    List<EvidenciaReporte> findByReporteIdOrderByIdAsc(Integer reporteId);

    Optional<EvidenciaReporte> findByIdAndReporteId(Integer id, Integer reporteId);

    boolean existsByReporteId(Integer reporteId);
}
