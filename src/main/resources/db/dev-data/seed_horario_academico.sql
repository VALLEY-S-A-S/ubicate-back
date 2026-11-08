-- seed_horario_academico.sql
-- Datos de ejemplo SOLO para el perfil de desarrollo. No es una migracion de
-- Flyway: lo carga DevDataSeeder cuando la app arranca con --spring.profiles.active=dev.
-- Reutiliza la sede Palmira, los espacios de V7 y el periodo 2026-2 de V11.
-- Script idempotente: no duplica usuarios, asignaturas, grupos, franjas ni
-- asignaciones si se ejecuta sobre una base que ya tiene estos datos.

-- ============================================================
-- 1. Docentes de ejemplo
-- ============================================================
-- La contrasenia de ejemplo es "password" (hash BCrypt de la documentacion
-- de Spring Security). Solo sirve para desarrollo local.
INSERT INTO usuario (
    rol_id,
    sede_id,
    nombre,
    correo_institucional,
    codigo_institucional,
    documento_identidad,
    idioma_preferido,
    tema_preferido,
    contrasenia_hash,
    estado_usuario,
    token_version,
    notificaciones_activas
)
SELECT
    (SELECT id FROM rol WHERE nombre = 'DOCENTE'),
    (SELECT id FROM sede WHERE nombre = 'Palmira'),
    v.nombre,
    v.correo,
    v.codigo,
    v.documento,
    'es',
    'claro',
    '$2a$10$dXJ3SW6G7P50lGmMkkmwe.20cQQubK3.HZWzG3YB1tlRy.fqvM/BG',
    'VERIFICADO',
    0,
    TRUE
FROM (VALUES
    ('Andrea Valle',      'andrea.valle@correounivalle.edu.co',     'DOC-001', '1000000001'),
    ('Adriana Lucena',    'adriana.lucena@correounivalle.edu.co',   'DOC-002', '1000000002'),
    ('Sandra Katherine',  'sandra.katherine@correounivalle.edu.co', 'DOC-003', '1000000003'),
    ('Omar Flores',       'omar.flores@correounivalle.edu.co',      'DOC-004', '1000000004'),
    ('Wilmer Ortega',     'wilmer.ortega@correounivalle.edu.co',    'DOC-005', '1000000005'),
    ('Jhon Edwin',        'jhon.edwin@correounivalle.edu.co',       'DOC-006', '1000000006')
) AS v(nombre, correo, codigo, documento)
ON CONFLICT (correo_institucional) DO NOTHING;

-- ============================================================
-- 2. Asignaturas de ejemplo
-- ============================================================
INSERT INTO asignatura (codigo, nombre) VALUES
    ('IS-201',  'Programación Orientada a Objetos'),
    ('IS-202',  'Docencia de Informática'),
    ('MAT-101', 'Álgebra Lineal'),
    ('MAT-201', 'Cálculo Integral'),
    ('IS-301',  'Fundamentos de Redes'),
    ('IS-302',  'Redes de Datos')
ON CONFLICT (codigo) DO NOTHING;

-- ============================================================
-- 3. Grupos academicos del periodo 2026-2
-- ============================================================
INSERT INTO grupo (programa_id, asignatura_id, periodo_id, docente_id, codigo)
SELECT
    p.id,
    a.id,
    pe.id,
    u.id,
    v.codigo
FROM (VALUES
    ('GRP-POO-2026-2',    'IS-201',  'andrea.valle@correounivalle.edu.co'),
    ('GRP-DOCINF-2026-2', 'IS-202',  'adriana.lucena@correounivalle.edu.co'),
    ('GRP-ALG-2026-2',    'MAT-101', 'sandra.katherine@correounivalle.edu.co'),
    ('GRP-CALC-2026-2',   'MAT-201', 'omar.flores@correounivalle.edu.co'),
    ('GRP-REDES-2026-2',  'IS-302',  'wilmer.ortega@correounivalle.edu.co'),
    ('GRP-FREDES-2026-2', 'IS-301',  'jhon.edwin@correounivalle.edu.co')
) AS v(codigo, asignatura_codigo, docente_correo)
JOIN programa p ON p.nombre = 'Ingeniería de Sistemas'
JOIN periodo_academico pe ON pe.nombre = '2026-2'
JOIN asignatura a ON a.codigo = v.asignatura_codigo
JOIN usuario u ON u.correo_institucional = v.docente_correo
WHERE NOT EXISTS (
    SELECT 1 FROM grupo g WHERE g.codigo = v.codigo
);

-- ============================================================
-- 4. Franjas horarias semanales de cada grupo
--    dia_semana: 1=Lunes ... 6=Sabado (igual que DayOfWeek en Java)
-- ============================================================
INSERT INTO franja_academica (grupo_id, dia_semana, hora_inicio, hora_fin)
SELECT
    g.id,
    v.dia_semana,
    v.hora_inicio::time,
    v.hora_fin::time
FROM (VALUES
    -- Programacion Orientada a Objetos (Andrea Valle)
    ('GRP-POO-2026-2',    1, '07:00', '09:00'),
    ('GRP-POO-2026-2',    3, '07:00', '09:00'),
    ('GRP-POO-2026-2',    5, '07:00', '09:00'),
    -- Docencia de Informatica (Adriana Lucena)
    ('GRP-DOCINF-2026-2', 1, '09:00', '11:00'),
    ('GRP-DOCINF-2026-2', 3, '09:00', '11:00'),
    -- Algebra Lineal (Sandra Katherine)
    ('GRP-ALG-2026-2',    2, '10:00', '12:00'),
    ('GRP-ALG-2026-2',    4, '10:00', '12:00'),
    -- Calculo Integral (Omar Flores)
    ('GRP-CALC-2026-2',   2, '07:00', '09:00'),
    ('GRP-CALC-2026-2',   4, '07:00', '09:00'),
    -- Redes de Datos (Wilmer Ortega)
    ('GRP-REDES-2026-2',  3, '14:00', '16:00'),
    ('GRP-REDES-2026-2',  5, '14:00', '16:00'),
    -- Fundamentos de Redes (Jhon Edwin)
    ('GRP-FREDES-2026-2', 1, '14:00', '16:00'),
    ('GRP-FREDES-2026-2', 3, '16:00', '18:00'),
    -- Franjas adicionales SIN asignacion de espacio para probar el panel de
    -- pendientes del modulo de asignaciones.
    ('GRP-POO-2026-2',    2, '14:00', '16:00'),
    ('GRP-DOCINF-2026-2', 4, '14:00', '16:00'),
    ('GRP-ALG-2026-2',    5, '07:00', '09:00'),
    ('GRP-CALC-2026-2',   6, '09:00', '11:00')
) AS v(grupo_codigo, dia_semana, hora_inicio, hora_fin)
JOIN grupo g ON g.codigo = v.grupo_codigo
WHERE NOT EXISTS (
    SELECT 1 FROM franja_academica f
    WHERE f.grupo_id = g.id
      AND f.dia_semana = v.dia_semana
      AND f.hora_inicio = v.hora_inicio::time
      AND f.hora_fin = v.hora_fin::time
);

-- ============================================================
-- 5. Asignacion de cada franja a un espacio de la sede Palmira
-- ============================================================
INSERT INTO asignacion_espacio (
    franja_id,
    espacio_id,
    asignado_por,
    vigente_desde,
    vigente_hasta
)
SELECT
    f.id,
    e.id,
    asignador.id,
    DATE '2026-08-01',
    DATE '2026-12-15'
FROM (VALUES
    ('GRP-POO-2026-2',    1, '07:00', '09:00', 'AULA-102'),
    ('GRP-POO-2026-2',    3, '07:00', '09:00', 'AULA-102'),
    ('GRP-POO-2026-2',    5, '07:00', '09:00', 'SALA-110'),
    ('GRP-DOCINF-2026-2', 1, '09:00', '11:00', 'AULA-201'),
    ('GRP-DOCINF-2026-2', 3, '09:00', '11:00', 'AULA-201'),
    ('GRP-ALG-2026-2',    2, '10:00', '12:00', '301'),
    ('GRP-ALG-2026-2',    4, '10:00', '12:00', '301'),
    ('GRP-CALC-2026-2',   2, '07:00', '09:00', '302'),
    ('GRP-CALC-2026-2',   4, '07:00', '09:00', '302'),
    ('GRP-REDES-2026-2',  3, '14:00', '16:00', 'SALA-110'),
    ('GRP-REDES-2026-2',  5, '14:00', '16:00', 'SALA-110'),
    ('GRP-FREDES-2026-2', 1, '14:00', '16:00', 'LAB-105'),
    ('GRP-FREDES-2026-2', 3, '16:00', '18:00', 'LAB-105')
) AS v(grupo_codigo, dia_semana, hora_inicio, hora_fin, espacio_codigo)
JOIN grupo g ON g.codigo = v.grupo_codigo
JOIN franja_academica f ON f.grupo_id = g.id
    AND f.dia_semana = v.dia_semana
    AND f.hora_inicio = v.hora_inicio::time
    AND f.hora_fin = v.hora_fin::time
JOIN espacio e ON e.codigo = v.espacio_codigo
    AND e.sede_id = (SELECT id FROM sede WHERE nombre = 'Palmira')
JOIN usuario asignador
    ON asignador.correo_institucional = 'andrea.valle@correounivalle.edu.co'
WHERE NOT EXISTS (
    SELECT 1 FROM asignacion_espacio a
    WHERE a.franja_id = f.id
      AND a.espacio_id = e.id
      AND a.vigente_desde = DATE '2026-08-01'
      AND a.vigente_hasta = DATE '2026-12-15'
);
