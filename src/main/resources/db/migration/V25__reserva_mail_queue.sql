-- El aviso operativo de una reserva (administrador/logistica) pasa a una cola:
-- se guarda en envio_correo y un worker lo envia espaciado para respetar el
-- limite de velocidad del proveedor SMTP (550 too many emails per second).
-- El indice unico anterior agrupaba todas las tareas async por
-- (destinatario_id, tipo) e impedia dos avisos pendientes del mismo
-- administrador para reservas distintas. Se reemplaza por reglas por tipo:
-- ACTIVACION conserva una tarea activa por destinatario; RESERVA_OPERATIVA
-- permite una tarea activa por (destinatario, reserva).

DROP INDEX IF EXISTS uq_envio_async_activo;

CREATE UNIQUE INDEX uq_envio_async_activo_activacion
    ON envio_correo(destinatario_id)
    WHERE procesamiento_async AND estado IN ('PENDIENTE', 'ENVIANDO') AND tipo = 'ACTIVACION';

CREATE UNIQUE INDEX uq_envio_async_activo_reserva
    ON envio_correo(destinatario_id, reserva_id)
    WHERE procesamiento_async AND estado IN ('PENDIENTE', 'ENVIANDO') AND tipo = 'RESERVA_OPERATIVA';
