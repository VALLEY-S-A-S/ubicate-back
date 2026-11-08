package com.valley.ubicate.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.NotificacionReporte;

public interface NotificacionReporteRepository extends JpaRepository<NotificacionReporte, Integer> {

    @Query("""
            SELECT n FROM NotificacionReporte n
            JOIN FETCH n.reporte r
            JOIN FETCH r.espacio e
            LEFT JOIN FETCH e.sede
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque
            JOIN FETCH r.tipoAnomalia t
            LEFT JOIN FETCH r.completadoPor cp
            WHERE n.destinatario.id = :destinatarioId
              AND n.creadaEn >= :desde
              AND n.creadaEn <= :hasta
              AND (:estado IS NULL OR r.estado = :estado)
              AND (:leida IS NULL
                   OR (:leida = true AND n.leidaEn IS NOT NULL)
                   OR (:leida = false AND n.leidaEn IS NULL))
            ORDER BY n.creadaEn DESC
            """)
    Page<NotificacionReporte> findMisNotificaciones(
            @Param("destinatarioId") Integer destinatarioId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("estado") String estado,
            @Param("leida") Boolean leida,
            Pageable pageable);

    long countByDestinatarioIdAndLeidaEnIsNull(Integer destinatarioId);

    List<NotificacionReporte> findByReporteId(Integer reporteId);

    List<NotificacionReporte> findByDestinatarioIdAndLeidaEnIsNull(Integer destinatarioId);

    Optional<NotificacionReporte> findByIdAndDestinatarioId(Integer id, Integer destinatarioId);
}
