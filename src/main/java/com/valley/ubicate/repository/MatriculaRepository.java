package com.valley.ubicate.repository;

import com.valley.ubicate.model.Matricula;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MatriculaRepository extends JpaRepository<Matricula, Integer> {

    // @juan david - obtiene el programa del estudiante a traves de matricula -> grupo -> programa
    @Query("""
            SELECT g.programa.nombre
            FROM Matricula m
            JOIN m.grupo g
            JOIN g.periodo p
            WHERE m.estudiante.id = :usuarioId
            ORDER BY p.fechaInicio DESC
            """)
    List<String> findProgramasByEstudianteId(@Param("usuarioId") Integer usuarioId);
}