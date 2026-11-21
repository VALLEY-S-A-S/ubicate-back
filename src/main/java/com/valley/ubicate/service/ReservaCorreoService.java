package com.valley.ubicate.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ReservaCorreoService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private final CorreoTransport correoTransport;
    private final UsuarioRepository usuarioRepository;
    private final Set<String> rolesNotificacion;
    private final List<String> correosNotificacion;
    private final String frontendUrl;

    public ReservaCorreoService(CorreoTransport correoTransport,
            UsuarioRepository usuarioRepository,
            @Value("${app.reservas.roles-notificacion:ADMIN,ADMINISTRADOR,LOGISTICA}") String roles,
            @Value("${app.reservas.correos-notificacion:}") String correos,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.correoTransport = correoTransport;
        this.usuarioRepository = usuarioRepository;
        this.rolesNotificacion = parsearRoles(roles);
        this.correosNotificacion = parsearCorreos(correos);
        this.frontendUrl = frontendUrl;
    }

    public ReservaCorreo datosDe(Reserva reserva) {
        return new ReservaCorreo(
                reserva.getId(),
                reserva.getSolicitante().getId(),
                reserva.getEspacio().getId(),
                reserva.getEspacio().getSede() == null ? null : reserva.getEspacio().getSede().getId(),
                reserva.getEspacio().getNombre(),
                nombreBloque(reserva),
                piso(reserva),
                reserva.getSolicitante().getNombre(),
                reserva.getSolicitante().getCorreoInstitucional(),
                reserva.getInicio(),
                reserva.getFin(),
                reserva.getDescripcionEvento());
    }

    public void programarConfirmacion(Reserva reserva) {
        ReservaCorreo datos = datosDe(reserva);
        // Igual que en reportes, resolvemos los destinatarios dentro de la
        // transaccion. Asi el callback posterior al commit solo envia el
        // correo y no depende del EntityManager ya cerrado.
        Set<String> personales = destinatariosPersonales(datos);
        Set<String> operativos = destinatariosOperativosSeguros(datos);
        programar(datos, () -> enviarConfirmacion(datos, personales, operativos));
    }

    public void programarRecordatorio(Reserva reserva) {
        programar(reserva, this::enviarRecordatorio);
    }

    public void enviarConfirmacion(ReservaCorreo datos) {
        enviarConfirmacion(datos, destinatariosPersonales(datos), destinatariosOperativosSeguros(datos));
    }

    private void enviarConfirmacion(ReservaCorreo datos, Set<String> personales,
            Set<String> operativos) {
        enviarConfirmacionPersonal(datos, personales);
        enviarConfirmacionOperativa(datos, operativos);
    }

    private void enviarConfirmacionPersonal(ReservaCorreo datos, Set<String> destinatarios) {
        enviarConfirmacion(datos, destinatarios,
                "Reserva confirmada",
                "Tu reserva quedó confirmada.",
                saludo(datos),
                "Si necesitas cancelar la reserva, hazlo desde Ubícate Univalle antes de la fecha programada.");
    }

    private void enviarConfirmacionOperativa(ReservaCorreo datos, Set<String> destinatarios) {
        String espacio = datos.espacioNombre() == null ? "el espacio" : datos.espacioNombre();
        enviarConfirmacion(datos, destinatarios,
                "Nueva reserva registrada",
                "Se registró una nueva reserva para " + espacio + ".",
                "Hola,",
                "Ten presente esta reserva para la preparación y apertura del espacio.");
    }

    private void enviarConfirmacion(ReservaCorreo datos, Set<String> destinatarios,
            String asuntoBase, String introduccion, String saludo, String nota) {
        if (destinatarios.isEmpty()) {
            return;
        }
        String asunto = asuntoBase + ": " + datos.espacioNombre() + " · " + FECHA.format(datos.inicio());
        String texto = construirTexto(datos, introduccion);
        String html = ReservaConfirmacionCorreoPlantilla.documento(asuntoBase, saludo, introduccion,
                detalleReserva(datos), nota, frontendUrl);
        for (String destinatario : destinatarios) {
            try {
                correoTransport.enviar(new CorreoMensaje(destinatario, asunto, texto, html, true,
                        ReservaConfirmacionCorreoPlantilla.LOGO_RECURSO,
                        ReservaConfirmacionCorreoPlantilla.LOGO_CONTENT_ID));
            } catch (Exception e) {
                log.warn("Fallo al enviar correo de reserva {} a {}: {}", datos.reservaId(),
                        destinatario, e.getClass().getSimpleName());
            }
        }
    }

    private String saludo(ReservaCorreo datos) {
        String nombre = datos.solicitanteNombre();
        return nombre == null || nombre.isBlank() ? "Hola," : "Hola " + nombre + ",";
    }

    private Map<String, String> detalleReserva(ReservaCorreo datos) {
        Map<String, String> detalle = new LinkedHashMap<>();
        detalle.put("Espacio", datos.espacioNombre());
        detalle.put("Ubicación", ubicacion(datos));
        detalle.put("Fecha", FECHA.format(datos.inicio()));
        detalle.put("Hora", HORA.format(datos.inicio()) + " - " + HORA.format(datos.fin()));
        detalle.put("Solicitante", datos.solicitanteNombre());
        detalle.put("Descripción", datos.descripcion() == null ? "Sin descripción" : datos.descripcion());
        return detalle;
    }

    public void enviarRecordatorio(ReservaCorreo datos) {
        enviarPersonal(datos);
        enviarOperativo(datos);
    }

    private void enviarPersonal(ReservaCorreo datos) {
        Set<String> destinatarios = new LinkedHashSet<>();
        agregarCorreo(destinatarios, datos.solicitanteCorreo());
        enviar(datos, destinatarios, "Recordatorio de reserva", "Tu reserva comienza en 10 minutos.");
    }

    private void enviarOperativo(ReservaCorreo datos) {
        String espacio = datos.espacioNombre() == null ? "el espacio" : datos.espacioNombre();
        enviar(datos, destinatariosOperativos(datos), "Apertura de espacio en 10 minutos",
                "La reserva de " + espacio + " comienza en 10 minutos. Prepara la apertura del espacio.");
    }

    private void programar(Reserva reserva, java.util.function.Consumer<ReservaCorreo> envio) {
        ReservaCorreo datos = datosDe(reserva);
        programar(datos, () -> envio.accept(datos));
    }

    private void programar(ReservaCorreo datos, Runnable envio) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    envio.run();
                }
            });
        } else {
            envio.run();
        }
    }

    private void enviar(ReservaCorreo datos, Set<String> destinatarios, String asuntoBase, String introduccion) {
        if (destinatarios.isEmpty()) {
            return;
        }
        String asunto = asuntoBase + ": " + datos.espacioNombre() + " · " + FECHA.format(datos.inicio());
        String texto = construirTexto(datos, introduccion);
        String html = construirHtml(datos, asuntoBase, introduccion);
        for (String destinatario : destinatarios) {
            try {
                correoTransport.enviar(new CorreoMensaje(destinatario, asunto, texto, html, true));
            } catch (Exception e) {
                log.warn("Fallo al enviar correo de reserva {} a {}: {}", datos.reservaId(),
                        destinatario, e.getClass().getSimpleName());
            }
        }
    }

    private Set<String> destinatariosPersonales(ReservaCorreo datos) {
        Set<String> destinatarios = new LinkedHashSet<>();
        agregarCorreo(destinatarios, datos.solicitanteCorreo());
        return destinatarios;
    }

    private Set<String> destinatariosOperativosSeguros(ReservaCorreo datos) {
        try {
            return destinatariosOperativos(datos);
        } catch (RuntimeException e) {
            log.warn("No se pudieron resolver los destinatarios operativos de la reserva {}: {}",
                    datos.reservaId(), e.getClass().getSimpleName());
            return Set.of();
        }
    }

    private Set<String> destinatariosOperativos(ReservaCorreo datos) {
        Set<String> destinatarios = new LinkedHashSet<>();
        correosNotificacion.forEach(correo -> agregarCorreo(destinatarios, correo));
        if (datos.sedeId() != null && !rolesNotificacion.isEmpty()) {
            List<Usuario> usuarios = usuarioRepository.findNotificables(
                    datos.sedeId(), rolesNotificacion, datos.solicitanteId());
            usuarios.stream().map(Usuario::getCorreoInstitucional)
                    .forEach(correo -> agregarCorreo(destinatarios, correo));
        }
        if (datos.solicitanteCorreo() != null) {
            destinatarios.remove(datos.solicitanteCorreo().trim().toLowerCase(Locale.ROOT));
        }
        return destinatarios;
    }

    private void agregarCorreo(Set<String> destinatarios, String correo) {
        if (correo != null && !correo.isBlank()) {
            destinatarios.add(correo.trim().toLowerCase(Locale.ROOT));
        }
    }

    private String construirTexto(ReservaCorreo datos, String introduccion) {
        return introduccion + "\n\n"
                + "Espacio: " + datos.espacioNombre() + "\n"
                + "Ubicación: " + ubicacion(datos) + "\n"
                + "Fecha: " + FECHA.format(datos.inicio()) + "\n"
                + "Hora: " + HORA.format(datos.inicio()) + " - " + HORA.format(datos.fin()) + "\n"
                + "Solicitante: " + datos.solicitanteNombre() + "\n"
                + "Descripción: " + (datos.descripcion() == null ? "Sin descripción" : datos.descripcion()) + "\n\n"
                + "Ubícate Univalle";
    }

    private String construirHtml(ReservaCorreo datos, String asuntoBase, String introduccion) {
        Map<String, String> detalle = new LinkedHashMap<>();
        detalle.put("Espacio", datos.espacioNombre());
        detalle.put("Ubicación", ubicacion(datos));
        detalle.put("Fecha", FECHA.format(datos.inicio()));
        detalle.put("Hora", HORA.format(datos.inicio()) + " - " + HORA.format(datos.fin()));
        detalle.put("Solicitante", datos.solicitanteNombre());
        detalle.put("Descripción", datos.descripcion() == null ? "Sin descripción" : datos.descripcion());
        String cuerpo = CorreoPlantilla.parrafo(introduccion)
                + CorreoPlantilla.tabla(detalle)
                + CorreoPlantilla.parrafo("Si necesitas cancelar la reserva, hazlo desde Ubícate Univalle antes de la fecha programada.");
        return CorreoPlantilla.documento(asuntoBase, cuerpo);
    }

    private String ubicacion(ReservaCorreo datos) {
        StringBuilder sb = new StringBuilder();
        if (datos.bloqueNombre() != null && !datos.bloqueNombre().isBlank()) {
            sb.append(datos.bloqueNombre());
        }
        if (datos.pisoNumero() != null) {
            if (!sb.isEmpty()) {
                sb.append(" · ");
            }
            sb.append("Piso ").append(datos.pisoNumero());
        }
        if (sb.isEmpty()) {
            sb.append("Sede principal");
        }
        return sb.toString();
    }

    private String nombreBloque(Reserva reserva) {
        return reserva.getEspacio().getPiso() == null || reserva.getEspacio().getPiso().getBloque() == null
                ? null
                : reserva.getEspacio().getPiso().getBloque().getNombre();
    }

    private Integer piso(Reserva reserva) {
        return reserva.getEspacio().getPiso() == null ? null : reserva.getEspacio().getPiso().getNumero();
    }

    private static Set<String> parsearRoles(String roles) {
        if (roles == null || roles.isBlank()) {
            return Set.of();
        }
        return java.util.Arrays.stream(roles.split(","))
                .map(String::trim)
                .filter(valor -> !valor.isEmpty())
                .map(valor -> valor.toUpperCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static List<String> parsearCorreos(String correos) {
        if (correos == null || correos.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(correos.split(","))
                .map(String::trim)
                .filter(valor -> !valor.isEmpty())
                .toList();
    }

    public record ReservaCorreo(
            Integer reservaId,
            Integer solicitanteId,
            Integer espacioId,
            Integer sedeId,
            String espacioNombre,
            String bloqueNombre,
            Integer pisoNumero,
            String solicitanteNombre,
            String solicitanteCorreo,
            LocalDateTime inicio,
            LocalDateTime fin,
            String descripcion) {
    }
}
