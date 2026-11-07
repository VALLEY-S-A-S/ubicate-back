-- Ejecutar con psql -X -v ON_ERROR_STOP=1 antes de desplegar B1 sobre V12.
-- Solo lectura: no cambia cuentas, roles, tokens ni migraciones.
BEGIN TRANSACTION READ ONLY;

SELECT estado_usuario, count(*) AS usuarios
FROM usuario GROUP BY estado_usuario ORDER BY estado_usuario;

DO $$
BEGIN
    IF EXISTS (
        SELECT lower(btrim(correo_institucional)) FROM usuario
        GROUP BY lower(btrim(correo_institucional)) HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'B1: hay correos duplicados al normalizarlos. Resolver las colisiones antes de migrar.';
    END IF;
    IF EXISTS (SELECT 1 FROM usuario) AND NOT EXISTS (
        SELECT 1 FROM usuario u JOIN rol r ON r.id = u.rol_id
        WHERE r.nombre IN ('ADMIN', 'ADMINISTRADOR')
          AND u.estado_usuario = 'VERIFICADO'
    ) THEN
        RAISE EXCEPTION 'B1: la instalación existente requiere un administrador verificado. Revisar las cuentas antes de migrar.';
    END IF;
END
$$;

ROLLBACK;
