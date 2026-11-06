package com.valley.ubicate.repository;

import com.valley.ubicate.model.EnvioCorreo;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnvioCorreoRepository extends JpaRepository<EnvioCorreo, Integer> {
    java.util.List<EnvioCorreo> findByDestinatarioIdAndTipoIn(Integer usuarioId, java.util.Collection<String> tipos);
}