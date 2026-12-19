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

    // === Historial: consultas agregadas por sede para trazabilidad ===
    String HISTORIAL_WHERE = """
            where e.sede_id = :sedeId
              and r.creado_en >= :desde and r.creado_en < :hasta
              and (:espacioId is null or e.id = :espacioId)
              and (:estado is null or r.estado = :estado)
            """;

    @Query(value = """
            select count(*) as total,
                   count(*) filter (where r.estado = 'PENDIENTE') as pendientes,
                   count(*) filter (where r.estado = 'COMPLETADO') as completados
            from reporte r join espacio e on e.id = r.espacio_id
            """ + HISTORIAL_WHERE, nativeQuery = true)
    com.valley.ubicate.dto.HistorialProyecciones.ResumenReportes historialResumen(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado);

    // Elemento más dañado según el inventario del salón: primero el elemento de
    // la unidad asignada al reporte, luego el elemento del catálogo y el nombre
    // libre guardado. Los reportes sin elemento (aseo, otro) no cuentan aquí.
    // Incluye los espacios donde se reportó y el desglose por tipo de reporte.
    @Query(value = """
            select coalesce(el_unidad.nombre, el.nombre, nullif(r.elemento_nombre, '')) as etiqueta,
                   count(*) as total,
                   coalesce(string_agg(distinct e.nombre, ', ' order by e.nombre), '') as espacios,
                   coalesce(string_agg(distinct ta.nombre, ', ' order by ta.nombre), '') as tipos
            from reporte r
            join espacio e on e.id = r.espacio_id
            join tipo_anomalia ta on ta.id = r.tipo_anomalia_id
            left join unidad_elemento un on un.id = r.unidad_id
            left join elemento_catalogo el_unidad on el_unidad.id = un.elemento_id
            left join elemento_catalogo el on el.id = r.elemento_id
            """ + HISTORIAL_WHERE + """
              and coalesce(el_unidad.nombre, el.nombre, nullif(r.elemento_nombre, '')) is not null
            group by 1 order by total desc, etiqueta
            limit :limite
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.ElementoDano> historialTopElementos(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado, @Param("limite") int limite);

    // Quién completó más reportes en el rango.
    @Query(value = """
            select u.nombre as nombre, coalesce(rl.nombre, '') as rol, count(*) as total
            from reporte r
            join espacio e on e.id = r.espacio_id
            join usuario u on u.id = r.completado_por
            left join rol rl on rl.id = u.rol_id
            """ + HISTORIAL_WHERE + """
              and r.estado = 'COMPLETADO' and r.completado_por is not null
            group by u.id, u.nombre, rl.nombre
            order by total desc, u.nombre
            limit :limite
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.Completador> historialTopCompletadores(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado, @Param("limite") int limite);

    // Matriz persona × tipo de anomalía de los reportes completados.
    @Query(value = """
            select u.nombre as nombre, ta.nombre as anomalia, count(*) as total
            from reporte r
            join espacio e on e.id = r.espacio_id
            join usuario u on u.id = r.completado_por
            join tipo_anomalia ta on ta.id = r.tipo_anomalia_id
            """ + HISTORIAL_WHERE + """
              and r.estado = 'COMPLETADO' and r.completado_por is not null
            group by u.id, u.nombre, ta.nombre
            order by total desc, u.nombre, ta.nombre
            limit :limite
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.CompletadorAnomalia> historialCompletadoresPorAnomalia(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado, @Param("limite") int limite);

    @Query(value = """
            select ta.nombre as etiqueta, count(*) as total
            from reporte r
            join espacio e on e.id = r.espacio_id
            join tipo_anomalia ta on ta.id = r.tipo_anomalia_id
            """ + HISTORIAL_WHERE + """
            group by ta.nombre order by total desc
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.Conteo> historialPorTipo(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado);

    @Query(value = """
            select coalesce(r.estado, 'SIN ESTADO') as etiqueta, count(*) as total
            from reporte r join espacio e on e.id = r.espacio_id
            """ + HISTORIAL_WHERE + """
            group by r.estado order by total desc
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.Conteo> historialPorEstado(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado);

    @Query(value = """
            select e.id as "espacioId", e.nombre as nombre, coalesce(b.nombre, '') as bloque,
                   count(*) as total, 0::float8 as horas
            from reporte r
            join espacio e on e.id = r.espacio_id
            left join piso p on p.id = e.piso_id
            left join bloque b on b.id = p.bloque_id
            """ + HISTORIAL_WHERE + """
            group by e.id, e.nombre, b.nombre
            order by total desc, e.nombre
            limit :limite
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.UsoEspacio> historialTopEspacios(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado, @Param("limite") int limite);

    @Query(value = """
            select to_char(r.creado_en, 'YYYY-MM') as mes, count(*) as total
            from reporte r join espacio e on e.id = r.espacio_id
            """ + HISTORIAL_WHERE + """
            group by 1 order by 1
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.PuntoMes> historialPorMes(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado);

    @Query(value = """
            select r.id, r.creado_en, e.nombre, coalesce(b.nombre, ''),
                   coalesce(cast(p.numero as text), ''), ta.nombre,
                   coalesce(el.nombre, nullif(r.elemento_nombre, ''), ''), coalesce(r.estado, ''),
                   u.nombre, coalesce(rl.nombre, ''), coalesce(r.descripcion, ''), r.completado_en
            from reporte r
            join espacio e on e.id = r.espacio_id
            left join piso p on p.id = e.piso_id
            left join bloque b on b.id = p.bloque_id
            join tipo_anomalia ta on ta.id = r.tipo_anomalia_id
            left join elemento_catalogo el on el.id = r.elemento_id
            join usuario u on u.id = r.reportado_por
            left join rol rl on rl.id = u.rol_id
            """ + HISTORIAL_WHERE + """
            order by r.creado_en desc
            limit :limite
            """, nativeQuery = true)
    List<Object[]> historialDetalle(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado, @Param("limite") int limite);
}
