package com.valley.ubicate.repository;

import com.valley.ubicate.model.Usuario;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;


public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {
    boolean existsBy();
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id = :id")
    Optional<Usuario> findParaActualizar(@Param("id") Integer id);
    @Query("select u.id from Usuario u where lower(trim(u.correoInstitucional)) = lower(trim(:correo))")
    Optional<Integer> findIdPorCorreo(@Param("correo") String correo);
    //@esteban moreno roa
    //metodo para encontrar el usuario por el correo institucional, se usa
    //entitygraph para traer el rol de forma eager y evitar la carga perezosa
    //fuera de transaccion
    @EntityGraph(attributePaths = {"rol", "sede"})
    @Query("select u from Usuario u where lower(trim(u.correoInstitucional)) = lower(trim(:correoInstitucional))")
    Optional<Usuario> findByCorreoInstitucional(@Param("correoInstitucional") String correoInstitucional);

}
