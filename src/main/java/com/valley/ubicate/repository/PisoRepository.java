package com.valley.ubicate.repository;

import com.valley.ubicate.model.Piso;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PisoRepository extends JpaRepository<Piso, Integer> {
    List<Piso> findByBloqueId(Integer bloqueId);
}