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

    // Bloquea en orden de id las cuentas que se van a reimportar para que dos
    // archivos simultáneos no se pisen. Sin fetch join: el bloqueo aplica solo
    // a usuario y los datos perezosos se resuelven dentro de la transacción.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select u from Usuario u
            where lower(trim(u.correoInstitucional)) in :correos
            order by u.id
            """)
    java.util.List<Usuario> findPorCorreosParaActualizar(@Param("correos") java.util.Collection<String> correos);

    // Desactiva todas las cuentas salvo los roles administrativos indicados.
    // Incrementa token_version para cerrar las sesiones vigentes (JWT).
    @org.springframework.data.jpa.repository.Modifying
    @Query("""
            update Usuario u
            set u.activo = false,
                u.desactivadoEn = :ahora,
                u.motivoDesactivacion = :motivo,
                u.tokenVersion = u.tokenVersion + 1
            where u.activo = true
              and u.rol.nombre not in :rolesExcluidos
            """)
    int desactivarExceptoRoles(
            @Param("rolesExcluidos") java.util.Collection<String> rolesExcluidos,
            @Param("ahora") java.time.LocalDateTime ahora,
            @Param("motivo") String motivo);

}
