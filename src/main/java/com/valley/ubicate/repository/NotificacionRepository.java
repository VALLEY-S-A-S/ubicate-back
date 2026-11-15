package com.valley.ubicate.repository;

import com.valley.ubicate.model.Notificacion;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificacionRepository extends JpaRepository<Notificacion, Integer> {
    boolean existsByDestinatarioIdAndOcupacionId(Integer destinatarioId, Integer ocupacionId);
}
