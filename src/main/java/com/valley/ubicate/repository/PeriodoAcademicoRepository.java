package com.valley.ubicate.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.PeriodoAcademico;

public interface PeriodoAcademicoRepository extends JpaRepository<PeriodoAcademico, Integer> {

    // @juan david - devuelve los periodos academicos vigentes para una fecha.
    @Query("""
            SELECT p FROM PeriodoAcademico p
            WHERE p.fechaInicio <= :fecha
              AND p.fechaFin >= :fecha
            ORDER BY p.fechaInicio DESC
            """)
    List<PeriodoAcademico> findVigentes(@Param("fecha") LocalDate fecha);

    java.util.Optional<PeriodoAcademico> findFirstByActivoTrue();

    List<PeriodoAcademico> findAllByOrderByFechaInicioDesc();

    java.util.Optional<PeriodoAcademico> findByNombreIgnoreCase(String nombre);

    @Query("""
            SELECT p FROM PeriodoAcademico p
            WHERE p.id <> :id
              AND p.fechaInicio <= :fechaFin
              AND p.fechaFin >= :fechaInicio
            """)
    List<PeriodoAcademico> findSolapados(
            @Param("id") Integer id,
            @Param("fechaInicio") LocalDate fechaInicio,
            @Param("fechaFin") LocalDate fechaFin);
}
