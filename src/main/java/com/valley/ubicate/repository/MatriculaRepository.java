package com.valley.ubicate.repository;

import com.valley.ubicate.model.Matricula;
import com.valley.ubicate.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MatriculaRepository extends JpaRepository<Matricula, Integer> {

    // @juan david - obtiene el programa del estudiante a traves de matricula -> grupo -> programa
    //@esteban moreno
    //se une explicitamente el programa y se descartan los nombres nulos: un
    //programa sin nombre no debe llegar al servicio (rompia el login con NPE)
    @Query("""
            SELECT pr.nombre
            FROM Matricula m
            JOIN m.grupo g
            JOIN g.programa pr
            JOIN g.periodo p
            WHERE m.estudiante.id = :usuarioId
              AND pr.nombre IS NOT NULL
            ORDER BY p.fechaInicio DESC
            """)
    List<String> findProgramasByEstudianteId(@Param("usuarioId") Integer usuarioId);

    //@esteban moreno
    //ids de los grupos que el estudiante sigue en el periodo indicado; es la
    //seleccion que la pantalla "mis horarios" guarda y reemplaza en matricula
    @Query("""
            SELECT m.grupo.id
            FROM Matricula m
            WHERE m.estudiante.id = :estudianteId
              AND m.grupo.periodo.id = :periodoId
            ORDER BY m.grupo.id
            """)
    List<Integer> findGruposSeguidos(@Param("estudianteId") Integer estudianteId,
            @Param("periodoId") Integer periodoId);

    // @juan david - estudiantes que siguen un grupo; el correo de clase se
    // envia solo a los favoritos guardados en matricula.
    @Query("""
            SELECT DISTINCT u
            FROM Matricula m
            JOIN m.estudiante u
            WHERE m.grupo.id = :grupoId
            ORDER BY u.nombre
            """)
    List<Usuario> findEstudiantesPorGrupo(@Param("grupoId") Integer grupoId);

    //@esteban moreno
    //borra del estudiante y del periodo las filas que quedaron fuera de la
    //lista enviada; solo corre dentro de la transaccion del PUT de seguimiento
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            DELETE FROM Matricula m
            WHERE m.estudiante.id = :estudianteId
              AND m.grupo.id IN (
                    SELECT g.id FROM Grupo g WHERE g.periodo.id = :periodoId)
              AND m.grupo.id IN :grupoIds
            """)
    int eliminarSeguimiento(@Param("estudianteId") Integer estudianteId,
            @Param("periodoId") Integer periodoId,
            @Param("grupoIds") java.util.Collection<Integer> grupoIds);
}