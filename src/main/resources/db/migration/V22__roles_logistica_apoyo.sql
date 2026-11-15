-- HU-15: homologa los roles operativos sin eliminar datos ni modificar el esquema.
-- Logistica (Servicios Generales) reemplaza el identificador OPERARIO; TECNICO
-- queda como rol legado para los casos que requieren revision manual.

INSERT INTO rol (nombre) VALUES ('LOGISTICA')
ON CONFLICT (nombre) DO NOTHING;

-- OPERARIO agrupaba OPS y Auxiliar de Servicios Generales. Los cargos de apoyo
-- pasan a PERSONAL y el resto de OPERARIO se convierte en LOGISTICA.
UPDATE usuario u
SET rol_id = (SELECT id FROM rol WHERE nombre = 'PERSONAL')
WHERE u.rol_id = (SELECT id FROM rol WHERE nombre = 'OPERARIO')
  AND upper(btrim(coalesce(u.cargo, ''))) IN (
      'OPS',
      'TECNICO',
      'PROFESIONAL',
      'AUXILIAR ADMINISTRATIVA',
      'AUXILIAR ADMINISTRATIVO',
      'AUXILIAR DE SERVICIOS DE SALUD'
  );

UPDATE usuario u
SET rol_id = (SELECT id FROM rol WHERE nombre = 'LOGISTICA')
WHERE u.rol_id = (SELECT id FROM rol WHERE nombre = 'OPERARIO');

-- V17 convirtio los antiguos LOGISTICA en TECNICO. Se corrigen por cargo.
UPDATE usuario u
SET rol_id = (SELECT id FROM rol WHERE nombre = 'LOGISTICA')
WHERE u.rol_id = (SELECT id FROM rol WHERE nombre = 'TECNICO')
  AND upper(btrim(coalesce(u.cargo, ''))) = 'AUXILIAR DE SERVICIOS GENERALES';

UPDATE usuario u
SET rol_id = (SELECT id FROM rol WHERE nombre = 'PERSONAL')
WHERE u.rol_id = (SELECT id FROM rol WHERE nombre = 'TECNICO')
  AND upper(btrim(coalesce(u.cargo, ''))) IN (
      'OPS',
      'TECNICO',
      'PROFESIONAL',
      'AUXILIAR ADMINISTRATIVA',
      'AUXILIAR ADMINISTRATIVO',
      'AUXILIAR DE SERVICIOS DE SALUD'
  );

-- Los TECNICO con cargo nulo o desconocido se conservan para revision manual:
-- SELECT u.id, u.correo_institucional, u.cargo
-- FROM usuario u JOIN rol r ON r.id = u.rol_id
-- WHERE r.nombre = 'TECNICO';
