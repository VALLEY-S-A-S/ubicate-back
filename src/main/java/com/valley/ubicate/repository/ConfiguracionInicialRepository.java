package com.valley.ubicate.repository;

import com.valley.ubicate.model.ConfiguracionInicial;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ConfiguracionInicialRepository extends JpaRepository<ConfiguracionInicial, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ConfiguracionInicial c where c.id = 1")
    Optional<ConfiguracionInicial> findParaActualizar();
}
