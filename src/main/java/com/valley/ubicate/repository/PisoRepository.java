package com.valley.ubicate.repository;

import com.valley.ubicate.model.Piso;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PisoRepository extends JpaRepository<Piso, Integer> {
    List<Piso> findByBloqueId(Integer bloqueId);

    List<Piso> findByBloqueSedeId(Integer sedeId);

    Optional<Piso> findByBloqueIdAndNumero(Integer bloqueId, Integer numero);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO piso (bloque_id, numero)
            VALUES (:bloqueId, :numero)
            ON CONFLICT (bloque_id, numero) DO NOTHING
            """, nativeQuery = true)
    int insertarSiNoExiste(@Param("bloqueId") Integer bloqueId,
                           @Param("numero") Integer numero);
}
