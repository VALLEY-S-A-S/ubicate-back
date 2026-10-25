package com.valley.ubicate.repository;

import com.valley.ubicate.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;


public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {
    //@esteban moreno roa
    //metodo para encontrar el usuario por el correo institucional
    Optional <Usuario> findByCorreoInstitucional(String correoInstitucional);

}