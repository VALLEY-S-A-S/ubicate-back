package com.valley.ubicate.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.valley.ubicate.model.TipoAnomalia;

public interface TipoAnomaliaRepository extends JpaRepository<TipoAnomalia, Integer> {

    List<TipoAnomalia> findAllByOrderByNombreAsc();
}
