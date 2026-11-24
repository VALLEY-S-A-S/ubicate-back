-- V17: elemento del inventario asociado al reporte y bandera en el tipo de anomalia.

ALTER TABLE tipo_anomalia
    ADD COLUMN IF NOT EXISTS requiere_elemento BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE tipo_anomalia
SET requiere_elemento = TRUE
WHERE nombre IN ('Daño de insumos', 'Elemento faltante');

ALTER TABLE reporte
    ADD COLUMN IF NOT EXISTS elemento_id INTEGER REFERENCES elemento_catalogo(id),
    ADD COLUMN IF NOT EXISTS elemento_nombre VARCHAR(150);

CREATE INDEX IF NOT EXISTS idx_reporte_elemento ON reporte(elemento_id);
