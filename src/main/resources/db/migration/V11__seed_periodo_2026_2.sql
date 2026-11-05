INSERT INTO periodo_academico (nombre, fecha_inicio, fecha_fin)
SELECT '2026-2', DATE '2026-08-01', DATE '2026-12-15'
WHERE NOT EXISTS (
    SELECT 1 FROM periodo_academico WHERE nombre = '2026-2'
);
