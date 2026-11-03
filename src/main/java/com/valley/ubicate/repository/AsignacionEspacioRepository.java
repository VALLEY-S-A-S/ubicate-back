package com.valley.ubicate.repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.AsignacionEspacio;

public interface AsignacionEspacioRepository extends JpaRepository<AsignacionEspacio, Integer> {

    //@esteban moreno
    //devuelve los ids de espacios con una asignacion academica vigente en la
    //fecha consultada y cuya franja (dia de semana + hora) se solapa con el
    //rango [horaInicio, horaFin) de ese dia
    @Query("""
            SELECT DISTINCT a.espacio.id FROM AsignacionEspacio a
            JOIN a.franja f
            WHERE a.espacio.id IN :ids
              AND a.vigenteDesde <= :fecha
              AND a.vigenteHasta >= :fecha
              AND f.diaSemana = :diaSemana
              AND f.horaInicio < :horaFin
              AND f.horaFin > :horaInicio
            """)
    List<Integer> findEspaciosOcupadosPorAsignacion(
            @Param("ids") List<Integer> ids,
            @Param("fecha") LocalDate fecha,
            @Param("diaSemana") Integer diaSemana,
            @Param("horaInicio") LocalTime horaInicio,
            @Param("horaFin") LocalTime horaFin);
}
