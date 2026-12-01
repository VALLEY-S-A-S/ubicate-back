ALTER TABLE token_verificacion
    DROP CONSTRAINT ck_token_proposito;

ALTER TABLE token_verificacion
    ADD CONSTRAINT ck_token_proposito
    CHECK (proposito IN ('VERIFICACION_CORREO', 'ACTIVACION_CUENTA', 'RECUPERACION_CONTRASENA'));
