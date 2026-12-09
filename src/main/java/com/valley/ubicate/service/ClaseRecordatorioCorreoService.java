package com.valley.ubicate.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.MatriculaRepository;
import com.valley.ubicate.repository.RecordatorioClaseCorreoRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Envia el recordatorio de clase a los estudiantes que siguen el grupo en
 * "favoritos". El seguimiento se guarda en matricula y se usa como sustituto
 * de la matricula academica real.
 */
@Slf4j
@Service
public class ClaseRecordatorioCorreoService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private final CorreoTransport correoTransport;
    private final MatriculaRepository matriculas;
    private final RecordatorioClaseCorreoRepository envios;

    public ClaseRecordatorioCorreoService(CorreoTransport correoTransport,
            MatriculaRepository matriculas, RecordatorioClaseCorreoRepository envios) {
        this.correoTransport = correoTransport;
        this.matriculas = matriculas;
        this.envios = envios;
    }

    public void enviarRecordatorio(Integer franjaId, Integer grupoId, String asignatura, String grupoCodigo,
            LocalDate fecha, LocalTime inicio, LocalTime fin, String salon) {
        if (franjaId == null || grupoId == null || asignatura == null || fecha == null || inicio == null) {
            return;
        }

        Map<String, Usuario> destinatarios = new LinkedHashMap<>();
        for (Usuario estudiante : matriculas.findEstudiantesPorGrupo(grupoId)) {
            if (estudiante == null || estudiante.getId() == null
                    || Boolean.FALSE.equals(estudiante.getNotificacionesActivas())) {
                continue;
            }
            String correo = estudiante.getCorreoInstitucional();
            if (correo != null && !correo.isBlank()) {
                String clave = correo.trim().toLowerCase(Locale.ROOT);
                destinatarios.putIfAbsent(clave, estudiante);
            }
        }
        if (destinatarios.isEmpty()) {
            return;
        }

        String horario = HORA.format(inicio) + (fin == null ? "" : " - " + HORA.format(fin));
        String salonSeguro = salon == null || salon.isBlank() ? "Salón por confirmar" : salon;
        String asunto = "Clase próxima: " + asignatura + " · " + HORA.format(inicio);

        Map<String, String> detalle = new LinkedHashMap<>();
        detalle.put("Asignatura", asignatura);
        if (grupoCodigo != null && !grupoCodigo.isBlank()) {
            detalle.put("Grupo", grupoCodigo);
        }
        detalle.put("Fecha", FECHA.format(fecha));
        detalle.put("Horario", horario);
        detalle.put("Salón", salonSeguro);

        for (Map.Entry<String, Usuario> destinatarioEntry : destinatarios.entrySet()) {
            String destinatario = destinatarioEntry.getKey();
            Usuario estudiante = destinatarioEntry.getValue();
            if (!envios.reclamar(franjaId, fecha, estudiante.getId())) {
                continue;
            }
            try {
                String nombre = estudiante.getNombre() == null || estudiante.getNombre().isBlank()
                        ? "estudiante" : estudiante.getNombre().trim();
                String texto = "Hola " + nombre + ",\n\n"
                        + "Tu clase de " + asignatura + " comienza en 15 minutos.\n\n"
                        + "Asignatura: " + asignatura + "\n"
                        + (grupoCodigo == null || grupoCodigo.isBlank() ? "" : "Grupo: " + grupoCodigo + "\n")
                        + "Fecha: " + FECHA.format(fecha) + "\n"
                        + "Horario: " + horario + "\n"
                        + "Salón: " + salonSeguro + "\n\n"
                        + "Recibes este aviso porque sigues esta asignatura en Ubícate.\n"
                        + "Ingresa a Ubícate para consultar tu horario.\n";
                String html = CorreoUbicatePlantilla.builder("Clase próxima")
                        .saludo("Hola " + nombre + ",")
                        .introduccion("Tu clase de " + asignatura + " comienza en 15 minutos.")
                        .detalle("Estos son los datos de la clase:", "Información de la clase",
                                "Próxima", detalle)
                        .nota("¿Qué sigue?", "Ingresa a la app Ubícate para verificar la información "
                                + "de tu horario. Recibes este aviso porque sigues esta asignatura.")
                        .render();
                correoTransport.enviar(CorreoUbicatePlantilla.mensaje(destinatario, asunto, texto, html));
                try {
                    envios.marcarEnviado(franjaId, fecha, estudiante.getId());
                } catch (Exception e) {
                    log.warn("No se pudo marcar el correo de clase como enviado para el grupo {}: {}",
                            grupoId, e.getClass().getSimpleName());
                }
                log.info("Correo de clase próxima enviado a {} para el grupo {}", ocultar(destinatario), grupoId);
            } catch (Exception e) {
                envios.marcarFallido(franjaId, fecha, estudiante.getId(), errorSeguro(e));
                log.warn("No se pudo enviar el correo de clase próxima a {} para el grupo {}: {}",
                        ocultar(destinatario), grupoId, e.getClass().getSimpleName());
            }
        }
    }

    private static String errorSeguro(Exception e) {
        String nombre = e.getClass().getSimpleName();
        return nombre.length() <= 120 ? nombre : nombre.substring(0, 120);
    }

    private static String ocultar(String correo) {
        if (correo == null || !correo.contains("@")) {
            return "sin-correo";
        }
        int arroba = correo.indexOf('@');
        return correo.charAt(0) + "***" + correo.substring(arroba);
    }
}
