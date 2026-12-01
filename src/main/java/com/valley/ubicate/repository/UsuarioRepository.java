package com.valley.ubicate.repository;

import com.valley.ubicate.model.Usuario;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;


public interface UsuarioRepository extends JpaRepository<Usuario, Integer> {
    @Query(value = "select * from usuario where id = :id for update skip locked", nativeQuery = true)
    Optional<Usuario> findParaCola(@Param("id") Integer id);
    @Query("select lower(trim(u.correoInstitucional)) from Usuario u where lower(trim(u.correoInstitucional)) in :correos")
    java.util.List<String> findCorreosExistentes(@Param("correos") java.util.Collection<String> correos);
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

    // lady vidal - obtiene usuarios notificables por rol/sede; la preferencia de correo se valida al enviar email
    @Query("""
            select u from Usuario u
            join u.rol r
            where u.sede.id = :sedeId
              and r.nombre in :roles
              and u.id <> :excludeId
            """)
    java.util.List<Usuario> findNotificables(@Param("sedeId") Integer sedeId,
            @Param("roles") java.util.Collection<String> roles,
            @Param("excludeId") Integer excludeId);

    @Query("""
            select u from Usuario u
            join u.rol r
            where r.nombre = :rol
            order by u.id
            """)
    java.util.List<Usuario> findByRolNombre(@Param("rol") String rol);

}
