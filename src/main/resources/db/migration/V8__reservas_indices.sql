-- Índices para las validaciones de cruce de reservas por espacio y por usuario.

CREATE INDEX IF NOT EXISTS idx_reserva_espacio_rango
    ON reserva (espacio_id, inicio, fin);

CREATE INDEX IF NOT EXISTS idx_reserva_solicitante_rango
    ON reserva (solicitante_id, inicio, fin);
