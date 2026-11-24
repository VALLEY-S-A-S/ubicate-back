package com.valley.ubicate.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.valley.ubicate.model.EvidenciaReporte;

public interface EvidenciaReporteRepository extends JpaRepository<EvidenciaReporte, Integer> {

    Optional<EvidenciaReporte> findByReporteId(Integer reporteId);

    boolean existsByReporteId(Integer reporteId);
}
