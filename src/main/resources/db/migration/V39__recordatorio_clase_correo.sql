-- Marca de envio del correo de clase para no repetirlo en cada barrido del worker.
-- No se borran filas: el estado permite reintentar un envio fallido.
CREATE TABLE recordatorio_clase_correo (
 id INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 franja_id INTEGER NOT NULL REFERENCES franja_academica(id) ON DELETE CASCADE,
 fecha_clase DATE NOT NULL,
 destinatario_id INTEGER NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
 estado VARCHAR(20) NOT NULL DEFAULT 'ENVIANDO'
  CHECK (estado IN ('ENVIANDO', 'ENVIADO', 'FALLIDO')),
 intentos INTEGER NOT NULL DEFAULT 1,
 error VARCHAR(120),
 actualizado_en TIMESTAMP NOT NULL DEFAULT localtimestamp,
 UNIQUE (franja_id, fecha_clase, destinatario_id)
);
CREATE INDEX idx_recordatorio_clase_correo_destinatario
 ON recordatorio_clase_correo(destinatario_id);
