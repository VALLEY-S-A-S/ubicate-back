-- V7__seed_espacios.sql
-- Datos iniciales del catalogo de espacios para la sede por defecto (Palmira).
-- Script idempotente: se puede ejecutar sobre una base ya poblada sin duplicar registros.

ALTER TABLE espacio
    ADD COLUMN IF NOT EXISTS capacidad INTEGER;

INSERT INTO sede (nombre)
SELECT 'Palmira'
WHERE NOT EXISTS (SELECT 1 FROM sede WHERE nombre = 'Palmira');

INSERT INTO tipo_espacio (nombre) VALUES
    ('Salón'),
    ('Sala de sistemas'),
    ('Laboratorio'),
    ('Cancha'),
    ('Gimnasio')
ON CONFLICT (nombre) DO NOTHING;

INSERT INTO bloque (sede_id, nombre, nombre_normalizado, pisos)
SELECT
    s.id,
    v.nombre,
    lower(regexp_replace(btrim(v.nombre), '\s+', ' ', 'g')),
    v.pisos
FROM sede s
CROSS JOIN (VALUES
    ('Bloque A', 2),
    ('Bloque B', 3),
    ('Bloque C', 2),
    ('Zona Deportiva', 1)
) AS v(nombre, pisos)
WHERE s.nombre = 'Palmira'
  AND NOT EXISTS (
      SELECT 1
      FROM bloque b
      WHERE b.sede_id = s.id
        AND b.nombre_normalizado = lower(regexp_replace(btrim(v.nombre), '\s+', ' ', 'g'))
  );

INSERT INTO piso (bloque_id, numero)
SELECT b.id, g.numero
FROM bloque b
JOIN sede s ON s.id = b.sede_id
CROSS JOIN LATERAL generate_series(1, b.pisos) AS g(numero)
WHERE s.nombre = 'Palmira'
ON CONFLICT (bloque_id, numero) DO NOTHING;

INSERT INTO espacio (sede_id, piso_id, tipo_espacio_id, codigo, nombre, estado, capacidad)
SELECT
    s.id,
    p.id,
    t.id,
    v.codigo,
    v.nombre,
    v.estado,
    v.capacidad
FROM sede s
CROSS JOIN (VALUES
    ('301', 'Salón 301', 'Salón', 'Bloque B', 3, 'DISPONIBLE', 30),
    ('302', 'Salón 302', 'Salón', 'Bloque B', 3, 'DISPONIBLE', 28),
    ('AULA-102', 'Aula 102', 'Salón', 'Bloque A', 1, 'DISPONIBLE', 35),
    ('AULA-201', 'Aula 201', 'Salón', 'Bloque B', 2, 'DISPONIBLE', 32),
    ('LAB-105', 'Laboratorio 105', 'Laboratorio', 'Bloque C', 1, 'DISPONIBLE', 20),
    ('LAB-204', 'Laboratorio 204', 'Laboratorio', 'Bloque C', 2, 'DISPONIBLE', 24),
    ('SALA-110', 'Sala 110', 'Sala de sistemas', 'Bloque A', 1, 'DISPONIBLE', 12),
    ('SALA-210', 'Sala 210', 'Sala de sistemas', 'Bloque A', 2, 'DESHABILITADO', 14),
    ('CANCHA-1', 'Cancha Múltiple', 'Cancha', 'Zona Deportiva', 1, 'DISPONIBLE', 20),
    ('GIMNASIO-1', 'Gimnasio', 'Gimnasio', 'Zona Deportiva', 1, 'DISPONIBLE', 25)
) AS v(codigo, nombre, tipo, bloque, piso, estado, capacidad)
JOIN tipo_espacio t ON t.nombre = v.tipo
JOIN bloque b ON b.sede_id = s.id AND b.nombre = v.bloque
JOIN piso p ON p.bloque_id = b.id AND p.numero = v.piso
WHERE s.nombre = 'Palmira'
ON CONFLICT (sede_id, codigo) DO NOTHING;

UPDATE espacio e
SET capacidad = v.capacidad
FROM (VALUES
    ('301', 30),
    ('302', 28),
    ('AULA-102', 35),
    ('AULA-201', 32),
    ('LAB-105', 20),
    ('LAB-204', 24),
    ('SALA-110', 12),
    ('SALA-210', 14),
    ('CANCHA-1', 20),
    ('GIMNASIO-1', 25)
) AS v(codigo, capacidad)
CROSS JOIN sede s
WHERE s.nombre = 'Palmira'
  AND e.sede_id = s.id
  AND e.codigo = v.codigo
  AND e.capacidad IS NULL;
