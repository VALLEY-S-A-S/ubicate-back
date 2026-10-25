ALTER TABLE usuario
    ADD COLUMN contrasenia_hash VARCHAR(255) NOT NULL,
    ADD COLUMN estado_usuario VARCHAR(30) NOT NULL;
    --@esteban moreno roa creado para versionar la adicion de lso estados y de las contrasnias