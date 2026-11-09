-- V20__carga_academica.sql
-- Prepara el esquema para recibir la importacion de la carga academica
-- (Excel de 15 columnas). Cambios aditivos: no se eliminan ni renombran
-- columnas existentes.

ALTER TABLE programa ADD COLUMN codigo VARCHAR(30);
-- el Excel solo trae el codigo del programa; el nombre lo rellena el seed
-- de programas. Se permite null hasta entonces.
ALTER TABLE programa ALTER COLUMN nombre DROP NOT NULL;

ALTER TABLE grupo ADD COLUMN cupo INTEGER;
ALTER TABLE grupo ADD COLUMN jornada VARCHAR(20);
ALTER TABLE grupo ADD COLUMN modalidad VARCHAR(20);
ALTER TABLE grupo ADD COLUMN semestre INTEGER
    CONSTRAINT ck_grupo_semestre CHECK (semestre BETWEEN 1 AND 20);
ALTER TABLE grupo ADD COLUMN requiere_sala_sistemas BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE franja_academica ADD COLUMN franja VARCHAR(10);
