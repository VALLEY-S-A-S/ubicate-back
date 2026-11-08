package com.valley.ubicate.repository;

import com.valley.ubicate.model.ImportacionUsuario;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportacionUsuarioRepository extends JpaRepository<ImportacionUsuario, Integer> {
    Optional<ImportacionUsuario> findByIdAndSedeId(Integer id, Integer sedeId);
}
