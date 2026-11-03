package com.valley.ubicate.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.Reserva;

public interface ReservaRepository extends JpaRepository<Reserva, Integer> {

    //@esteban moreno
    //devuelve los ids de espacios con una reserva activa que se solapa con el
    //rango [inicio, fin); se descartan reservas canceladas
    @Query("""
            SELECT DISTINCT r.espacio.id FROM Reserva r
            WHERE r.espacio.id IN :ids
              AND r.estado <> 'cancelada'
              AND r.canceladaEn IS NULL
              AND r.inicio < :fin
              AND r.fin > :inicio
            """)
    List<Integer> findEspaciosOcupadosPorReserva(
            @Param("ids") List<Integer> ids,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin);
}
