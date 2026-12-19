-- Cuentas vigentes por periodo académico.
-- Al activar un periodo se desactivan las cuentas (excepto administradores)
-- y la importación institucional reactiva las que aparecen en el Excel.
-- activo es independiente de estado_usuario: una cuenta suspendida por
-- sanción sigue siendo SUSPENDIDA aunque su activo cambie.
ALTER TABLE usuario ADD COLUMN activo BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE usuario ADD COLUMN desactivado_en TIMESTAMP;
ALTER TABLE usuario ADD COLUMN motivo_desactivacion VARCHAR(40);
CREATE INDEX idx_usuario_activo ON usuario(activo);

-- Resultado de cada fila importada: NUEVO, REACTIVADO, ACTUALIZADO o
-- SUSPENDIDO. Se persiste para que el detalle de un lote antiguo no cambie
-- cuando la cuenta se vuelva a importar en otro periodo.
ALTER TABLE importacion_usuario_fila ADD COLUMN resultado VARCHAR(20);

-- Un usuario puede volver a importarse en periodos posteriores: el vínculo
-- fila-usuario ya no es único, la unicidad queda por lote y número de fila.
ALTER TABLE importacion_usuario_fila
    DROP CONSTRAINT IF EXISTS importacion_usuario_fila_usuario_id_key;

-- Trazabilidad del periodo al que pertenece cada lote importado.
ALTER TABLE importacion_usuario
    ADD COLUMN periodo_academico_id INTEGER REFERENCES periodo_academico(id);
CREATE INDEX idx_importacion_usuario_periodo
    ON importacion_usuario(periodo_academico_id);

-- Índices para las consultas agregadas del historial.
CREATE INDEX IF NOT EXISTS idx_reserva_inicio ON reserva(inicio);
CREATE INDEX IF NOT EXISTS idx_reserva_creada_en ON reserva(creada_en);
CREATE INDEX IF NOT EXISTS idx_reporte_creado_en ON reporte(creado_en);
