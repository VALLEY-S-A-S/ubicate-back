"""Push SQL verified on isolated PostgreSQL without network or real credentials."""
import re
import unittest
from test_b1_migration import B1MigrationTest, MIGRATIONS, ROOT
PUSH=ROOT/'src/main/java/com/valley/ubicate/push'
class PushMigrationTest(B1MigrationTest):
 def setUp(self):
  super().setUp();self.user('admin@correounivalle.edu.co')
  for path in sorted(MIGRATIONS.glob('V*__*.sql'),key=lambda p:int(p.name.split('__')[0][1:])):
   if int(path.name.split('__')[0][1:])>=13:self.execute('BEGIN;\n'+path.read_text(encoding="utf-8-sig")+'\nCOMMIT;')
  self.execute("""
   INSERT INTO dispositivo_push(instalacion_id,usuario_id,token,token_version,vinculo_id,expira_en)
   SELECT '00000000-0000-0000-0000-000000000001',id,'fcm-test',token_version,
   '00000000-0000-0000-0000-000000000002',now()+interval '1 day' FROM usuario;
   INSERT INTO tipo_espacio(nombre) VALUES ('Push test');
   INSERT INTO espacio(sede_id,tipo_espacio_id,codigo,nombre)
   SELECT s.id,t.id,'PUSH','Push test' FROM sede s CROSS JOIN tipo_espacio t WHERE s.nombre='Palmira' AND t.nombre='Push test';
   INSERT INTO reserva(solicitante_id,espacio_id,inicio,fin,estado,creada_en)
   SELECT u.id,e.id,(now() AT TIME ZONE 'America/Bogota')+interval '5 minutes',
   (now() AT TIME ZONE 'America/Bogota')+interval '1 hour','CONFIRMADA',localtimestamp
   FROM usuario u CROSS JOIN espacio e WHERE e.codigo='PUSH';
   INSERT INTO notificacion_reserva(reserva_id,destinatario_id,tipo_evento,creada_en)
   SELECT id,solicitante_id,'RECORDATORIO',localtimestamp FROM reserva;
  """)
 def enqueue(self):
  sql=re.findall(r'jdbc.update\("""(.*?)"""',(PUSH/'PushQueue.java').read_text(),re.S)[1]
  self.execute(sql.replace('?', '(SELECT id FROM reserva)',1).replace('?',"'RECORDATORIO'",1)+';')
 def test_queue_deduplicates_and_respects_revocation(self):
  self.enqueue();self.enqueue();self.assert_sql('(SELECT count(*)=1 FROM envio_push)')
  sql=re.findall(r'jdbc.queryForList\("""(.*?)"""',(PUSH/'PushWorker.java').read_text(),re.S)[1].replace('?', '(SELECT id FROM envio_push)',1)
  self.assert_sql(f'(SELECT count(*)=1 FROM ({sql}) dispatch)')
  self.execute('UPDATE usuario SET token_version=token_version+1;')
  self.assert_sql(f'(SELECT count(*)=0 FROM ({sql}) dispatch)')
 def test_report_dispatch_checks_role_and_read_state(self):
  self.execute("""
   INSERT INTO reporte(espacio_id,tipo_anomalia_id,reportado_por,descripcion,estado,creado_en)
   SELECT e.id,a.id,u.id,'Prueba','PENDIENTE',localtimestamp FROM espacio e CROSS JOIN tipo_anomalia a CROSS JOIN usuario u
   WHERE e.codigo='PUSH' AND a.id=(SELECT min(id) FROM tipo_anomalia);
   INSERT INTO notificacion_reporte(reporte_id,destinatario_id,creada_en) SELECT r.id,u.id,localtimestamp FROM reporte r CROSS JOIN usuario u;
  """)
  sql=re.findall(r'jdbc.update\("""(.*?)"""',(PUSH/'PushQueue.java').read_text(),re.S)[0].replace('?', '(SELECT id FROM notificacion_reporte)',1)
  self.execute(sql+';')
  dispatch=re.findall(r'jdbc.queryForList\("""(.*?)"""',(PUSH/'PushWorker.java').read_text(),re.S)[1].replace('?', '(SELECT id FROM envio_push)',1)
  self.assert_sql(f'(SELECT count(*)=1 FROM ({dispatch}) dispatch)')
  self.execute('UPDATE notificacion_reporte SET leida_en=localtimestamp;')
  self.assert_sql(f'(SELECT count(*)=0 FROM ({dispatch}) dispatch)')
 def test_completed_report_is_dispatched_only_to_its_creator(self):
  self.execute("""
   INSERT INTO reporte(espacio_id,tipo_anomalia_id,reportado_por,descripcion,estado,creado_en)
   SELECT e.id,a.id,u.id,'Prueba','COMPLETADO',localtimestamp FROM espacio e CROSS JOIN tipo_anomalia a CROSS JOIN usuario u
   WHERE e.codigo='PUSH' AND a.id=(SELECT min(id) FROM tipo_anomalia);
  """)
  sql=re.findall(r'jdbc.update\("""(.*?)"""',(PUSH/'PushQueue.java').read_text(),re.S)[2].replace('?', '(SELECT id FROM reporte)',1)
  self.execute(sql+';');self.execute(sql+';')
  self.assert_sql("(SELECT count(*)=1 FROM envio_push WHERE categoria='REPORTE_ESTADO' AND evento='COMPLETADO')")
  dispatch=re.findall(r'jdbc.queryForList\("""(.*?)"""',(PUSH/'PushWorker.java').read_text(),re.S)[1].replace('?', '(SELECT id FROM envio_push)',1)
  self.assert_sql(f'(SELECT count(*)=1 FROM ({dispatch}) dispatch)')
  self.user('otro@correounivalle.edu.co')
  self.execute("UPDATE reporte SET reportado_por=(SELECT id FROM usuario WHERE correo_institucional='otro@correounivalle.edu.co');")
  self.assert_sql(f'(SELECT count(*)=0 FROM ({dispatch}) dispatch)')
 def test_preferences_and_expired_binding(self):
  self.execute('UPDATE usuario SET notificaciones_activas=false;');self.enqueue();self.assert_sql('(SELECT count(*)=0 FROM envio_push)')
  self.execute("UPDATE usuario SET notificaciones_activas=true; UPDATE dispositivo_push SET expira_en=now()-interval '1 second';")
  self.enqueue();self.assert_sql('(SELECT count(*)=0 FROM envio_push)')
 def test_rollback_and_unlink(self):
  self.enqueue();self.execute('BEGIN; DELETE FROM dispositivo_push; ROLLBACK;');self.assert_sql('(SELECT count(*)=1 FROM envio_push)')
  self.execute('DELETE FROM dispositivo_push;');self.assert_sql('(SELECT count(*)=0 FROM envio_push)')
def load_tests(loader,tests,pattern):
 return unittest.TestSuite(PushMigrationTest(name) for name in ('test_queue_deduplicates_and_respects_revocation','test_preferences_and_expired_binding','test_rollback_and_unlink','test_report_dispatch_checks_role_and_read_state','test_completed_report_is_dispatched_only_to_its_creator'))
