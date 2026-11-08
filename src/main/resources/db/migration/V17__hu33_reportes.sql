-- HU-33: reemplaza el rol LOGISTICA por TECNICO y prepara el catalogo de reportes.
INSERT INTO rol (nombre) VALUES ('TECNICO')
ON CONFLICT (nombre) DO NOTHING;

UPDATE usuario
SET rol_id = (SELECT id FROM rol WHERE nombre = 'TECNICO')
WHERE rol_id = (SELECT id FROM rol WHERE nombre = 'LOGISTICA');

DELETE FROM rol
WHERE nombre = 'LOGISTICA'
  AND NOT EXISTS (SELECT 1 FROM usuario u WHERE u.rol_id = rol.id);

INSERT INTO tipo_anomalia (nombre) VALUES
    ('Daño de insumos'),
    ('Falta de aseo'),
    ('Elemento faltante'),
    ('Otro')
ON CONFLICT (nombre) DO NOTHING;

CREATE INDEX IF NOT EXISTS idx_reporte_estado_creado
    ON reporte(estado, creado_en DESC);
