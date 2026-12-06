-- HU-33: conserva el registro de una evidencia despues de borrar su imagen de Cloudinary.
ALTER TABLE evidencia_reporte
    ADD COLUMN IF NOT EXISTS expirada_en TIMESTAMP;

-- Evita repetir la consulta de limpieza cada noche sobre evidencias ya procesadas.
CREATE INDEX IF NOT EXISTS idx_evidencia_reporte_pendiente_expiracion
    ON evidencia_reporte(creado_en)
    WHERE public_id IS NOT NULL AND expirada_en IS NULL;
