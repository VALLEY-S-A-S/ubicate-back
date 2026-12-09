package com.valley.ubicate.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

// @juan david - reserva el envio del correo por franja, fecha y estudiante.
// El indice unico de la tabla evita que dos barridos del worker repitan el correo.
@Repository
public class RecordatorioClaseCorreoRepository {

    private final JdbcTemplate jdbc;

    public RecordatorioClaseCorreoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean reclamar(Integer franjaId, LocalDate fecha, Integer destinatarioId) {
        if (franjaId == null || fecha == null || destinatarioId == null) {
            return false;
        }
        List<Integer> ids = jdbc.query("""
                INSERT INTO recordatorio_clase_correo(franja_id, fecha_clase, destinatario_id)
                VALUES (?, ?, ?)
                ON CONFLICT (franja_id, fecha_clase, destinatario_id) DO UPDATE
                SET estado='ENVIANDO',
                    intentos=recordatorio_clase_correo.intentos + 1,
                    error=NULL,
                    actualizado_en=localtimestamp
                WHERE recordatorio_clase_correo.estado='FALLIDO'
                   OR (recordatorio_clase_correo.estado='ENVIANDO'
                       AND recordatorio_clase_correo.actualizado_en < localtimestamp - interval '5 minutes')
                RETURNING id
                """, (rs, rowNum) -> rs.getInt("id"), franjaId, fecha, destinatarioId);
        return !ids.isEmpty();
    }

    public void marcarEnviado(Integer franjaId, LocalDate fecha, Integer destinatarioId) {
        actualizarEstado(franjaId, fecha, destinatarioId, "ENVIADO", null);
    }

    public void marcarFallido(Integer franjaId, LocalDate fecha, Integer destinatarioId, String error) {
        actualizarEstado(franjaId, fecha, destinatarioId, "FALLIDO", error);
    }

    private void actualizarEstado(Integer franjaId, LocalDate fecha, Integer destinatarioId,
            String estado, String error) {
        if (franjaId == null || fecha == null || destinatarioId == null) {
            return;
        }
        jdbc.update("""
                UPDATE recordatorio_clase_correo
                SET estado=?, error=?, actualizado_en=localtimestamp
                WHERE franja_id=? AND fecha_clase=? AND destinatario_id=? AND estado='ENVIANDO'
                """, estado, error, franjaId, fecha, destinatarioId);
    }
}
