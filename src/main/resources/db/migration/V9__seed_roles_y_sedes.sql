-- Datos mínimos para autenticación y registro de usuarios.

INSERT INTO rol (nombre) VALUES
    ('ADMIN'),
    ('ESTUDIANTE'),
    ('DOCENTE')
ON CONFLICT (nombre) DO NOTHING;

INSERT INTO sede (nombre)
SELECT 'Cali'
WHERE NOT EXISTS (SELECT 1 FROM sede WHERE nombre = 'Cali');

INSERT INTO sede (nombre)
SELECT 'Palmira'
WHERE NOT EXISTS (SELECT 1 FROM sede WHERE nombre = 'Palmira');
