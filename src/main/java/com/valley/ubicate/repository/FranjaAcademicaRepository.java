package com.valley.ubicate.repository;

import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
                    OR (g.numeroGrupo IS NOT NULL AND LOWER(g.numeroGrupo) LIKE LOWER(CONCAT('%', CAST(:grupo AS string), '%')))
                    OR LOWER(g.codigo) = LOWER(CAST(:grupo AS string)))
              AND (:programa IS NULL
                    OR (prog.nombre IS NOT NULL AND LOWER(prog.nombre) LIKE LOWER(CONCAT('%', CAST(:programa AS string), '%')))
                    OR (prog.codigo IS NOT NULL AND LOWER(prog.codigo) LIKE LOWER(CONCAT('%', CAST(:programa AS string), '%'))))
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

    // franjas que siguen vigentes de un grupo; una reimportación desactiva las
    // que ya no aparecen en el archivo y sus eventos dejan de aplicarse.
    List<FranjaAcademica> findByGrupoIdAndActivaTrue(Integer grupoId);

    //@HU-25 - franjas activas de un docente en el periodo, para preparar la
    //próxima ocurrencia de cada clase antes de pedir el cambio de salón.
    @Query("""
            SELECT f FROM FranjaAcademica f
            JOIN FETCH f.grupo g
            JOIN FETCH g.asignatura a
            WHERE g.docente.id = :docenteId
              AND g.periodo.id = :periodoId
              AND f.activa = true
              AND f.diaSemana BETWEEN 1 AND 6
            ORDER BY f.diaSemana ASC, f.horaInicio ASC, f.id ASC
            """)
    List<FranjaAcademica> findActivasDelDocente(
            @Param("docenteId") Integer docenteId,
            @Param("periodoId") Integer periodoId);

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
    //consulta paginada del horario general: el dia y los filtros de texto se
    //aplican en la base de datos y solo se devuelven las franjas de la pagina
    //pedida, en vez de construir todas las clases en memoria. El texto se
    //compara en minusculas y sin acentos con translate() para conservar el
    //comportamiento del filtro anterior, que normalizaba en java; el parametro
    //ya llega normalizado y en minusculas desde el servicio. El primer
    //argumento de translate() son los acentos que FranjasExcel.normalizar()
    //elimina y el segundo su version plana, uno a uno y con el mismo largo:
    //áéíóúüñàèìòùãõçäëïö -> aeiouunaeiouaocaeio
    //@esteban moreno
    //cada resultado de translate() va envuelto en cast(... AS string) porque
    //Hibernate 6 no infiere el tipo de retorno de function('translate', ...) y
    //lo trata como Object; LIKE exige una expresion de texto y sin ese cast la
    //validacion de la consulta falla al arrancar con "Operand of 'like' is of
    //type 'java.lang.Object' which is not a string". El cast solo aclara el
    //tipo a Hibernate: los filtros siguen llegando como parametros enlazados
    //(:docente, :asignatura), no se concatenan en la consulta.
    @Query(value = """
            SELECT f FROM FranjaAcademica f
            JOIN FETCH f.grupo g
            JOIN FETCH g.asignatura a
            JOIN FETCH g.docente d
            JOIN FETCH g.periodo p
            WHERE p.id = :periodoId
              AND f.diaSemana BETWEEN 1 AND 7
              AND (:diaSemana = 0 OR f.diaSemana = :diaSemana)
              AND (:docente IS NULL
                    OR cast(function('translate', lower(d.nombre), 'áéíóúüñàèìòùãõçäëïö', 'aeiouunaeiouaocaeio') AS string)
                       LIKE CONCAT('%', CAST(:docente AS string), '%'))
              AND (:asignatura IS NULL
                    OR cast(function('translate', lower(a.nombre), 'áéíóúüñàèìòùãõçäëïö', 'aeiouunaeiouaocaeio') AS string)
                       LIKE CONCAT('%', CAST(:asignatura AS string), '%')
                    OR cast(function('translate', lower(a.codigo), 'áéíóúüñàèìòùãõçäëïö', 'aeiouunaeiouaocaeio') AS string)
                       LIKE CONCAT('%', CAST(:asignatura AS string), '%'))
            ORDER BY f.diaSemana ASC, f.horaInicio ASC, a.nombre ASC, d.nombre ASC, f.id ASC
            """, countQuery = """
            SELECT COUNT(f) FROM FranjaAcademica f
            JOIN f.grupo g
            JOIN g.asignatura a
            JOIN g.docente d
            JOIN g.periodo p
            WHERE p.id = :periodoId
              AND f.diaSemana BETWEEN 1 AND 7
              AND (:diaSemana = 0 OR f.diaSemana = :diaSemana)
              AND (:docente IS NULL
                    OR cast(function('translate', lower(d.nombre), 'áéíóúüñàèìòùãõçäëïö', 'aeiouunaeiouaocaeio') AS string)
                       LIKE CONCAT('%', CAST(:docente AS string), '%'))
              AND (:asignatura IS NULL
                    OR cast(function('translate', lower(a.nombre), 'áéíóúüñàèìòùãõçäëïö', 'aeiouunaeiouaocaeio') AS string)
                       LIKE CONCAT('%', CAST(:asignatura AS string), '%')
                    OR cast(function('translate', lower(a.codigo), 'áéíóúüñàèìòùãõçäëïö', 'aeiouunaeiouaocaeio') AS string)
                       LIKE CONCAT('%', CAST(:asignatura AS string), '%'))
            """)
    Page<FranjaAcademica> buscarPublicas(@Param("periodoId") Integer periodoId,
            @Param("diaSemana") Integer diaSemana,
            @Param("docente") String docente,
            @Param("asignatura") String asignatura,
            Pageable pageable);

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

    // Sesiones activas del periodo que empiezan en (desde, hasta], para el recordatorio push.
    @Query("""
            SELECT f FROM FranjaAcademica f
            JOIN FETCH f.grupo g
            JOIN FETCH g.asignatura
            JOIN FETCH g.docente
            WHERE g.periodo.id = :periodoId
              AND f.activa = true
              AND f.diaSemana = :diaSemana
              AND f.horaInicio > :desde
              AND f.horaInicio <= :hasta
            """)
    List<FranjaAcademica> findQueEmpiezanEntre(@Param("periodoId") Integer periodoId,
            @Param("diaSemana") Integer diaSemana,
            @Param("desde") java.time.LocalTime desde,
            @Param("hasta") java.time.LocalTime hasta);
}
