-- V24__matricula_unica_estudiante_grupo.sql
-- @esteban moreno
-- Un estudiante no puede seguir dos veces el mismo grupo: la pareja
-- (estudiante_id, grupo_id) pasa a ser unica en matricula.
-- Cambio aditivo: no se borran ni renombran columnas ni indices existentes.
-- Si ya hubiera duplicados, el bloque los reporta y aborta; resolverlos
-- explícitamente antes de dejar esta restricción activa.

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM matricula
        GROUP BY estudiante_id, grupo_id
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'matricula tiene filas duplicadas (estudiante_id, grupo_id); resolver los duplicados antes de aplicar la restriccion unica';
    END IF;
END $$;

ALTER TABLE matricula
    ADD CONSTRAINT uq_matricula_estudiante_grupo UNIQUE (estudiante_id, grupo_id);
