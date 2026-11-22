package com.valley.ubicate.repository;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.FranjaAcademica;

public interface FranjaAcademicaRepository extends JpaRepository<FranjaAcademica, Integer> {

    //trae las franjas del periodo academico indicado con sus datos academicos
    //completos y que todavia no tienen ninguna asignacion de espacio.
    @Query("""
            SELECT f FROM FranjaAcademica f
            JOIN FETCH f.grupo g
            JOIN FETCH g.asignatura asig
            JOIN FETCH g.programa prog
            JOIN FETCH g.docente doc
            JOIN FETCH g.periodo per
            WHERE per.id = :periodoId
              AND f.diaSemana BETWEEN 1 AND 6
              AND NOT EXISTS (
                    SELECT 1 FROM AsignacionEspacio a WHERE a.franja.id = f.id)
              AND (:docente IS NULL
                    OR LOWER(doc.nombre) LIKE LOWER(CONCAT('%', CAST(:docente AS string), '%')))
              AND (:asignatura IS NULL
                    OR LOWER(asig.nombre) LIKE LOWER(CONCAT('%', CAST(:asignatura AS string), '%'))
                    OR LOWER(asig.codigo) LIKE LOWER(CONCAT('%', CAST(:asignatura AS string), '%')))
              AND (:grupo IS NULL
                    OR LOWER(g.codigo) LIKE LOWER(CONCAT('%', CAST(:grupo AS string), '%')))
              AND (:programa IS NULL
                    OR LOWER(prog.nombre) LIKE LOWER(CONCAT('%', CAST(:programa AS string), '%')))
              AND (:diaSemana = 0 OR f.diaSemana = :diaSemana)
              AND f.horaFin > :horaInicio
              AND f.horaInicio < :horaFin
            ORDER BY f.diaSemana ASC, f.horaInicio ASC, doc.nombre ASC, asig.nombre ASC
            """)
    List<FranjaAcademica> buscarCandidatasPendientes(
            @Param("periodoId") Integer periodoId,
            @Param("docente") String docente,
            @Param("asignatura") String asignatura,
            @Param("grupo") String grupo,
            @Param("programa") String programa,
            @Param("diaSemana") Integer diaSemana,
            @Param("horaInicio") LocalTime horaInicio,
            @Param("horaFin") LocalTime horaFin);

    Optional<FranjaAcademica> findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(
            Integer grupoId, Integer diaSemana, LocalTime horaInicio, LocalTime horaFin);

    //consulta pública: todas las franjas del periodo con sus datos académicos,
    //sin filtrar por usuario ni por matrícula.
    @Query("""
            SELECT f FROM FranjaAcademica f
            JOIN FETCH f.grupo g
            JOIN FETCH g.asignatura a
            JOIN FETCH g.docente d
            JOIN FETCH g.periodo p
            LEFT JOIN FETCH g.programa pr
            WHERE p.id = :periodoId
              AND f.diaSemana BETWEEN 1 AND 7
            """)
    List<FranjaAcademica> buscarPorPeriodo(@Param("periodoId") Integer periodoId);

    //@esteban moreno
    //franjas de un dia de los grupos que el estudiante sigue en el periodo
    //vigente, con datos academicos completos; el exists resuelve la
    //seleccion guardada en matricula sin traer filas de mas
    @Query("""
            SELECT f FROM FranjaAcademica f
            JOIN FETCH f.grupo g
            JOIN FETCH g.asignatura a
            JOIN FETCH g.docente d
            JOIN FETCH g.periodo p
            WHERE p.id = :periodoId
              AND f.diaSemana = :diaSemana
              AND EXISTS (
                    SELECT m.id FROM Matricula m
                    WHERE m.grupo.id = g.id
                      AND m.estudiante.id = :estudianteId)
            ORDER BY f.horaInicio ASC
            """)
    List<FranjaAcademica> findDelEstudianteDia(@Param("estudianteId") Integer estudianteId,
            @Param("periodoId") Integer periodoId,
            @Param("diaSemana") Integer diaSemana);

    //@esteban moreno
    //franjas de un dia de los grupos que tienen al docente autenticado en el
    //periodo vigente; el docente no usa matricula, solo su usuario en grupo
    @Query("""
            SELECT f FROM FranjaAcademica f
            JOIN FETCH f.grupo g
            JOIN FETCH g.asignatura a
            JOIN FETCH g.docente d
            JOIN FETCH g.periodo p
            WHERE p.id = :periodoId
              AND f.diaSemana = :diaSemana
              AND d.id = :docenteId
            ORDER BY f.horaInicio ASC
            """)
    List<FranjaAcademica> findDelDocenteDia(@Param("docenteId") Integer docenteId,
            @Param("periodoId") Integer periodoId,
            @Param("diaSemana") Integer diaSemana);
}
