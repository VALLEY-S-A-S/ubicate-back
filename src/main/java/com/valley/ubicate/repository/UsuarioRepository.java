package com.valley.ubicate.repository;

import com.valley.ubicate.model.Usuario;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;


public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {
    //@esteban moreno roa
    //metodo para encontrar el usuario por el correo institucional, se usa
    //entitygraph para traer el rol de forma eager y evitar la carga perezosa
    //fuera de transaccion
    @EntityGraph(attributePaths = {"rol", "sede"})
    Optional<Usuario> findByCorreoInstitucional(String correoInstitucional);

}