package com.valley.ubicate.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.EventoReserva;

public interface EventoReservaRepository extends JpaRepository<EventoReserva, Integer> {

    @EntityGraph(attributePaths = {"reserva", "reserva.solicitante", "reserva.solicitante.rol",
            "reserva.espacio", "reserva.espacio.sede", "reserva.espacio.piso",
            "reserva.espacio.piso.bloque", "reserva.espacio.tipoEspacio", "actor"})
    @Query("""
            SELECT ev FROM EventoReserva ev
            JOIN ev.reserva r
            JOIN r.solicitante u
            JOIN u.rol rol
            JOIN r.espacio e
            LEFT JOIN e.piso p
            LEFT JOIN p.bloque b
            LEFT JOIN e.tipoEspacio te
            WHERE (CAST(:desde AS timestamp) IS NULL OR r.inicio >= :desde)
              AND (CAST(:hasta AS timestamp) IS NULL OR r.inicio <= :hasta)
              AND (CAST(:bloqueId AS integer) IS NULL OR b.id = :bloqueId)
              AND (CAST(:pisoId AS integer) IS NULL OR p.id = :pisoId)
              AND (CAST(:tipoEspacioId AS integer) IS NULL OR te.id = :tipoEspacioId)
              AND (CAST(:rol AS string) IS NULL OR rol.nombre = :rol)
              AND (CAST(:tipoEvento AS string) IS NULL OR ev.tipoEvento = :tipoEvento)
              AND (CAST(:q AS string) IS NULL
                    OR LOWER(u.nombre) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                    OR LOWER(u.codigoInstitucional) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                    OR LOWER(u.cedulaOCodigo) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%')))
              AND (CAST(:situacion AS string) IS NULL
                    OR (:situacion = 'CANCELADA' AND r.estado = 'CANCELADA')
                    OR (:situacion = 'LIBERADA' AND r.estado = 'LIBERADA')
                    OR (:situacion = 'PROXIMA' AND r.estado = 'CONFIRMADA' AND r.inicio > :ahora)
                    OR (:situacion = 'EN_PROCESO' AND r.estado = 'CONFIRMADA' AND r.inicio <= :ahora AND r.fin >= :ahora)
                    OR (:situacion = 'FINALIZADA' AND r.estado = 'CONFIRMADA' AND r.fin < :ahora))
            ORDER BY ev.fechaEvento DESC
            """)
    Page<EventoReserva> buscarAuditoria(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("bloqueId") Integer bloqueId,
            @Param("pisoId") Integer pisoId,
            @Param("tipoEspacioId") Integer tipoEspacioId,
            @Param("rol") String rol,
            @Param("tipoEvento") String tipoEvento,
            @Param("situacion") String situacion,
            @Param("q") String q,
            @Param("ahora") LocalDateTime ahora,
            Pageable pageable);

    @EntityGraph(attributePaths = {"reserva", "reserva.solicitante", "reserva.solicitante.rol",
            "reserva.espacio", "reserva.espacio.sede", "reserva.espacio.piso",
            "reserva.espacio.piso.bloque", "reserva.espacio.tipoEspacio", "actor"})
    @Query("""
            SELECT ev FROM EventoReserva ev
            JOIN ev.reserva r
            JOIN r.solicitante u
            JOIN u.rol rol
            JOIN r.espacio e
            LEFT JOIN e.piso p
            LEFT JOIN p.bloque b
            LEFT JOIN e.tipoEspacio te
            WHERE (CAST(:desde AS timestamp) IS NULL OR r.inicio >= :desde)
              AND (CAST(:hasta AS timestamp) IS NULL OR r.inicio <= :hasta)
              AND (CAST(:bloqueId AS integer) IS NULL OR b.id = :bloqueId)
              AND (CAST(:pisoId AS integer) IS NULL OR p.id = :pisoId)
              AND (CAST(:tipoEspacioId AS integer) IS NULL OR te.id = :tipoEspacioId)
              AND (CAST(:rol AS string) IS NULL OR rol.nombre = :rol)
              AND (CAST(:tipoEvento AS string) IS NULL OR ev.tipoEvento = :tipoEvento)
              AND (CAST(:q AS string) IS NULL
                    OR LOWER(u.nombre) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                    OR LOWER(u.codigoInstitucional) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%'))
                    OR LOWER(u.cedulaOCodigo) LIKE LOWER(CONCAT('%', CAST(:q AS string), '%')))
              AND (CAST(:situacion AS string) IS NULL
                    OR (:situacion = 'CANCELADA' AND r.estado = 'CANCELADA')
                    OR (:situacion = 'LIBERADA' AND r.estado = 'LIBERADA')
                    OR (:situacion = 'PROXIMA' AND r.estado = 'CONFIRMADA' AND r.inicio > :ahora)
                    OR (:situacion = 'EN_PROCESO' AND r.estado = 'CONFIRMADA' AND r.inicio <= :ahora AND r.fin >= :ahora)
                    OR (:situacion = 'FINALIZADA' AND r.estado = 'CONFIRMADA' AND r.fin < :ahora))
            ORDER BY ev.fechaEvento DESC
            """)
    List<EventoReserva> buscarAuditoriaTodo(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("bloqueId") Integer bloqueId,
            @Param("pisoId") Integer pisoId,
            @Param("tipoEspacioId") Integer tipoEspacioId,
            @Param("rol") String rol,
            @Param("tipoEvento") String tipoEvento,
            @Param("situacion") String situacion,
            @Param("q") String q,
            @Param("ahora") LocalDateTime ahora);
}
