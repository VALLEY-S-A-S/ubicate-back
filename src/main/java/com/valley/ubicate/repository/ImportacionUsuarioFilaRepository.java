package com.valley.ubicate.repository;
import com.valley.ubicate.model.ImportacionUsuarioFila;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface ImportacionUsuarioFilaRepository extends JpaRepository<ImportacionUsuarioFila,Integer> {
    Optional<ImportacionUsuarioFila> findByUsuarioId(Integer usuarioId);
}
