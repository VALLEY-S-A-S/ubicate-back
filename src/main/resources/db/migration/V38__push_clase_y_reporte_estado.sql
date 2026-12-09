-- Push de reporte completado (al creador) y de clase próxima.
ALTER TABLE envio_push DROP CONSTRAINT envio_push_categoria_check;
ALTER TABLE envio_push ADD CONSTRAINT envio_push_categoria_check
 CHECK (categoria IN ('REPORTE','RESERVA','REPORTE_ESTADO','CLASE'));

-- Un recordatorio por sesión y destinatario; su id es el notificacion_id del push.
CREATE TABLE recordatorio_clase (
 id INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 franja_id INTEGER NOT NULL REFERENCES franja_academica(id) ON DELETE CASCADE,
 fecha_clase DATE NOT NULL,
 destinatario_id INTEGER NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
 creada_en TIMESTAMP NOT NULL DEFAULT localtimestamp,
 UNIQUE(franja_id, fecha_clase, destinatario_id)
);
CREATE INDEX idx_recordatorio_clase_destinatario ON recordatorio_clase(destinatario_id);
