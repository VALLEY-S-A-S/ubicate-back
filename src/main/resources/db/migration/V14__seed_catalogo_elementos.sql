-- V14: catalogo de elementos de inventario + inventario variado por espacio (HU-14).

INSERT INTO categoria_elemento (nombre) VALUES
    ('Equipos'),
    ('Periféricos'),
    ('Audiovisual'),
    ('Accesorios'),
    ('Mobiliario'),
    ('Conectividad'),
    ('Deportivo')
ON CONFLICT (nombre) DO NOTHING;

INSERT INTO elemento_catalogo (categoria_id, nombre)
SELECT c.id, v.nombre
FROM (VALUES
    ('Equipos', 'Computador'),
    ('Equipos', 'Portátil'),
    ('Equipos', 'Impresora'),
    ('Periféricos', 'Teclado'),
    ('Periféricos', 'Mouse'),
    ('Periféricos', 'Audífonos'),
    ('Periféricos', 'Webcam'),
    ('Audiovisual', 'Videobeam'),
    ('Audiovisual', 'Televisor'),
    ('Audiovisual', 'Parlante'),
    ('Audiovisual', 'Micrófono'),
    ('Accesorios', 'Cable HDMI'),
    ('Accesorios', 'Cable VGA'),
    ('Accesorios', 'Control remoto'),
    ('Accesorios', 'Marcador'),
    ('Accesorios', 'Borrador'),
    ('Mobiliario', 'Silla'),
    ('Mobiliario', 'Mesa'),
    ('Mobiliario', 'Escritorio'),
    ('Mobiliario', 'Tablero'),
    ('Mobiliario', 'Estante'),
    ('Conectividad', 'Router'),
    ('Conectividad', 'Switch de red'),
    ('Conectividad', 'Punto de red'),
    ('Deportivo', 'Balón'),
    ('Deportivo', 'Red deportiva'),
    ('Deportivo', 'Colchoneta')
) AS v(categoria, nombre)
JOIN categoria_elemento c ON c.nombre = v.categoria
WHERE NOT EXISTS (
    SELECT 1 FROM elemento_catalogo e WHERE e.nombre = v.nombre
);

-- Inventario variado (sede Palmira): 301, LAB-105 y SALA-110 con 10; AULA-102 y LAB-204 con 5;
-- AULA-201 y CANCHA-1 con 2; 302, SALA-210 y GIMNASIO-1 sin elementos.
INSERT INTO inventario_espacio (espacio_id, elemento_id, cantidad)
SELECT e.id, el.id, v.cantidad
FROM (VALUES
    ('301', 'Computador', 1),
    ('301', 'Videobeam', 1),
    ('301', 'Televisor', 1),
    ('301', 'Teclado', 1),
    ('301', 'Mouse', 1),
    ('301', 'Silla', 40),
    ('301', 'Mesa', 1),
    ('301', 'Tablero', 2),
    ('301', 'Marcador', 10),
    ('301', 'Cable HDMI', 2),
    ('AULA-102', 'Videobeam', 1),
    ('AULA-102', 'Silla', 35),
    ('AULA-102', 'Mesa', 1),
    ('AULA-102', 'Tablero', 1),
    ('AULA-102', 'Marcador', 6),
    ('LAB-105', 'Computador', 20),
    ('LAB-105', 'Teclado', 20),
    ('LAB-105', 'Mouse', 20),
    ('LAB-105', 'Silla', 20),
    ('LAB-105', 'Mesa', 10),
    ('LAB-105', 'Videobeam', 1),
    ('LAB-105', 'Router', 1),
    ('LAB-105', 'Switch de red', 2),
    ('LAB-105', 'Punto de red', 20),
    ('LAB-105', 'Cable HDMI', 5),
    ('SALA-110', 'Computador', 25),
    ('SALA-110', 'Teclado', 25),
    ('SALA-110', 'Mouse', 25),
    ('SALA-110', 'Audífonos', 25),
    ('SALA-110', 'Webcam', 10),
    ('SALA-110', 'Silla', 25),
    ('SALA-110', 'Mesa', 13),
    ('SALA-110', 'Router', 1),
    ('SALA-110', 'Switch de red', 2),
    ('SALA-110', 'Videobeam', 1),
    ('AULA-201', 'Silla', 32),
    ('AULA-201', 'Tablero', 1),
    ('LAB-204', 'Computador', 24),
    ('LAB-204', 'Teclado', 24),
    ('LAB-204', 'Mouse', 24),
    ('LAB-204', 'Silla', 24),
    ('LAB-204', 'Mesa', 12),
    ('CANCHA-1', 'Balón', 10),
    ('CANCHA-1', 'Red deportiva', 2)
) AS v(codigo, elemento, cantidad)
JOIN sede s ON s.nombre = 'Palmira'
JOIN espacio e ON e.sede_id = s.id AND e.codigo = v.codigo
JOIN elemento_catalogo el ON el.nombre = v.elemento
WHERE NOT EXISTS (
    SELECT 1 FROM inventario_espacio ie WHERE ie.espacio_id = e.id AND ie.elemento_id = el.id
);
