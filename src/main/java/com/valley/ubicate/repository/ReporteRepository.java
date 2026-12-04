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
            "tipoAnomalia", "elemento", "unidad", "reportadoPor", "completadoPor"})
    @Query(DETALLE + " WHERE r.reportadoPor.id = :usuarioId ORDER BY r.creadoEn DESC")
    List<Reporte> findMisReportes(@Param("usuarioId") Integer usuarioId);

    @EntityGraph(attributePaths = {"espacio", "espacio.sede", "espacio.piso", "espacio.piso.bloque",
            "tipoAnomalia", "elemento", "unidad", "reportadoPor", "completadoPor"})
    @Query(DETALLE + """
             WHERE e.sede.id = :sedeId AND r.estado = 'PENDIENTE'
            ORDER BY r.creadoEn ASC
            """)
    List<Reporte> findPendientesPorSede(@Param("sedeId") Integer sedeId);

    @EntityGraph(attributePaths = {"espacio", "espacio.sede", "espacio.piso", "espacio.piso.bloque",
            "tipoAnomalia", "elemento", "unidad", "reportadoPor", "reportadoPor.rol", "completadoPor"})
    @Query("""
            SELECT r FROM Reporte r
            JOIN r.espacio e
            LEFT JOIN e.piso p
            LEFT JOIN p.bloque b
            JOIN r.tipoAnomalia t
            JOIN r.reportadoPor rp
            JOIN rp.rol rol
            WHERE e.sede.id = :sedeId
              AND (:estado IS NULL OR r.estado = :estado)
              AND r.creadoEn >= :desde
              AND r.creadoEn <= :hasta
              AND (:q IS NULL
                    OR LOWER(e.nombre) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                    OR LOWER(e.codigo) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                    OR LOWER(b.nombre) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                    OR CAST(p.numero AS string) LIKE CONCAT('%', CAST(:q AS string), '%'))
              AND (:tipoAnomaliaId IS NULL OR t.id = :tipoAnomaliaId)
              AND (:rolReportante IS NULL OR rol.nombre = :rolReportante)
              AND (:responsable IS NULL
                    OR LOWER(rp.nombre) LIKE LOWER(CONCAT('%', CAST(:responsable AS string), '%'))
                    OR LOWER(rp.codigoInstitucional) LIKE LOWER(CONCAT('%', CAST(:responsable AS string), '%'))
                    OR LOWER(rp.cedulaOCodigo) LIKE LOWER(CONCAT('%', CAST(:responsable AS string), '%')))
              AND (:espacioId IS NULL OR e.id = :espacioId)
              AND (:bloqueId IS NULL OR b.id = :bloqueId)
              AND (:pisoId IS NULL OR p.id = :pisoId)
            ORDER BY r.creadoEn DESC
            """)
    Page<Reporte> findAdministracion(
            @Param("sedeId") Integer sedeId,
            @Param("estado") String estado,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("q") String q,
            @Param("tipoAnomaliaId") Integer tipoAnomaliaId,
            @Param("rolReportante") String rolReportante,
            @Param("responsable") String responsable,
            @Param("espacioId") Integer espacioId,
            @Param("bloqueId") Integer bloqueId,
            @Param("pisoId") Integer pisoId,
            Pageable pageable);

    @EntityGraph(attributePaths = {"espacio", "espacio.sede", "espacio.piso", "espacio.piso.bloque",
            "tipoAnomalia", "elemento", "unidad", "reportadoPor", "reportadoPor.rol", "completadoPor", "completadoPor.rol"})
    @Query(DETALLE + " WHERE r.id = :id")
    Optional<Reporte> findDetallePorId(@Param("id") Integer id);
}
