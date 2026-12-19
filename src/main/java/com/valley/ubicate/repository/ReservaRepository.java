package com.valley.ubicate.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.Reserva;

// @juan david - consultas de disponibilidad y reservas del usuario.
public interface ReservaRepository extends JpaRepository<Reserva, Integer> {

    //@esteban moreno
    //devuelve los ids de espacios con una reserva activa que se solapa con el
    //rango [inicio, fin); se descartan reservas canceladas
    @Query("""
            SELECT DISTINCT r.espacio.id FROM Reserva r
            WHERE r.espacio.id IN :ids
              AND r.canceladaEn IS NULL
              AND r.inicio < :fin
              AND COALESCE(r.liberadaEn, r.fin) > :inicio
            """)
    List<Integer> findEspaciosOcupadosPorReserva(
            @Param("ids") List<Integer> ids,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin);

    @Query("""
            SELECT COUNT(r) > 0 FROM Reserva r
            WHERE r.espacio.id = :espacioId
              AND r.canceladaEn IS NULL
              AND r.inicio < :fin
              AND COALESCE(r.liberadaEn, r.fin) > :inicio
            """)
    boolean existeCruceEspacio(
            @Param("espacioId") Integer espacioId,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin);

    @Query("""
            SELECT COUNT(r) > 0 FROM Reserva r
            WHERE r.solicitante.id = :solicitanteId
              AND r.canceladaEn IS NULL
              AND r.inicio < :fin
              AND COALESCE(r.liberadaEn, r.fin) > :inicio
            """)
    boolean existeCruceSolicitante(
            @Param("solicitanteId") Integer solicitanteId,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin);

    @Query("""
            SELECT r FROM Reserva r
            JOIN FETCH r.espacio e
            LEFT JOIN FETCH e.sede
            LEFT JOIN FETCH e.tipoEspacio
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque
            WHERE r.solicitante.id = :solicitanteId
            ORDER BY r.inicio DESC
            """)
    List<Reserva> findMisReservas(@Param("solicitanteId") Integer solicitanteId);

    @Query("""
            SELECT r FROM Reserva r
            JOIN FETCH r.solicitante s
            JOIN FETCH r.espacio e
            LEFT JOIN FETCH e.sede
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque
            WHERE r.estado = 'CONFIRMADA'
              AND r.canceladaEn IS NULL
              AND r.liberadaEn IS NULL
              AND r.recordatorioEnviadoEn IS NULL
              AND r.inicio > :ahora
              AND r.inicio <= :limite
            ORDER BY r.inicio ASC
            """)
    List<Reserva> findRecordatoriosPendientes(
            @Param("ahora") LocalDateTime ahora,
            @Param("limite") LocalDateTime limite);

    // === Historial: consultas agregadas por sede para trazabilidad ===
    String HISTORIAL_WHERE = """
            where e.sede_id = :sedeId
              and r.inicio >= :desde and r.inicio < :hasta
              and (:espacioId is null or e.id = :espacioId)
              and (:estado is null or r.estado = :estado)
            """;

    @Query(value = """
            select count(*) as total,
                   count(*) filter (where r.cancelada_en is not null) as canceladas,
                   count(*) filter (where r.liberada_en is not null) as liberadas,
                   coalesce(sum(case when r.cancelada_en is null
                       then extract(epoch from (coalesce(r.liberada_en, r.fin) - r.inicio)) else 0 end) / 3600.0, 0)::float8 as horas
            from reserva r join espacio e on e.id = r.espacio_id
            """ + HISTORIAL_WHERE, nativeQuery = true)
    com.valley.ubicate.dto.HistorialProyecciones.ResumenReservas historialResumen(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado);

    // Uso del espacio = reservas de usuarios (no canceladas) + clases asignadas
    // vigentes en el rango. Las clases no tienen estado, por eso se excluyen
    // cuando se filtra por estado de reserva.
    @Query(value = """
            select uso."espacioId" as "espacioId", uso.nombre as nombre, uso.bloque as bloque,
                   sum(uso.total)::bigint as total, sum(uso.horas)::float8 as horas
            from (
                select e.id as "espacioId", e.nombre as nombre, coalesce(b.nombre, '') as bloque,
                       count(*) as total,
                       coalesce(sum(case when r.cancelada_en is null
                           then extract(epoch from (coalesce(r.liberada_en, r.fin) - r.inicio)) else 0 end) / 3600.0, 0) as horas
                from reserva r
                join espacio e on e.id = r.espacio_id
                left join piso p on p.id = e.piso_id
                left join bloque b on b.id = p.bloque_id
                """ + HISTORIAL_WHERE + """
                group by e.id, e.nombre, b.nombre
                union all
                select e.id, e.nombre, coalesce(b.nombre, ''), count(*),
                       coalesce(sum(extract(epoch from (f.hora_fin - f.hora_inicio))) / 3600.0, 0)
                from asignacion_espacio a
                join espacio e on e.id = a.espacio_id
                join franja_academica f on f.id = a.franja_id
                left join piso p on p.id = e.piso_id
                left join bloque b on b.id = p.bloque_id
                where e.sede_id = :sedeId
                  and a.vigente_desde <= cast(:hasta as date) and a.vigente_hasta >= cast(:desde as date)
                  and (:espacioId is null or e.id = :espacioId)
                  and cast(:estado as text) is null
                group by e.id, e.nombre, b.nombre
            ) uso
            group by uso."espacioId", uso.nombre, uso.bloque
            order by total desc, nombre
            limit :limite
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.UsoEspacio> historialTopEspacios(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado, @Param("limite") int limite);

    // Quién hizo más reservas libres, con su rol y horas.
    @Query(value = """
            select u.nombre as nombre, rl.nombre as rol, count(*) as total,
                   coalesce(sum(case when r.cancelada_en is null
                       then extract(epoch from (coalesce(r.liberada_en, r.fin) - r.inicio)) else 0 end) / 3600.0, 0)::float8 as horas
            from reserva r
            join espacio e on e.id = r.espacio_id
            join usuario u on u.id = r.solicitante_id
            join rol rl on rl.id = u.rol_id
            """ + HISTORIAL_WHERE + """
            group by u.id, u.nombre, rl.nombre
            order by total desc, u.nombre
            limit :limite
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.Reservante> historialTopSolicitantes(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado, @Param("limite") int limite);

    // Quién asignó más clases a espacios en el rango.
    @Query(value = """
            select u.nombre as nombre, coalesce(rl.nombre, '') as rol, count(*) as total,
                   coalesce(sum(extract(epoch from (f.hora_fin - f.hora_inicio))) / 3600.0, 0)::float8 as horas
            from asignacion_espacio a
            join espacio e on e.id = a.espacio_id
            join franja_academica f on f.id = a.franja_id
            join usuario u on u.id = a.asignado_por
            left join rol rl on rl.id = u.rol_id
            where e.sede_id = :sedeId
              and a.vigente_desde <= cast(:hasta as date) and a.vigente_hasta >= cast(:desde as date)
              and (:espacioId is null or e.id = :espacioId)
              and cast(:estado as text) is null
            group by u.id, u.nombre, rl.nombre
            order by total desc, u.nombre
            limit :limite
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.Reservante> historialTopAsignadores(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado, @Param("limite") int limite);

    @Query(value = """
            select coalesce(r.estado, 'SIN ESTADO') as etiqueta, count(*) as total
            from reserva r join espacio e on e.id = r.espacio_id
            """ + HISTORIAL_WHERE + """
            group by r.estado order by total desc
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.Conteo> historialPorEstado(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado);

    @Query(value = """
            select rl.nombre as etiqueta, count(*) as total
            from reserva r
            join espacio e on e.id = r.espacio_id
            join usuario u on u.id = r.solicitante_id
            join rol rl on rl.id = u.rol_id
            """ + HISTORIAL_WHERE + """
            group by rl.nombre order by total desc
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.Conteo> historialPorRol(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado);

    @Query(value = """
            select to_char(r.inicio, 'HH24') || ':00' as etiqueta, count(*) as total
            from reserva r join espacio e on e.id = r.espacio_id
            """ + HISTORIAL_WHERE + """
            group by 1 order by 1
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.Conteo> historialPorHora(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado);

    @Query(value = """
            select to_char(r.inicio, 'YYYY-MM') as mes, count(*) as total
            from reserva r join espacio e on e.id = r.espacio_id
            """ + HISTORIAL_WHERE + """
            group by 1 order by 1
            """, nativeQuery = true)
    List<com.valley.ubicate.dto.HistorialProyecciones.PuntoMes> historialPorMes(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado);

    // Filas para la exportación detallada (mismo filtro que las gráficas).
    @Query(value = """
            select r.id, r.inicio, r.fin, e.nombre, coalesce(b.nombre, ''),
                   coalesce(cast(p.numero as text), ''), u.nombre, rl.nombre,
                   coalesce(r.estado, ''), coalesce(r.descripcion_evento, ''),
                   r.creada_en, r.cancelada_en, r.liberada_en
            from reserva r
            join espacio e on e.id = r.espacio_id
            left join piso p on p.id = e.piso_id
            left join bloque b on b.id = p.bloque_id
            join usuario u on u.id = r.solicitante_id
            join rol rl on rl.id = u.rol_id
            """ + HISTORIAL_WHERE + """
            order by r.inicio desc
            limit :limite
            """, nativeQuery = true)
    List<Object[]> historialDetalle(
            @Param("sedeId") Integer sedeId, @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta, @Param("espacioId") Integer espacioId,
            @Param("estado") String estado, @Param("limite") int limite);
}
