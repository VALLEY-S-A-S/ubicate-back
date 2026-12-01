ALTER TABLE periodo_academico
    ADD COLUMN activo BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE periodo_academico SET activo = FALSE;
UPDATE periodo_academico SET activo = TRUE WHERE nombre = '2026-2';

INSERT INTO periodo_academico (nombre, fecha_inicio, fecha_fin, activo)
SELECT '2026-2', DATE '2026-08-01', DATE '2026-12-15', TRUE
WHERE NOT EXISTS (SELECT 1 FROM periodo_academico WHERE nombre = '2026-2');

INSERT INTO periodo_academico (nombre, fecha_inicio, fecha_fin, activo)
SELECT '2027-1', DATE '2027-02-01', DATE '2027-06-30', FALSE
WHERE NOT EXISTS (SELECT 1 FROM periodo_academico WHERE nombre = '2027-1');

INSERT INTO periodo_academico (nombre, fecha_inicio, fecha_fin, activo)
SELECT '2027-2', DATE '2027-08-01', DATE '2027-12-15', FALSE
WHERE NOT EXISTS (SELECT 1 FROM periodo_academico WHERE nombre = '2027-2');

CREATE INDEX IF NOT EXISTS idx_periodo_academico_activo ON periodo_academico(activo);
