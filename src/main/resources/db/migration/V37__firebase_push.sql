CREATE TABLE dispositivo_push (
 instalacion_id UUID PRIMARY KEY, usuario_id INTEGER NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
 token TEXT NOT NULL UNIQUE, token_version INTEGER NOT NULL, vinculo_id UUID NOT NULL UNIQUE,
 expira_en TIMESTAMPTZ NOT NULL, actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(), activo BOOLEAN NOT NULL DEFAULT true
);
CREATE INDEX idx_push_usuario ON dispositivo_push(usuario_id);
CREATE TABLE envio_push (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 instalacion_id UUID NOT NULL REFERENCES dispositivo_push(instalacion_id) ON DELETE CASCADE,
 vinculo_id UUID NOT NULL, usuario_id INTEGER NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
 categoria VARCHAR(20) NOT NULL CHECK(categoria IN ('REPORTE','RESERVA')), evento VARCHAR(30) NOT NULL,
 notificacion_id INTEGER NOT NULL, recurso_id INTEGER NOT NULL, titulo TEXT NOT NULL, cuerpo TEXT NOT NULL,
 expira_en TIMESTAMPTZ NOT NULL, estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE'
 CHECK(estado IN ('PENDIENTE','ENVIANDO','ENVIADO','CANCELADO','FALLIDO')),
 intentos INTEGER NOT NULL DEFAULT 0, siguiente_en TIMESTAMPTZ NOT NULL DEFAULT now(),
 bloqueado_hasta TIMESTAMPTZ, intento_id UUID, error VARCHAR(80),
 UNIQUE(categoria,notificacion_id,vinculo_id)
);
CREATE INDEX idx_envio_push_pendiente ON envio_push(estado,siguiente_en,bloqueado_hasta);
