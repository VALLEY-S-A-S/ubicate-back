package com.valley.ubicate.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.model.EvidenciaReporte;

public interface EvidenciaReporteRepository extends JpaRepository<EvidenciaReporte, Integer> {

    List<EvidenciaReporte> findByReporteIdOrderByIdAsc(Integer reporteId);

    Optional<EvidenciaReporte> findByIdAndReporteId(Integer id, Integer reporteId);

    boolean existsByReporteId(Integer reporteId);

    boolean existsByReporteIdAndExpiradaEnIsNull(Integer reporteId);

    // Lotes de la limpieza nocturna: solo imagenes de Cloudinary aun disponibles y
    // creadas a mas de 24 horas. El cursor por id evita saltos al marcar filas.
    List<EvidenciaReporte> findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
            LocalDateTime creadoEnMaximo, Integer idMinimo);

    // Marca la evidencia como expirada sin borrar la fila ni la del reporte.
    @Transactional
    @Modifying
    @Query("UPDATE EvidenciaReporte e SET e.expiradaEn = :cuando "
            + "WHERE e.id = :id AND e.expiradaEn IS NULL")
    int marcarExpirada(@Param("id") Integer id, @Param("cuando") LocalDateTime cuando);
}
