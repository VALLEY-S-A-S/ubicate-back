package com.valley.ubicate.repository;

import com.valley.ubicate.model.TokenVerificacion;
import com.valley.ubicate.model.Usuario;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;

public interface TokenVerificacionRepository extends JpaRepository<TokenVerificacion, Integer> {

    Optional<TokenVerificacion> findByTokenHash(String tokenHash);
    @org.springframework.data.jpa.repository.Query("select t.usuario.id from TokenVerificacion t where t.tokenHash = :hash")
    Optional<Integer> findPropietario(@org.springframework.data.repository.query.Param("hash") String hash);
    java.util.List<TokenVerificacion> findByUsuarioIdAndUsadoEnIsNull(Integer usuarioId);

    java.util.Optional<TokenVerificacion> findFirstByUsuarioIdAndPropositoAndUsadoEnIsNullOrderByCreadoEnDesc(
            Integer usuarioId,
            com.valley.ubicate.model.PropositoToken proposito);
}