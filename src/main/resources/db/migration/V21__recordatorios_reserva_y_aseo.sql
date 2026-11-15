ALTER TABLE reserva
    ADD COLUMN recordatorio_enviado_en TIMESTAMP;

CREATE UNIQUE INDEX uq_notificacion_destinatario_ocupacion
    ON notificacion(destinatario_id, ocupacion_id);
