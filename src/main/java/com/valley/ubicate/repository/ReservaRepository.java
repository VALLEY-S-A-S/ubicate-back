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
}
