package com.valley.ubicate.repository;

import com.valley.ubicate.model.EnvioCorreo;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnvioCorreoRepository extends JpaRepository<EnvioCorreo, Integer> {
    @org.springframework.data.jpa.repository.Query(value = """
        select id from (
          select id, proximo_intento_en as vence from envio_correo
          where procesamiento_async and tipo = 'ACTIVACION' and estado = 'PENDIENTE' and proximo_intento_en <= :ahora
          union all
          select id, bloqueado_hasta as vence from envio_correo
          where procesamiento_async and tipo = 'ACTIVACION' and estado = 'ENVIANDO' and bloqueado_hasta <= :ahora
        ) tareas order by vence, id limit 20
        """, nativeQuery = true)
    java.util.List<Integer> findCandidatos(@org.springframework.data.repository.query.Param("ahora") java.time.LocalDateTime ahora);

    @org.springframework.data.jpa.repository.Query(value = """
        select id from (
          select id, proximo_intento_en as vence from envio_correo
          where procesamiento_async and tipo in ('RESERVA_OPERATIVA', 'RESERVA_CANCELACION') and estado = 'PENDIENTE' and proximo_intento_en <= :ahora
          union all
          select id, bloqueado_hasta as vence from envio_correo
          where procesamiento_async and tipo in ('RESERVA_OPERATIVA', 'RESERVA_CANCELACION') and estado = 'ENVIANDO' and bloqueado_hasta <= :ahora
        ) tareas order by vence, id limit 10
        """, nativeQuery = true)
    java.util.List<Integer> findCandidatosReserva(@org.springframework.data.repository.query.Param("ahora") java.time.LocalDateTime ahora);

    @org.springframework.data.jpa.repository.Query("select c.reserva.id from EnvioCorreo c where c.id = :id")
    java.util.Optional<Integer> findReservaId(@org.springframework.data.repository.query.Param("id") Integer id);

    java.util.List<EnvioCorreo> findByReservaIdAndTipoAndEstado(Integer reservaId, String tipo, String estado);

    @org.springframework.data.jpa.repository.Query("select c.destinatario.id from EnvioCorreo c where c.id = :id")
    java.util.Optional<Integer> findDestinatario(@org.springframework.data.repository.query.Param("id") Integer id);
    java.util.List<EnvioCorreo> findByImportacionFilaImportacionIdAndProcesamientoAsyncTrueOrderByCreadoEnDescIdDesc(Integer importacionId);
    java.util.List<EnvioCorreo> findByDestinatarioIdAndTipoIn(Integer usuarioId, java.util.Collection<String> tipos);
}
