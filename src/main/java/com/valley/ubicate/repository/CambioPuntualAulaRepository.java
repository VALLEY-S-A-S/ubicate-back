package com.valley.ubicate.repository;

import com.valley.ubicate.model.CambioPuntualAula;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CambioPuntualAulaRepository extends JpaRepository<CambioPuntualAula, Integer> {

    // Último evento de una ocurrencia: manda el mayor id, no el timestamp.
    Optional<CambioPuntualAula> findTopByFranjaIdAndFechaClaseOrderByIdDesc(
            Integer franjaId, LocalDate fechaClase);

    // Historial completo de una ocurrencia en orden de aplicación.
    List<CambioPuntualAula> findByFranjaIdAndFechaClaseOrderByIdAsc(
            Integer franjaId, LocalDate fechaClase);

    // Eventos de una franja desde una fecha en adelante, ordenados para poder
    // reconstruir en memoria cuál es el último por fecha_clase.
    List<CambioPuntualAula> findByFranjaIdAndFechaClaseGreaterThanEqualOrderByFechaClaseAscIdAsc(
            Integer franjaId, LocalDate desde);
}