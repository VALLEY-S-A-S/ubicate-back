-- HU-09: trazabilidad de reservas. La tabla evento_reserva ya existia (V1) pero
-- nunca se llenaba. Backfill de eventos a partir de los timestamps de reserva,
-- mas indices para la consulta de auditoria.

INSERT INTO evento_reserva (reserva_id, actor_id, tipo_evento, fecha_evento)
SELECT id, solicitante_id, 'CREADA', creada_en
FROM reserva;

INSERT INTO evento_reserva (reserva_id, actor_id, tipo_evento, fecha_evento)
SELECT id, solicitante_id, 'CANCELADA', cancelada_en
FROM reserva
WHERE cancelada_en IS NOT NULL;

INSERT INTO evento_reserva (reserva_id, actor_id, tipo_evento, fecha_evento)
SELECT id, solicitante_id, 'LIBERADA', liberada_en
FROM reserva
WHERE liberada_en IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_evento_reserva_reserva ON evento_reserva (reserva_id);
CREATE INDEX IF NOT EXISTS idx_evento_reserva_fecha ON evento_reserva (fecha_evento);
