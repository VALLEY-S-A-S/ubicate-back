package com.valley.ubicate.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.Reporte;

public interface ReporteRepository extends JpaRepository<Reporte, Integer> {

    String DETALLE = """
            SELECT r FROM Reporte r
            JOIN FETCH r.espacio e
            JOIN FETCH e.sede
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque
            JOIN FETCH r.tipoAnomalia
            LEFT JOIN FETCH r.elemento elem
            JOIN FETCH r.reportadoPor rp
            JOIN FETCH rp.rol
            LEFT JOIN FETCH r.completadoPor cp
            LEFT JOIN FETCH cp.rol
            """;

    @EntityGraph(attributePaths = {"espacio", "espacio.sede", "espacio.piso", "espacio.piso.bloque",
            "tipoAnomalia", "elemento", "reportadoPor", "completadoPor"})
    @Query(DETALLE + " WHERE r.reportadoPor.id = :usuarioId ORDER BY r.creadoEn DESC")
    List<Reporte> findMisReportes(@Param("usuarioId") Integer usuarioId);

    @EntityGraph(attributePaths = {"espacio", "espacio.sede", "espacio.piso", "espacio.piso.bloque",
            "tipoAnomalia", "elemento", "reportadoPor", "completadoPor"})
    @Query(DETALLE + """
             WHERE e.sede.id = :sedeId AND r.estado = 'PENDIENTE'
            ORDER BY r.creadoEn ASC
            """)
    List<Reporte> findPendientesPorSede(@Param("sedeId") Integer sedeId);

    @EntityGraph(attributePaths = {"espacio", "espacio.sede", "espacio.piso", "espacio.piso.bloque",
            "tipoAnomalia", "elemento", "reportadoPor", "completadoPor"})
    @Query("""
            SELECT r FROM Reporte r
            WHERE r.espacio.sede.id = :sedeId
              AND (:estado IS NULL OR r.estado = :estado)
              AND r.creadoEn >= :desde
              AND r.creadoEn <= :hasta
            ORDER BY r.creadoEn DESC
            """)
    Page<Reporte> findAdministracion(
            @Param("sedeId") Integer sedeId,
            @Param("estado") String estado,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            Pageable pageable);

    @EntityGraph(attributePaths = {"espacio", "espacio.sede", "espacio.piso", "espacio.piso.bloque",
            "tipoAnomalia", "elemento", "reportadoPor", "reportadoPor.rol", "completadoPor", "completadoPor.rol"})
    @Query(DETALLE + " WHERE r.id = :id")
    Optional<Reporte> findDetallePorId(@Param("id") Integer id);
}
