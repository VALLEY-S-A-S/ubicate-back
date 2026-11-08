-- V15: gestión de catálogo (color/icono/activo en categoría, activo en elemento).

ALTER TABLE categoria_elemento
    ADD COLUMN IF NOT EXISTS color VARCHAR(20),
    ADD COLUMN IF NOT EXISTS icono VARCHAR(40),
    ADD COLUMN IF NOT EXISTS activo BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE elemento_catalogo
    ADD COLUMN IF NOT EXISTS activo BOOLEAN NOT NULL DEFAULT TRUE;

-- Color/icono por defecto de las categorías sembradas (igual a como se veían en el front).
UPDATE categoria_elemento SET color = v.color, icono = v.icono
FROM (VALUES
    ('Equipos', 'azul', 'monitor'),
    ('Periféricos', 'morado', 'teclado'),
    ('Audiovisual', 'ambar', 'video'),
    ('Accesorios', 'teal', 'cable'),
    ('Mobiliario', 'verde', 'silla'),
    ('Conectividad', 'indigo', 'red'),
    ('Deportivo', 'naranja', 'balon')
) AS v(nombre, color, icono)
WHERE categoria_elemento.nombre = v.nombre
  AND categoria_elemento.color IS NULL;
