-- lady vidal - preferencia de notificaciones por correo para el usuario
-- Se reutiliza notificaciones_activas para controlar correos no transaccionales de seguridad.
ALTER TABLE usuario
    ALTER COLUMN notificaciones_activas SET DEFAULT TRUE;

UPDATE usuario
SET notificaciones_activas = TRUE
WHERE notificaciones_activas IS NULL;
