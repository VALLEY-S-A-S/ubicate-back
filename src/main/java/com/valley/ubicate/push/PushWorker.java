package com.valley.ubicate.push;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;


import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@ConditionalOnProperty(name="app.push.enabled",havingValue="true")
public class PushWorker {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final PushTransport transport;
    public PushWorker(JdbcTemplate jdbc,PlatformTransactionManager manager,PushTransport transport) {
        this.jdbc=jdbc;this.tx=new TransactionTemplate(manager);this.transport=transport;
    }
    @Scheduled(fixedDelay=5000,initialDelay=5000)
    public void procesar() {
        for(int i=0;i<100;i++) {
            Map<String,Object> tarea=tx.execute(status -> {
                var rows=jdbc.queryForList("""
                    SELECT * FROM envio_push WHERE ((estado='PENDIENTE' AND siguiente_en<=now())
                    OR (estado='ENVIANDO' AND bloqueado_hasta<=now())) ORDER BY id FOR UPDATE SKIP LOCKED LIMIT 1
                    """);
                if(rows.isEmpty()) return null;
                var row=rows.get(0);
                if(((Number)row.get("intentos")).intValue()>=3) {
                    jdbc.update("UPDATE envio_push SET estado='FALLIDO' WHERE id=?",row.get("id"));return row;
                }
                jdbc.update("UPDATE envio_push SET estado='ENVIANDO',intentos=intentos+1,bloqueado_hasta=now()+interval '2 minutes',intento_id=? WHERE id=?",UUID.randomUUID(),row.get("id"));
                return jdbc.queryForMap("SELECT * FROM envio_push WHERE id=?",row.get("id"));
            });
            if(tarea==null) return;
            if("FALLIDO".equals(tarea.get("estado"))) continue;
            var id=tarea.get("id");var intento=tarea.get("intento_id");
            var destinos=jdbc.queryForList("""
                SELECT d.token, GREATEST(0,EXTRACT(EPOCH FROM(e.expira_en-now())))::bigint ttl FROM envio_push e
                JOIN dispositivo_push d ON d.instalacion_id=e.instalacion_id AND d.vinculo_id=e.vinculo_id
                JOIN usuario u ON u.id=d.usuario_id
                WHERE e.id=? AND d.activo AND d.expira_en>now() AND e.expira_en>now()
                AND u.token_version=d.token_version AND u.estado_usuario='VERIFICADO' AND NOT u.requiere_definir_contrasenia
                AND u.notificaciones_activas AND u.id=e.usuario_id
                AND ((e.categoria='REPORTE' AND EXISTS(SELECT 1 FROM notificacion_reporte n JOIN reporte r ON r.id=n.reporte_id
                    JOIN espacio x ON x.id=r.espacio_id JOIN rol ON rol.id=u.rol_id
                    WHERE n.id=e.notificacion_id AND n.destinatario_id=u.id AND n.leida_en IS NULL
                    AND r.estado='PENDIENTE' AND x.sede_id=u.sede_id AND rol.nombre IN ('ADMIN','ADMINISTRADOR','LOGISTICA')))
                OR (e.categoria='RESERVA' AND EXISTS(SELECT 1 FROM notificacion_reserva n JOIN reserva r ON r.id=n.reserva_id
                    JOIN rol ON rol.id=u.rol_id WHERE n.id=e.notificacion_id AND n.destinatario_id=u.id AND r.solicitante_id=u.id AND n.leida_en IS NULL
                    AND rol.nombre IN ('ADMIN','ADMINISTRADOR','LOGISTICA','ESTUDIANTE','DOCENTE','TECNICO','PERSONAL')
                    AND (e.evento NOT IN ('CREACION','RECORDATORIO') OR (r.estado='CONFIRMADA' AND r.inicio>(now() AT TIME ZONE 'America/Bogota')))))
                OR (e.categoria='REPORTE_ESTADO' AND EXISTS(SELECT 1 FROM reporte r
                    WHERE r.id=e.recurso_id AND r.reportado_por=u.id AND r.estado='COMPLETADO'))
                OR (e.categoria='CLASE' AND EXISTS(SELECT 1 FROM recordatorio_clase rc JOIN franja_academica f ON f.id=rc.franja_id
                    WHERE rc.id=e.notificacion_id AND rc.destinatario_id=u.id AND f.activa
                    AND rc.fecha_clase+f.hora_inicio>(now() AT TIME ZONE 'America/Bogota'))))
                """,id);
            if(destinos.isEmpty()) { completar(id,intento,"CANCELADO",null);continue; }
            var datos=new HashMap<String,String>();
            for(String key:List.of("categoria","evento","titulo","cuerpo")) datos.put(key,tarea.get(key).toString());
            datos.put("version","1");datos.put("usuarioId",tarea.get("usuario_id").toString());datos.put("notificacionId",tarea.get("notificacion_id").toString());
            datos.put("recursoId",tarea.get("recurso_id").toString());datos.put("vinculoId",tarea.get("vinculo_id").toString());
            datos.put("expiraEn",((java.sql.Timestamp)tarea.get("expira_en")).toInstant().toString());
            try { transport.enviar(destinos.get(0).get("token").toString(),datos,((Number)destinos.get(0).get("ttl")).longValue());completar(id,intento,"ENVIADO",null); }
            catch(Exception ex) {
                String code=ex instanceof PushDeliveryException f ? f.code():"TRANSPORT_ERROR";
                boolean temporal=List.of("UNAVAILABLE","INTERNAL","QUOTA_EXCEEDED","TRANSPORT_ERROR").contains(code);
                if("UNREGISTERED".equals(code)) jdbc.update("UPDATE dispositivo_push SET activo=false WHERE instalacion_id=? AND vinculo_id=?",tarea.get("instalacion_id"),tarea.get("vinculo_id"));
                completar(id,intento,temporal&&((Number)tarea.get("intentos")).intValue()<3?"PENDIENTE":"FALLIDO",code);
                if(ex instanceof PushDeliveryException f && f.retryAfterSeconds()>0)
                    jdbc.update("UPDATE envio_push SET siguiente_en=GREATEST(siguiente_en,now()+ (? * interval '1 second')) WHERE id=? AND intento_id=? AND estado='PENDIENTE'",f.retryAfterSeconds(),id,intento);
                log.warn("Push tarea {}: {}",id,code);
            }
        }
    }
    private void completar(Object id,Object intento,String estado,String error) {
        jdbc.update("UPDATE envio_push SET estado=?,error=?,siguiente_en=now()+CASE WHEN intentos=1 THEN interval '1 minute' ELSE interval '5 minutes' END,bloqueado_hasta=NULL WHERE id=? AND intento_id=? AND estado='ENVIANDO'",estado,error,id,intento);
    }
}
