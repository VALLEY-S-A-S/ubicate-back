package com.valley.ubicate.repository;

import com.valley.ubicate.model.Piso;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PisoRepository extends JpaRepository<Piso, Integer> {
}