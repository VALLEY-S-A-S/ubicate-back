ALTER TABLE bloque
    ADD COLUMN nombre_normalizado VARCHAR(100),
    ADD COLUMN pisos INTEGER NOT NULL DEFAULT 1,
    ADD COLUMN created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;

UPDATE bloque
SET nombre_normalizado = lower(regexp_replace(btrim(nombre), '\s+', ' ', 'g'));

ALTER TABLE bloque
    ALTER COLUMN nombre_normalizado SET NOT NULL,
    ALTER COLUMN pisos DROP DEFAULT;

ALTER TABLE bloque
    ADD CONSTRAINT uq_bloque_sede_nombre_normalizado UNIQUE (sede_id, nombre_normalizado);
