package com.valley.ubicate.service;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.valley.ubicate.dto.CambioPuntualAulaDtos.CambioAulaCorreoEvent;
import com.valley.ubicate.dto.CambioPuntualAulaDtos.CambioResponse;

import lombok.extern.slf4j.Slf4j;

/**
 * Confirmación de cambio/cancelación de salón al correo institucional del
 * docente. Se ejecuta después del commit: un fallo de SMTP nunca revierte el
 * cambio, solo queda registrado para reenviarlo a mano.
 */
@Slf4j
@Component
public class CambioPuntualAulaCorreoService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private final CorreoTransport transporte;
    private final String frontendUrl;
    private final com.valley.ubicate.repository.UsuarioRepository usuarioRepository;

    public CambioPuntualAulaCorreoService(CorreoTransport transporte,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl,
            com.valley.ubicate.repository.UsuarioRepository usuarioRepository) {
        this.transporte = transporte;
        this.frontendUrl = frontendUrl;
        this.usuarioRepository = usuarioRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void confirmar(CambioAulaCorreoEvent evento) {
        try {
            // lady vidal - omite correo de cambio puntual si el docente desactivo notificaciones por correo
            if (!puedeRecibirCorreoNoTransaccional(evento.correoDocente())) {
                log.info("Correo de {} de salón omitido por preferencia del usuario {}. docente={}, franja={}, fecha={}",
                        evento.cambio().tipoEvento(), ocultar(evento.correoDocente()),
                        evento.correoDocente(), evento.cambio().franjaId(),
                        evento.cambio().fechaClase());
                return;
            }
            transporte.enviar(mensaje(evento));
            log.info("Correo de {} de salón enviado a {}. docente={}, franja={}, fecha={}",
                    evento.cambio().tipoEvento(), ocultar(evento.correoDocente()),
                    evento.correoDocente(), evento.cambio().franjaId(),
                    evento.cambio().fechaClase());
        } catch (Exception e) {
            log.error("No se pudo enviar el correo de {} de salón. docente={}, franja={}, fecha={}, "
                            + "evento={}: {}",
                    evento.cambio().tipoEvento(), evento.correoDocente(),
                    evento.cambio().franjaId(), evento.cambio().fechaClase(),
                    evento.cambio().eventoId(), e.getMessage(), e);
        }
    }

    private CorreoMensaje mensaje(CambioAulaCorreoEvent evento) {
        CambioResponse cambio = evento.cambio();
        boolean esCambio = "CAMBIO".equals(cambio.tipoEvento());
        String asuntoBase = esCambio ? "Salón actualizado" : "Salón restaurado";
        String asunto = asuntoBase + ": " + nullSafe(cambio.asignatura()) + " · "
                + FECHA.format(cambio.fechaClase());
        String texto = "Hola " + nombre(evento) + ",\n\n"
                + (esCambio
                        ? "El salón de tu clase fue actualizado."
                        : "Tu clase volvió a su salón habitual.")
                + "\n\nAsignatura: " + nullSafe(cambio.asignatura())
                + "\nFecha: " + FECHA.format(cambio.fechaClase())
                + "\nHorario: " + HORA.format(cambio.horaInicio()) + " - "
                + HORA.format(cambio.horaFin())
                + "\nSalón habitual: " + nullSafe(cambio.salonHabitual())
                + "\nSalón para esa fecha: " + nullSafe(cambio.salonEfectivo())
                + "\n\nEste cambio aplica únicamente a esa fecha; la siguiente "
                + "ocurrencia conserva el salón habitual.\n";
        Map<String, String> detalle = new LinkedHashMap<>();
        detalle.put("Asignatura", nullSafe(cambio.asignatura()));
        detalle.put("Fecha", FECHA.format(cambio.fechaClase()));
        detalle.put("Horario", HORA.format(cambio.horaInicio()) + " - "
                + HORA.format(cambio.horaFin()));
        detalle.put("Salón habitual", nullSafe(cambio.salonHabitual()));
        detalle.put("Salón para esa fecha", nullSafe(cambio.salonEfectivo()));
        String html = CorreoUbicatePlantilla.builder(asuntoBase)
                .saludo(nombre(evento).isBlank() ? "Hola," : "Hola " + nombre(evento) + ",")
                .introduccion(esCambio
                        ? "El salón de tu clase fue actualizado para la fecha indicada."
                        : "Tu clase volvió a su salón habitual.")
                .detalle("Datos del cambio:", "Información de la clase",
                        esCambio ? "Actualizado" : "Restaurado", detalle)
                .nota("Vigencia", "El cambio aplica únicamente a esa fecha; la siguiente "
                        + "ocurrencia conserva el salón habitual.")
                .boton("Ver mi horario", frontendUrl)
                .render();
        return CorreoUbicatePlantilla.mensaje(evento.correoDocente(), asunto, texto, html);
    }

    private static String nombre(CambioAulaCorreoEvent evento) {
        return evento.nombreDocente() == null ? "" : evento.nombreDocente().trim();
    }

    private static String nullSafe(String valor) {
        return valor == null ? "-" : valor;
    }

    private static String ocultar(String correo) {
        if (correo == null || !correo.contains("@")) {
            return "sin-correo";
        }
        int arroba = correo.indexOf('@');
        return correo.charAt(0) + "***" + correo.substring(arroba);
    }

    // lady vidal - consulta la preferencia del docente para correos no transaccionales
    private boolean puedeRecibirCorreoNoTransaccional(String correo) {
        if (correo == null || correo.isBlank()) {
            return false;
        }
        return usuarioRepository.findByCorreoInstitucional(correo)
                .map(usuario -> !Boolean.FALSE.equals(usuario.getNotificacionesActivas()))
                .orElse(true);
    }
}
