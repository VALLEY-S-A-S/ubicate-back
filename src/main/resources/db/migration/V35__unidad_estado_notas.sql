-- Baja lógica de unidades físicas: estado activo + motivo (notas).
ALTER TABLE unidad_elemento
    ADD COLUMN IF NOT EXISTS activo BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS notas VARCHAR(300);

CREATE INDEX IF NOT EXISTS idx_unidad_espacio_activo
    ON unidad_elemento(espacio_id, activo);
