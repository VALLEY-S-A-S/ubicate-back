package com.valley.ubicate.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.OcupacionEspacio;

public interface OcupacionEspacioRepository extends JpaRepository<OcupacionEspacio, Integer> {

    Optional<OcupacionEspacio> findByReservaId(Integer reservaId);

    boolean existsByFranjaIdAndInicio(Integer franjaId, LocalDateTime inicio);

    @Query("""
            SELECT o FROM OcupacionEspacio o
            JOIN FETCH o.espacio e
            LEFT JOIN FETCH e.sede
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque
            LEFT JOIN FETCH o.reserva
            WHERE o.finalizadaEn IS NULL
              AND o.fin <= :ahora
              AND o.fin >= :desde
            ORDER BY o.fin ASC
            """)
    List<OcupacionEspacio> findFinalizables(
            @Param("desde") LocalDateTime desde,
            @Param("ahora") LocalDateTime ahora);
}
