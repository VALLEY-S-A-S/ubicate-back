-- V34: unidad fisica asignada por administracion al atender un reporte.
-- El reporte se sigue creando por tipo (elemento); la unidad exacta es opcional.
ALTER TABLE reporte ADD COLUMN IF NOT EXISTS unidad_id INTEGER REFERENCES unidad_elemento(id);
CREATE INDEX IF NOT EXISTS idx_reporte_unidad ON reporte(unidad_id);
