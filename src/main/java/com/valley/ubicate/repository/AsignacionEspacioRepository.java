package com.valley.ubicate.repository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.AsignacionEspacio;

public interface AsignacionEspacioRepository extends JpaRepository<AsignacionEspacio, Integer> {

    boolean existsByFranjaId(Integer franjaId);

    @Query("""
            SELECT a FROM AsignacionEspacio a
            JOIN FETCH a.franja f
            JOIN FETCH a.espacio e
            LEFT JOIN FETCH e.sede
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque
            WHERE a.vigenteDesde <= :fecha
              AND a.vigenteHasta >= :fecha
              AND f.diaSemana = :diaSemana
            ORDER BY f.horaFin ASC
            """)
    List<AsignacionEspacio> findVigentesDelDia(
            @Param("fecha") LocalDate fecha,
            @Param("diaSemana") Integer diaSemana);

    //@esteban moreno
    //devuelve los ids de espacios con una asignacion academica vigente en la
    //fecha consultada y cuya franja (dia de semana + hora) se solapa con el
    //rango [horaInicio, horaFin) de ese dia. Solo franjas activas: una
    //reimportacion que retiro la clase no debe seguir bloqueando el salon.
    @Query("""
            SELECT DISTINCT a.espacio.id FROM AsignacionEspacio a
            JOIN a.franja f
            WHERE a.espacio.id IN :ids
              AND a.vigenteDesde <= :fecha
              AND a.vigenteHasta >= :fecha
              AND f.diaSemana = :diaSemana
              AND f.activa = true
              AND f.horaInicio < :horaFin
              AND f.horaFin > :horaInicio
            """)
    List<Integer> findEspaciosOcupadosPorAsignacion(
            @Param("ids") List<Integer> ids,
            @Param("fecha") LocalDate fecha,
            @Param("diaSemana") Integer diaSemana,
            @Param("horaInicio") LocalTime horaInicio,
            @Param("horaFin") LocalTime horaFin);

    //@HU-25 - misma consulta pero excluyendo la propia franja, para que al
    //cambiar el salon de una clase su asignacion habitual no se compute como
    //choque contra si misma. Las demas clases y reservas siguen contando.
    @Query("""
            SELECT DISTINCT a.espacio.id FROM AsignacionEspacio a
            JOIN a.franja f
            WHERE a.espacio.id IN :ids
              AND a.vigenteDesde <= :fecha
              AND a.vigenteHasta >= :fecha
              AND f.diaSemana = :diaSemana
              AND f.activa = true
              AND f.horaInicio < :horaFin
              AND f.horaFin > :horaInicio
              AND (:franjaExcluida IS NULL OR f.id <> :franjaExcluida)
            """)
    List<Integer> findEspaciosOcupadosPorClases(
            @Param("ids") List<Integer> ids,
            @Param("fecha") LocalDate fecha,
            @Param("diaSemana") Integer diaSemana,
            @Param("horaInicio") LocalTime horaInicio,
            @Param("horaFin") LocalTime horaFin,
            @Param("franjaExcluida") Integer franjaExcluida);

    //@HU-25 - horario oficial: devuelve las clases distintas de :franjaExcluida
    //que se solapan con el rango en esos espacios, con grupo, asignatura y
    //docente para mostrar el conflicto en el selector de candidatos.
    @Query("""
            SELECT a FROM AsignacionEspacio a
            JOIN FETCH a.franja f
            JOIN FETCH f.grupo g
            JOIN FETCH g.asignatura asig
            JOIN FETCH g.docente doc
            WHERE a.espacio.id IN :ids
              AND a.vigenteDesde <= :fecha
              AND a.vigenteHasta >= :fecha
              AND f.diaSemana = :diaSemana
              AND f.activa = true
              AND f.horaInicio < :horaFin
              AND f.horaFin > :horaInicio
              AND f.id <> :franjaExcluida
            ORDER BY f.horaInicio ASC
            """)
    List<AsignacionEspacio> findClasesSolapadas(
            @Param("ids") List<Integer> ids,
            @Param("fecha") LocalDate fecha,
            @Param("diaSemana") Integer diaSemana,
            @Param("horaInicio") LocalTime horaInicio,
            @Param("horaFin") LocalTime horaFin,
            @Param("franjaExcluida") Integer franjaExcluida);

    //@lady vidal
    //trae las asignaciones academicas de la semana (lunes a sabado) junto con
    //su espacio, franja, grupo, asignatura y docente en una sola consulta
    //(JOIN FETCH) para dibujar el horario sin caer en el problema N+1.
    //docente y asignatura son filtros opcionales por nombre/codigo.
    @Query("""
            SELECT a FROM AsignacionEspacio a
            JOIN FETCH a.espacio e
            JOIN FETCH a.franja f
            JOIN FETCH f.grupo g
            JOIN FETCH g.asignatura asig
            JOIN FETCH g.docente doc
            WHERE e.id IN :ids
              AND a.vigenteDesde <= :fechaFin
              AND a.vigenteHasta >= :fechaInicio
              AND f.diaSemana BETWEEN 1 AND 6
              AND f.horaInicio < :horaFin
              AND f.horaFin > :horaInicio
              AND (:docente IS NULL
                    OR LOWER(doc.nombre) LIKE LOWER(CONCAT('%', CAST(:docente AS string), '%')))
              AND (:asignatura IS NULL
                    OR LOWER(asig.nombre) LIKE LOWER(CONCAT('%', CAST(:asignatura AS string), '%'))
                    OR LOWER(asig.codigo) LIKE LOWER(CONCAT('%', CAST(:asignatura AS string), '%')))
            ORDER BY f.diaSemana ASC, f.horaInicio ASC
            """)
    List<AsignacionEspacio> findAsignacionesSemana(
            @Param("ids") List<Integer> ids,
            @Param("fechaInicio") LocalDate fechaInicio,
            @Param("fechaFin") LocalDate fechaFin,
            @Param("horaInicio") LocalTime horaInicio,
            @Param("horaFin") LocalTime horaFin,
            @Param("docente") String docente,
            @Param("asignatura") String asignatura);

    //@HU-25 - salón habitual de una franja en una fecha concreta. Es la
    //asignación que la clase ocupa siempre y contra la que se resuelve el
    //doble bloqueo de un cambio puntual vigente.
    @Query("""
            SELECT a FROM AsignacionEspacio a
            WHERE a.franja.id = :franjaId
              AND a.vigenteDesde <= :fecha
              AND a.vigenteHasta >= :fecha
            ORDER BY a.id ASC
            """)
    List<AsignacionEspacio> findVigentesDeFranja(
            @Param("franjaId") Integer franjaId,
            @Param("fecha") LocalDate fecha);

    //consulta pública: la ubicación de cada franja del periodo, si la tiene.
    //Se usa un LEFT JOIN porque una clase sin salón asignado también debe
    //aparecer en el horario general.
    @Query("""
            SELECT a FROM AsignacionEspacio a
            JOIN FETCH a.franja f
            JOIN FETCH a.espacio e
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque b
            LEFT JOIN FETCH e.sede s
            WHERE f.grupo.periodo.id = :periodoId
            """)
    List<AsignacionEspacio> buscarPorPeriodo(@Param("periodoId") Integer periodoId);

    //@fix-santiago - la vigencia de una asignacion nace de las fechas del
    //periodo (una asignacion por franja, sin rangos personalizados); si el
    //periodo se edita hay que reflejarlo para que proximas y el cambio
    //puntual de salon sigan encontrando las clases.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE AsignacionEspacio a
            SET a.vigenteDesde = :fechaInicio,
                a.vigenteHasta = :fechaFin
            WHERE a.franja.id IN (
                SELECT f.id FROM FranjaAcademica f
                WHERE f.grupo.periodo.id = :periodoId)
            """)
    int actualizarVigenciaPorPeriodo(@Param("periodoId") Integer periodoId,
            @Param("fechaInicio") LocalDate fechaInicio,
            @Param("fechaFin") LocalDate fechaFin);

    //@esteban moreno
    //ubicaciones de las franjas de la pagina consultada; se piden de una sola
    //vez por lote para no traer todas las asignaciones del periodo ni hacer
    //una consulta por clase. El orden por id deja elegir de forma estable la
    //primera asignacion cuando una franja tiene mas de una.
    @Query("""
            SELECT a FROM AsignacionEspacio a
            JOIN FETCH a.franja f
            JOIN FETCH a.espacio e
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque b
            LEFT JOIN FETCH e.sede s
            WHERE f.id IN :franjaIds
            ORDER BY a.id ASC
            """)
    List<AsignacionEspacio> buscarPorFranjas(@Param("franjaIds") Collection<Integer> franjaIds);
}
