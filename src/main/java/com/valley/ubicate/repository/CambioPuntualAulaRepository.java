package com.valley.ubicate.repository;

import com.valley.ubicate.enums.TipoEventoCambioAula;
import com.valley.ubicate.model.CambioPuntualAula;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CambioPuntualAulaRepository extends JpaRepository<CambioPuntualAula, Integer> {

    // Último evento de una ocurrencia: manda el mayor id, no el timestamp.
    Optional<CambioPuntualAula> findTopByFranjaIdAndFechaClaseOrderByIdDesc(
            Integer franjaId, LocalDate fechaClase);

    // Historial completo de una ocurrencia en orden de aplicación.
    List<CambioPuntualAula> findByFranjaIdAndFechaClaseOrderByIdAsc(
            Integer franjaId, LocalDate fechaClase);

    // Eventos de una franja desde una fecha en adelante, ordenados para poder
    // reconstruir en memoria cuál es el último por fecha_clase.
    List<CambioPuntualAula> findByFranjaIdAndFechaClaseGreaterThanEqualOrderByFechaClaseAscIdAsc(
            Integer franjaId, LocalDate desde);

    //@HU-25 - doble bloqueo: para una fecha concreta devuelve solo el último
    //evento de cada franja (mayor id) cuando es un CAMBIO, es decir cuando la
    //clase ocupa a la vez el salón habitual y el nuevo. Se ignoran las franjas
    //retiradas por reimportación, las que cambiaron de día y las cuya fecha no
    //está cubierta por una asignación vigente. franjaExcluida permite omitir la
    //propia ocurrencia al validar un cambio de la misma clase.
    @Query("""
            SELECT c FROM CambioPuntualAula c
            JOIN c.franja f
            WHERE c.fechaClase = :fecha
              AND f.diaSemana = :diaSemana
              AND f.activa = true
              AND f.horaInicio < :horaFin
              AND f.horaFin > :horaInicio
              AND c.tipoEvento = :tipo
              AND (c.espacioHabitual.id IN :ids OR c.espacioNuevo.id IN :ids)
              AND (:franjaExcluida IS NULL OR f.id <> :franjaExcluida)
              AND EXISTS (SELECT 1 FROM AsignacionEspacio a
                          WHERE a.franja.id = f.id
                            AND a.vigenteDesde <= c.fechaClase
                            AND a.vigenteHasta >= c.fechaClase)
              AND c.id = (SELECT MAX(c2.id) FROM CambioPuntualAula c2
                          WHERE c2.franja.id = c.franja.id
                            AND c2.fechaClase = c.fechaClase)
            """)
    List<CambioPuntualAula> findCambiosVigentes(
            @Param("fecha") LocalDate fecha,
            @Param("diaSemana") Integer diaSemana,
            @Param("horaInicio") LocalTime horaInicio,
            @Param("horaFin") LocalTime horaFin,
            @Param("ids") List<Integer> ids,
            @Param("franjaExcluida") Integer franjaExcluida,
            @Param("tipo") TipoEventoCambioAula tipo);
}