-- HU-25: cambio puntual de salón por ocurrencia de clase.
--
-- Orden obligatorio:
--   (a) agregar columnas
--   (b) rellenar franja_id, fecha_clase y espacio_habitual_id de las filas existentes
--   (c) agregar FKs, CHECKs e índice
--
-- Los CHECK están guardados por franja_id IS NULL para que las filas legado
-- (las que solo apuntan a una ocupación) no rompan la restricción.
-- No se borra ni se recrea la tabla: se conservan id, relaciones y filas previas.

-- (a) columnas ---------------------------------------------------------------

ALTER TABLE franja_academica
    ADD COLUMN activa BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE cambio_puntual_aula
    ALTER COLUMN ocupacion_id DROP NOT NULL,
    ADD COLUMN franja_id INTEGER,
    ADD COLUMN fecha_clase DATE,
    ADD COLUMN tipo_evento VARCHAR(20) NOT NULL DEFAULT 'CAMBIO',
    ADD COLUMN espacio_habitual_id INTEGER;

-- (b) relleno de filas existentes --------------------------------------------
-- Solo las ocupaciones ligadas a una franja aportan contexto de clase: para
-- ellas se copia la franja y la fecha de la clase. Las demás conservan
-- franja_id y fecha_clase en NULL y siguen leyéndose como registro legado.
-- espacio_habitual_id se completa con la asignación vigente de esa fecha y,
-- si no la hay, con el espacio anterior ya registrado en la fila.
UPDATE cambio_puntual_aula c
SET franja_id = o.franja_id,
    fecha_clase = CASE WHEN o.franja_id IS NOT NULL THEN o.inicio::date END,
    espacio_habitual_id = COALESCE(
        (
            SELECT a.espacio_id
            FROM asignacion_espacio a
            WHERE a.franja_id = o.franja_id
              AND a.vigente_desde <= o.inicio::date
              AND a.vigente_hasta >= o.inicio::date
            ORDER BY a.id
            LIMIT 1
        ),
        c.espacio_anterior_id)
FROM ocupacion_espacio o
WHERE c.ocupacion_id = o.id;

-- (c) FKs, CHECKs e índice ---------------------------------------------------

ALTER TABLE cambio_puntual_aula
    ADD CONSTRAINT fk_cambio_puntual_franja
        FOREIGN KEY (franja_id) REFERENCES franja_academica(id),
    ADD CONSTRAINT fk_cambio_puntual_espacio_habitual
        FOREIGN KEY (espacio_habitual_id) REFERENCES espacio(id);

ALTER TABLE cambio_puntual_aula
    ADD CONSTRAINT ck_cambio_puntual_tipo
        CHECK (franja_id IS NULL OR tipo_evento IN ('CAMBIO', 'CANCELACION')),
    ADD CONSTRAINT ck_cambio_puntual_fecha_requerida
        CHECK (franja_id IS NULL OR fecha_clase IS NOT NULL),
    ADD CONSTRAINT ck_cambio_puntual_franja_sin_fecha
        CHECK (fecha_clase IS NULL OR franja_id IS NOT NULL),
    ADD CONSTRAINT ck_cambio_puntual_habitual
        CHECK (franja_id IS NULL OR espacio_habitual_id IS NOT NULL),
    ADD CONSTRAINT ck_cambio_puntual_contexto
        CHECK (ocupacion_id IS NOT NULL OR franja_id IS NOT NULL);

CREATE INDEX idx_cambio_puntual_franja_fecha_id
    ON cambio_puntual_aula(franja_id, fecha_clase, id DESC);
