-- V23__grupo_numero_grupo.sql
-- Conserva el numero oficial de grupo (columna GR del Excel de programacion).
-- Dos grupos de la misma asignatura se distinguen por este numero (p.ej. 50 y 51).
-- Cambio aditivo: no se eliminan ni renombran columnas existentes.

ALTER TABLE grupo ADD COLUMN numero_grupo VARCHAR(10);
