-- ============================================================
-- Ubícate · Reportes de demostración (sede Palmira)
-- ------------------------------------------------------------
-- REQUISITOS (en este orden):
--   1) BD con los seeds de Flyway (espacios V7, catálogo V14) y V35 aplicada.
--      Si reseteaste dev, usa "flyway clean + migrate" (no un TRUNCATE a secas).
--   2) Al menos un usuario en la sede Palmira (tu admin basta).
--   3) Importa PRIMERO plantilla-unidades-ubicate.xlsx en Catálogo -> Unidades.
--
-- Diagnóstico opcional (córrelo suelto antes):
--   SELECT
--     (SELECT count(*) FROM usuario u JOIN sede s ON s.id=u.sede_id WHERE s.nombre='Palmira') AS usuarios_palmira,
--     (SELECT count(*) FROM unidad_elemento) AS unidades_total;
--
-- Es re-ejecutable y atómico. No usa bloques DO/$$ (compatible con DBeaver).
-- Si falta un usuario en Palmira, inserta 0 filas (no da error).
-- ============================================================

BEGIN;

-- Limpieza de reportes demo previos (idempotencia)
DELETE FROM evidencia_reporte
WHERE reporte_id IN (SELECT id FROM reporte WHERE descripcion LIKE '[DEMO]%');
DELETE FROM reporte WHERE descripcion LIKE '[DEMO]%';  -- notificacion_reporte cae en cascada

-- Inserción de reportes demo
-- cod_unidad = '' -> el admin asigna la unidad en el detalle (caso principal, opción D)
-- cod_unidad con código -> reporte ya con unidad asignada
INSERT INTO reporte (
  espacio_id, tipo_anomalia_id, reportado_por,
  descripcion, estado, creado_en, completado_en, completado_por,
  elemento_id, elemento_nombre, unidad_id
)
SELECT
  esp.id,
  ta.id,
  sol.solicitante_id,
  '[DEMO] ' || v.descripcion,
  v.estado,
  now() - make_interval(days => v.dias_atras),
  CASE WHEN v.estado = 'COMPLETADO' THEN now() - interval '6 hours' END,
  CASE WHEN v.estado = 'COMPLETADO' THEN comp.completador_id END,
  el.id,
  el.nombre,
  uni.id
FROM (VALUES
  ('SALA-110', 'Daño de insumos',   'Computador', '',             'PENDIENTE',  2, 'El computador de la fila 2 no enciende.'),
  ('LAB-105',  'Daño de insumos',   'Videobeam',  'LAB105-VB-01', 'PENDIENTE',  3, 'El videobeam proyecta con manchas en pantalla.'),
  ('301',      'Elemento faltante', 'Televisor',  '',             'PENDIENTE',  1, 'No está el televisor del salón.'),
  ('SALA-110', 'Falta de aseo',     '',           '',             'PENDIENTE',  1, 'La sala quedó sin aseo tras la última clase.'),
  ('LAB-105',  'Daño de insumos',   'Computador', 'LAB105-PC-02', 'COMPLETADO', 5, 'Computador con teclas dañadas; se atendió.'),
  ('301',      'Otro',              '',           '',             'PENDIENTE',  1, 'Solicito revisión general del salón.'),
  ('SALA-110', 'Daño de insumos',   'Teclado',    '',             'PENDIENTE',  4, 'Teclado con varias teclas que no responden.')
) AS v(cod_espacio, tipo, elemento, cod_unidad, estado, dias_atras, descripcion)
JOIN sede s            ON s.nombre = 'Palmira'
JOIN espacio esp       ON esp.sede_id = s.id AND esp.codigo = v.cod_espacio
JOIN tipo_anomalia ta  ON ta.nombre = v.tipo
JOIN LATERAL (
  SELECT u.id AS solicitante_id
  FROM usuario u JOIN sede s2 ON s2.id = u.sede_id
  WHERE s2.nombre = 'Palmira'
  ORDER BY (u.rol_id = (SELECT id FROM rol WHERE nombre = 'ESTUDIANTE')) DESC, u.id
  LIMIT 1
) sol ON true
LEFT JOIN LATERAL (
  SELECT u.id AS completador_id
  FROM usuario u JOIN sede s3 ON s3.id = u.sede_id
  WHERE s3.nombre = 'Palmira'
  ORDER BY (u.rol_id = (SELECT id FROM rol WHERE nombre = 'ADMIN')) DESC, u.id
  LIMIT 1
) comp ON true
LEFT JOIN elemento_catalogo el ON el.nombre = v.elemento    -- '' no empareja -> NULL
LEFT JOIN unidad_elemento uni  ON uni.codigo = v.cod_unidad; -- '' no empareja -> NULL

COMMIT;

-- Verificación de lo insertado
SELECT r.id,
       esp.codigo        AS espacio,
       ta.nombre         AS tipo_anomalia,
       r.estado,
       r.elemento_nombre AS elemento,
       u.codigo          AS unidad_asignada,
       r.creado_en
FROM reporte r
JOIN espacio esp          ON esp.id = r.espacio_id
JOIN tipo_anomalia ta     ON ta.id = r.tipo_anomalia_id
LEFT JOIN unidad_elemento u ON u.id = r.unidad_id
WHERE r.descripcion LIKE '[DEMO]%'
ORDER BY r.creado_en DESC;
