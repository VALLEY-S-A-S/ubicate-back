package com.valley.ubicate.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.valley.ubicate.model.NotificacionReserva;

public interface NotificacionReservaRepository extends JpaRepository<NotificacionReserva, Integer> {

    @Query("""
            SELECT n FROM NotificacionReserva n
            JOIN FETCH n.reserva r
            JOIN FETCH r.espacio e
            LEFT JOIN FETCH e.sede
            LEFT JOIN FETCH e.piso p
            LEFT JOIN FETCH p.bloque
            LEFT JOIN FETCH e.tipoEspacio
            WHERE n.destinatario.id = :destinatarioId
              AND n.creadaEn >= :desde
              AND n.creadaEn <= :hasta
              AND (:tipoEvento IS NULL OR n.tipoEvento = :tipoEvento)
              AND (:leida IS NULL
                   OR (:leida = true AND n.leidaEn IS NOT NULL)
                   OR (:leida = false AND n.leidaEn IS NULL))
            ORDER BY n.creadaEn DESC
            """)
    Page<NotificacionReserva> findMisNotificaciones(
            @Param("destinatarioId") Integer destinatarioId,
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("tipoEvento") String tipoEvento,
            @Param("leida") Boolean leida,
            Pageable pageable);

    long countByDestinatarioIdAndLeidaEnIsNull(Integer destinatarioId);

    List<NotificacionReserva> findByDestinatarioIdAndLeidaEnIsNull(Integer destinatarioId);

    Optional<NotificacionReserva> findByIdAndDestinatarioId(Integer id, Integer destinatarioId);

    boolean existsByReservaIdAndDestinatarioIdAndTipoEvento(
            Integer reservaId, Integer destinatarioId, String tipoEvento);

    @Modifying
    @Query(value = """
            INSERT INTO notificacion_reserva(reserva_id, destinatario_id, tipo_evento, creada_en)
            VALUES (:reservaId, :destinatarioId, :tipoEvento, :creadaEn)
            ON CONFLICT (reserva_id, destinatario_id, tipo_evento) DO NOTHING
            """, nativeQuery = true)
    int insertarSiNoExiste(@Param("reservaId") Integer reservaId,
            @Param("destinatarioId") Integer destinatarioId,
            @Param("tipoEvento") String tipoEvento,
            @Param("creadaEn") LocalDateTime creadaEn);
}
