package com.valley.ubicate.service;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import com.valley.ubicate.repository.ReservaRepository;
@Service
public class RecordatorioPreparacionService {
 private final JdbcTemplate jdbc;
 private final ReservaRepository reservas;
 private final ReservaCorreoService correos;
 private final NotificacionReservaService notificaciones;
 public RecordatorioPreparacionService(JdbcTemplate jdbc,ReservaRepository reservas,ReservaCorreoService correos,NotificacionReservaService notificaciones) {
  this.jdbc=jdbc;this.reservas=reservas;this.correos=correos;this.notificaciones=notificaciones;
 }
 @Transactional
 public ReservaCorreoService.ReservaCorreo preparar(int id,LocalDateTime ahora) {
  jdbc.queryForList("SELECT id FROM reserva WHERE id=? FOR UPDATE",id);
  var r=reservas.findById(id).orElse(null);
  if(r==null || !"CONFIRMADA".equals(r.getEstado()) || r.getRecordatorioEnviadoEn()!=null || r.getLiberadaEn()!=null || !r.getInicio().isAfter(ahora) || r.getInicio().isAfter(ahora.plusMinutes(10)))return null;
  var datos=correos.datosDe(r);
  notificaciones.crearParaSolicitante(id,NotificacionReservaService.RECORDATORIO);
  r.setRecordatorioEnviadoEn(ahora);reservas.saveAndFlush(r);
  return datos;
 }
}
