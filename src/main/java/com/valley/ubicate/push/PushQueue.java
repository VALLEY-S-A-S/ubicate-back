package com.valley.ubicate.push;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
@Service
public class PushQueue {
 private final JdbcTemplate jdbc; private final boolean enabled;
 public PushQueue(JdbcTemplate jdbc,@Value("${app.push.enabled:false}") boolean enabled) {this.jdbc=jdbc;this.enabled=enabled;}
 @Transactional
 public void reporte(int id) {
  if(!enabled)return;
  jdbc.update("""
   INSERT INTO envio_push(instalacion_id,vinculo_id,usuario_id,categoria,evento,notificacion_id,recurso_id,titulo,cuerpo,expira_en)
   SELECT d.instalacion_id,d.vinculo_id,d.usuario_id,'REPORTE','CREACION',n.id,n.reporte_id,'Nuevo reporte',
   a.nombre || ' · ' || e.nombre,now()+interval '24 hours'
   FROM notificacion_reporte n JOIN reporte r ON r.id=n.reporte_id JOIN espacio e ON e.id=r.espacio_id
   JOIN tipo_anomalia a ON a.id=r.tipo_anomalia_id JOIN dispositivo_push d ON d.usuario_id=n.destinatario_id
   JOIN usuario u ON u.id=d.usuario_id WHERE n.id=? AND d.activo AND d.expira_en>now()
   AND u.notificaciones_activas AND d.token_version=u.token_version ON CONFLICT DO NOTHING
   """,id);
 }
 @Transactional
 public void reserva(int reservaId,String evento) {
  if(!enabled)return;
  jdbc.update("""
   INSERT INTO envio_push(instalacion_id,vinculo_id,usuario_id,categoria,evento,notificacion_id,recurso_id,titulo,cuerpo,expira_en)
   SELECT d.instalacion_id,d.vinculo_id,d.usuario_id,'RESERVA',n.tipo_evento,n.id,n.reserva_id,
   CASE n.tipo_evento WHEN 'CREACION' THEN 'Reserva confirmada' WHEN 'CANCELACION' THEN 'Reserva cancelada'
   WHEN 'LIBERACION' THEN 'Reserva liberada' ELSE 'Tu reserva está por comenzar' END,
   e.nombre || ' · ' || to_char(r.inicio,'DD/MM/YYYY HH24:MI') || '–' || to_char(r.fin,'HH24:MI'),
   CASE WHEN n.tipo_evento IN ('CREACION','RECORDATORIO') THEN LEAST(now()+interval '24 hours',r.inicio AT TIME ZONE 'America/Bogota') ELSE now()+interval '24 hours' END
   FROM notificacion_reserva n JOIN reserva r ON r.id=n.reserva_id JOIN espacio e ON e.id=r.espacio_id
   JOIN dispositivo_push d ON d.usuario_id=n.destinatario_id JOIN usuario u ON u.id=d.usuario_id
   WHERE n.destinatario_id=r.solicitante_id AND n.reserva_id=? AND n.tipo_evento=? AND d.activo AND d.expira_en>now()
   AND u.notificaciones_activas AND d.token_version=u.token_version ON CONFLICT DO NOTHING
   """,reservaId,evento);
 }
 // Un reporte solo se completa una vez: su id sirve de notificacion_id.
 @Transactional
 public void reporteEstado(int reporteId) {
  if(!enabled)return;
  jdbc.update("""
   INSERT INTO envio_push(instalacion_id,vinculo_id,usuario_id,categoria,evento,notificacion_id,recurso_id,titulo,cuerpo,expira_en)
   SELECT d.instalacion_id,d.vinculo_id,d.usuario_id,'REPORTE_ESTADO','COMPLETADO',r.id,r.id,'Tu reporte fue completado',
   a.nombre || ' · ' || e.nombre,now()+interval '24 hours'
   FROM reporte r JOIN espacio e ON e.id=r.espacio_id JOIN tipo_anomalia a ON a.id=r.tipo_anomalia_id
   JOIN dispositivo_push d ON d.usuario_id=r.reportado_por JOIN usuario u ON u.id=d.usuario_id
   WHERE r.id=? AND r.estado='COMPLETADO' AND d.activo AND d.expira_en>now()
   AND u.notificaciones_activas AND d.token_version=u.token_version ON CONFLICT DO NOTHING
   """,reporteId);
 }
}
