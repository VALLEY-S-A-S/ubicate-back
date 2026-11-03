-- @juan david - datos academicos minimos para el perfil del estudiante

INSERT INTO programa (nombre)
SELECT 'Ingeniería de Sistemas'
WHERE NOT EXISTS (
    SELECT 1 FROM programa WHERE nombre = 'Ingeniería de Sistemas'
);

INSERT INTO periodo_academico (nombre, fecha_inicio, fecha_fin)
SELECT '2026-1', DATE '2026-01-01', DATE '2026-06-30'
WHERE NOT EXISTS (
    SELECT 1 FROM periodo_academico WHERE nombre = '2026-1'
);

INSERT INTO asignatura (codigo, nombre)
SELECT 'IS-101', 'Introducción a la Ingeniería de Sistemas'
WHERE NOT EXISTS (
    SELECT 1 FROM asignatura WHERE codigo = 'IS-101'
);

INSERT INTO grupo (programa_id, asignatura_id, periodo_id, docente_id, codigo)
SELECT p.id, a.id, pe.id, u.id, 'GRP-IS-2026-1'
FROM programa p
JOIN asignatura a ON a.codigo = 'IS-101'
JOIN periodo_academico pe ON pe.nombre = '2026-1'
JOIN usuario u ON u.correo_institucional = 'admin@correounivalle.edu.co'
WHERE p.nombre = 'Ingeniería de Sistemas'
  AND NOT EXISTS (
      SELECT 1 FROM grupo g WHERE g.codigo = 'GRP-IS-2026-1'
  );

INSERT INTO matricula (grupo_id, estudiante_id)
SELECT g.id, u.id
FROM grupo g
JOIN usuario u ON u.correo_institucional = 'estudiante@correounivalle.edu.co'
WHERE g.codigo = 'GRP-IS-2026-1'
  AND NOT EXISTS (
      SELECT 1 FROM matricula m
      WHERE m.grupo_id = g.id AND m.estudiante_id = u.id
  );

UPDATE usuario
SET codigo_institucional = '202312345'
WHERE correo_institucional = 'estudiante@correounivalle.edu.co'
  AND (codigo_institucional IS NULL OR codigo_institucional = '');

UPDATE usuario
SET codigo_institucional = 'ADMIN-001'
WHERE correo_institucional = 'admin@correounivalle.edu.co'
  AND (codigo_institucional IS NULL OR codigo_institucional = '');
