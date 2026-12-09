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

    public ClaseRecordatorioCorreoService(CorreoTransport correoTransport,
            MatriculaRepository matriculas) {
        this.correoTransport = correoTransport;
        this.matriculas = matriculas;
    }

    public void enviarRecordatorio(Integer grupoId, String asignatura, String grupoCodigo,
            LocalDate fecha, LocalTime inicio, LocalTime fin, String salon) {
        if (grupoId == null || asignatura == null || fecha == null || inicio == null) {
            return;
        }

        Map<String, String> destinatarios = new LinkedHashMap<>();
        for (Usuario estudiante : matriculas.findEstudiantesPorGrupo(grupoId)) {
            if (estudiante == null || Boolean.FALSE.equals(estudiante.getNotificacionesActivas())) {
                continue;
            }
            String correo = estudiante.getCorreoInstitucional();
            if (correo != null && !correo.isBlank()) {
                String clave = correo.trim().toLowerCase(Locale.ROOT);
                String nombre = estudiante.getNombre() == null ? "" : estudiante.getNombre().trim();
                destinatarios.putIfAbsent(clave, nombre);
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

        for (Map.Entry<String, String> destinatarioEntry : destinatarios.entrySet()) {
            String destinatario = destinatarioEntry.getKey();
            try {
                String nombre = destinatarioEntry.getValue().isBlank()
                        ? "estudiante" : destinatarioEntry.getValue();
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
                log.info("Correo de clase próxima enviado a {} para el grupo {}", ocultar(destinatario), grupoId);
            } catch (Exception e) {
                log.warn("No se pudo enviar el correo de clase próxima a {} para el grupo {}: {}",
                        ocultar(destinatario), grupoId, e.getClass().getSimpleName());
            }
        }
    }

    private static String ocultar(String correo) {
        if (correo == null || !correo.contains("@")) {
            return "sin-correo";
        }
        int arroba = correo.indexOf('@');
        return correo.charAt(0) + "***" + correo.substring(arroba);
    }
}
