package com.valley.ubicate.repository;

import com.valley.ubicate.model.TokenVerificacion;
import com.valley.ubicate.model.Usuario;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.transaction.annotation.Transactional;

public interface TokenVerificacionRepository extends JpaRepository<TokenVerificacion, Integer> {

    Optional<TokenVerificacion> findByTokenHash(String tokenHash);

    @Modifying
    @Transactional
    void deleteAllByUsuario(Usuario usuario);
}