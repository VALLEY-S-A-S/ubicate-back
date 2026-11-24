-- Unicidad de piso por bloque
ALTER TABLE piso
    ADD CONSTRAINT uq_piso_bloque_numero UNIQUE (bloque_id, numero);

-- Unicidad de codigo de espacio por sede
ALTER TABLE espacio
    ADD CONSTRAINT uq_espacio_sede_codigo UNIQUE (sede_id, codigo);

-- Estado por defecto para inserciones que no lo envien
ALTER TABLE espacio
    ALTER COLUMN estado SET DEFAULT 'DISPONIBLE';

UPDATE espacio
SET estado = 'DISPONIBLE'
WHERE estado IS NULL;

-- Catalogo inicial de tipos de espacio
INSERT INTO tipo_espacio (nombre) VALUES
    ('Salón'),
    ('Sala de sistemas'),
    ('Laboratorio'),
    ('Cancha'),
    ('Gimnasio')
ON CONFLICT (nombre) DO NOTHING;
