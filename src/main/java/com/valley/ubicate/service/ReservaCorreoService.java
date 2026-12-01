package com.valley.ubicate.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailSendException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ReservaCorreoService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final Pattern CORREO_EN_TEXTO =
            Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final int MAX_MENSAJE_LOG = 300;

    private final CorreoTransport correoTransport;
    private final UsuarioRepository usuarioRepository;
    private final ReservaRepository reservaRepository;
    private final Set<String> rolesNotificacion;
    private final List<String> correosNotificacion;
    private final String frontendUrl;
    private final ReservaMailQueueService colaOperativa;

    public ReservaCorreoService(CorreoTransport correoTransport,
            UsuarioRepository usuarioRepository,
            ReservaRepository reservaRepository,
            @Value("${app.reservas.roles-notificacion:ADMIN,ADMINISTRADOR,LOGISTICA}") String roles,
            @Value("${app.reservas.correos-notificacion:}") String correos,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl,
            ReservaMailQueueService colaOperativa) {
        this.correoTransport = correoTransport;
        this.usuarioRepository = usuarioRepository;
        this.reservaRepository = reservaRepository;
        this.rolesNotificacion = parsearRoles(roles);
        this.correosNotificacion = parsearCorreos(correos);
        this.frontendUrl = frontendUrl;
        this.colaOperativa = colaOperativa;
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

    @Transactional(readOnly = true)
    public ReservaCorreo datosDeReserva(Integer reservaId) {
        var reserva = reservaRepository.findById(reservaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Reserva no encontrada"));
        return datosDe(reserva);
    }

    public void programarConfirmacion(Reserva reserva) {
        ReservaCorreo datos = datosDe(reserva);
        // Igual que en reportes, resolvemos los destinatarios dentro de la
        // transaccion. Asi el callback posterior al commit solo envia el
        // correo y no depende del EntityManager ya cerrado. Los avisos
        // operativos se encolan para que el worker los envie espaciados y
        // el proveedor SMTP no los rechace por velocidad.
        Set<String> personales = destinatariosPersonales(datos);
        List<Usuario> operativos = usuariosOperativosSeguros(datos);
        // lady vidal - evita encolar correos operativos para usuarios que desactivaron notificaciones por correo
        List<Usuario> operativosNotificables = operativos.stream()
                .filter(usuario -> !Boolean.FALSE.equals(usuario.getNotificacionesActivas()))
                .toList();
        Set<String> directos = correosOperativosDirectos(datos, operativosNotificables);
        for (Usuario operativo : operativosNotificables) {
            colaOperativa.encolarOperativa(reserva, operativo);
        }
        log.info("Reserva {}: destinatarios de confirmacion personales={} operativosEnCola={} operativosDirectos={}",
                datos.reservaId(), personales.size(), operativos.size(), directos.size());
        if (!directos.isEmpty()) {
            log.warn("Reserva {}: {} destinatario(s) operativo(s) sin usuario registrado se envian sin espera de cola",
                    datos.reservaId(), directos.size());
        }
        programar(datos, () -> {
            enviarConfirmacionPersonal(datos, personales);
            enviarConfirmacionOperativa(datos, directos);
        });
    }

    public void programarRecordatorio(Reserva reserva) {
        programar(reserva, this::enviarRecordatorio);
    }

    // @juan david - encola el aviso de cancelación para solicitante y operaciones.
    public void programarCancelacion(Reserva reserva) {
        ReservaCorreo datos = datosDe(reserva);
        var destinatarios = new java.util.LinkedHashSet<Usuario>();
        usuarioRepository.findByCorreoInstitucional(datos.solicitanteCorreo())
                .ifPresent(destinatarios::add);
        destinatarios.addAll(usuariosOperativosSeguros(datos));
        for (Usuario destinatario : destinatarios) {
            if (puedeRecibirCorreoNoTransaccional(destinatario.getCorreoInstitucional())) {
                colaOperativa.encolarCancelacion(reserva, destinatario);
            }
        }
    }

    public void enviarConfirmacion(ReservaCorreo datos) {
        enviarConfirmacion(datos, destinatariosPersonales(datos), destinatariosOperativosSeguros(datos));
    }

    private void enviarConfirmacion(ReservaCorreo datos, Set<String> personales,
            Set<String> operativos) {
        if (personales.isEmpty() && operativos.isEmpty()) {
            return;
        }
        if (operativos.isEmpty()) {
            log.warn("Reserva {}: sin destinatarios operativos (rol ADMIN/ADMINISTRADOR/LOGISTICA "
                            + "en la sede del espacio con notificaciones activas); "
                            + "no se enviara el aviso al administrador",
                    datos.reservaId());
        }
        enviarConfirmacionPersonal(datos, personales);
        enviarConfirmacionOperativa(datos, operativos);
    }

    private void enviarConfirmacionPersonal(ReservaCorreo datos, Set<String> destinatarios) {
        // lady vidal - filtra correos personales de reserva segun la preferencia del usuario
        enviarConfirmacion(datos, filtrarDestinatariosPorPreferencia(datos.reservaId(), destinatarios),
                "Reserva confirmada",
                "Tu reserva quedó confirmada.",
                saludo(datos),
                "Si necesitas cancelar la reserva, hazlo desde Ubícate Univalle antes de la fecha programada.");
    }

    private void enviarConfirmacionOperativa(ReservaCorreo datos, Set<String> destinatarios) {
        String espacio = datos.espacioNombre() == null ? "el espacio" : datos.espacioNombre();
        // lady vidal - filtra correos operativos directos segun la preferencia del usuario
        enviarConfirmacion(datos, filtrarDestinatariosPorPreferencia(datos.reservaId(), destinatarios),
                "Nueva reserva registrada",
                "Se registró una nueva reserva para " + espacio + ".",
                "Hola,",
                "Ten presente esta reserva para la preparación y apertura del espacio.");
    }

    public CorreoMensaje mensajeConfirmacionOperativa(ReservaCorreo datos, String destinatario) {
        String espacio = datos.espacioNombre() == null ? "el espacio" : datos.espacioNombre();
        return mensajeConfirmacion(datos, destinatario,
                "Nueva reserva registrada",
                "Se registró una nueva reserva para " + espacio + ".",
                "Hola,",
                "Ten presente esta reserva para la preparación y apertura del espacio.");
    }

    public void enviarOperativoEncolado(ReservaCorreo datos, String destinatario) throws Exception {
        // lady vidal - evita enviar correos operativos encolados cuando el usuario desactivo notificaciones por correo
        if (!puedeRecibirCorreoNoTransaccional(destinatario)) {
            log.info("Correo de reserva {} omitido por preferencia del usuario {} (cola)", datos.reservaId(), ocultar(destinatario));
            return;
        }
        correoTransport.enviar(mensajeConfirmacionOperativa(datos, destinatario));
        log.info("Correo de reserva {} enviado a {} (cola)", datos.reservaId(), ocultar(destinatario));
    }

    public void enviarCancelacionEncolada(ReservaCorreo datos, String destinatario) throws Exception {
        if (!puedeRecibirCorreoNoTransaccional(destinatario)) {
            log.info("Correo de cancelación de reserva {} omitido por preferencia del usuario {}",
                    datos.reservaId(), ocultar(destinatario));
            return;
        }
        correoTransport.enviar(mensajeCancelacion(datos, destinatario));
        log.info("Correo de cancelación de reserva {} enviado a {}",
                datos.reservaId(), ocultar(destinatario));
    }

    private CorreoMensaje mensajeCancelacion(ReservaCorreo datos, String destinatario) {
        String asunto = "Reserva cancelada: " + datos.espacioNombre() + " · " + FECHA.format(datos.inicio());
        String introduccion = "La reserva fue cancelada correctamente.";
        String texto = construirTexto(datos, introduccion);
        String html = CorreoUbicatePlantilla.builder("Reserva cancelada")
                .saludo(saludo(datos))
                .introduccion(introduccion)
                .detalle("Estos son los datos de la reserva cancelada:",
                        "Información de la reserva", "Cancelada", detalleReserva(datos))
                .nota("Importante", "La reserva ya no está activa. El espacio quedó disponible para otros usuarios.")
                .boton("Ingresar a Ubícate", frontendUrl)
                .render();
        return CorreoUbicatePlantilla.mensaje(destinatario, asunto, texto, html);
    }

    private void enviarConfirmacion(ReservaCorreo datos, Set<String> destinatarios,
            String asuntoBase, String introduccion, String saludo, String nota) {
        if (destinatarios.isEmpty()) {
            return;
        }
        for (String destinatario : destinatarios) {
            try {
                correoTransport.enviar(mensajeConfirmacion(datos, destinatario, asuntoBase,
                        introduccion, saludo, nota));
                log.info("Correo de reserva {} enviado a {}", datos.reservaId(), ocultar(destinatario));
            } catch (Exception e) {
                registrarFalloEnvio(datos.reservaId(), destinatario, e);
            }
        }
    }

    private CorreoMensaje mensajeConfirmacion(ReservaCorreo datos, String destinatario,
            String asuntoBase, String introduccion, String saludo, String nota) {
        String asunto = asuntoBase + ": " + datos.espacioNombre() + " · " + FECHA.format(datos.inicio());
        String texto = construirTexto(datos, introduccion);
        String html = CorreoUbicatePlantilla.builder(asuntoBase)
                .saludo(saludo)
                .introduccion(introduccion)
                .detalle("Estos son los datos registrados para la reserva:",
                        "Información de la reserva", "Confirmada", detalleReserva(datos))
                .nota("¿Qué sigue?", nota)
                .boton("Ingresar a Ubícate", frontendUrl)
                .render();
        return CorreoUbicatePlantilla.mensaje(destinatario, asunto, texto, html);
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
        // lady vidal - filtra recordatorios personales segun la preferencia del usuario
        enviar(datos, filtrarDestinatariosPorPreferencia(datos.reservaId(), destinatarios),
                "Recordatorio de reserva", "Tu reserva comienza en 10 minutos.",
                saludo(datos), "Recordatorio",
                "Si necesitas cancelar la reserva, hazlo desde Ubícate Univalle antes de la fecha programada.");
    }

    private void enviarOperativo(ReservaCorreo datos) {
        String espacio = datos.espacioNombre() == null ? "el espacio" : datos.espacioNombre();
        // lady vidal - filtra recordatorios operativos segun la preferencia del usuario
        enviar(datos, filtrarDestinatariosPorPreferencia(datos.reservaId(), destinatariosOperativos(datos)),
                "Apertura de espacio en 10 minutos",
                "La reserva de " + espacio + " comienza en 10 minutos. Prepara la apertura del espacio.",
                "Hola,", "Apertura",
                "Ten presente esta reserva para la preparación y apertura del espacio.");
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

    private void enviar(ReservaCorreo datos, Set<String> destinatarios, String asuntoBase,
            String introduccion, String saludo, String etiqueta, String nota) {
        if (destinatarios.isEmpty()) {
            return;
        }
        String asunto = asuntoBase + ": " + datos.espacioNombre() + " · " + FECHA.format(datos.inicio());
        String texto = construirTexto(datos, introduccion);
        String html = CorreoUbicatePlantilla.builder(asuntoBase)
                .saludo(saludo)
                .introduccion(introduccion)
                .detalle("Estos son los datos de la reserva:",
                        "Información de la reserva", etiqueta, detalleReserva(datos))
                .nota("¿Qué sigue?", nota)
                .boton("Ingresar a Ubícate", frontendUrl)
                .render();
        for (String destinatario : destinatarios) {
            try {
                correoTransport.enviar(CorreoUbicatePlantilla.mensaje(destinatario, asunto, texto, html));
                log.info("Correo de reserva {} enviado a {}", datos.reservaId(), ocultar(destinatario));
            } catch (Exception e) {
                registrarFalloEnvio(datos.reservaId(), destinatario, e);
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

    private List<Usuario> usuariosOperativosSeguros(ReservaCorreo datos) {
        try {
            return usuariosOperativos(datos);
        } catch (RuntimeException e) {
            log.warn("No se pudieron resolver los destinatarios operativos de la reserva {}: {}",
                    datos.reservaId(), e.getClass().getSimpleName());
            return List.of();
        }
    }

    private List<Usuario> usuariosOperativos(ReservaCorreo datos) {
        Map<String, Usuario> porCorreo = new LinkedHashMap<>();
        if (datos.sedeId() != null && !rolesNotificacion.isEmpty()) {
            for (Usuario usuario : usuarioRepository.findNotificables(
                    datos.sedeId(), rolesNotificacion, datos.solicitanteId())) {
                agregarUsuario(porCorreo, usuario);
            }
        }
        for (String correo : correosNotificacion) {
            usuarioRepository.findByCorreoInstitucional(correo)
                    .ifPresent(usuario -> agregarUsuario(porCorreo, usuario));
        }
        if (datos.solicitanteCorreo() != null) {
            porCorreo.remove(datos.solicitanteCorreo().trim().toLowerCase(Locale.ROOT));
        }
        return List.copyOf(porCorreo.values());
    }

    private static void agregarUsuario(Map<String, Usuario> porCorreo, Usuario usuario) {
        String correo = usuario.getCorreoInstitucional();
        if (correo == null || correo.isBlank()) {
            return;
        }
        porCorreo.putIfAbsent(correo.trim().toLowerCase(Locale.ROOT), usuario);
    }

    private Set<String> correosOperativosDirectos(ReservaCorreo datos, List<Usuario> encolados) {
        Set<String> correosEncolados = encolados.stream()
                .map(Usuario::getCorreoInstitucional)
                .filter(Objects::nonNull)
                .map(correo -> correo.trim().toLowerCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toSet());
        Set<String> directos = new LinkedHashSet<>();
        for (String correo : correosNotificacion) {
            if (correo == null || correo.isBlank()) {
                continue;
            }
            String normalizado = correo.trim().toLowerCase(Locale.ROOT);
            if (datos.solicitanteCorreo() != null
                    && normalizado.equals(datos.solicitanteCorreo().trim().toLowerCase(Locale.ROOT))) {
                continue;
            }
            if (correosEncolados.contains(normalizado)) {
                continue;
            }
            directos.add(normalizado);
        }
        return directos;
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

    private static String ocultar(String correo) {
        if (correo == null || correo.isBlank()) {
            return "vacio";
        }
        int arroba = correo.indexOf('@');
        if (arroba <= 0) {
            return "***";
        }
        return correo.charAt(0) + "***" + correo.substring(arroba);
    }

    private void registrarFalloEnvio(Integer reservaId, String destinatario, Exception error) {
        StringBuilder detalle = new StringBuilder(error.getClass().getSimpleName());
        if (error instanceof MailSendException mailSendException
                && mailSendException.getFailedMessages() != null
                && !mailSendException.getFailedMessages().isEmpty()) {
            for (Exception fallo : mailSendException.getFailedMessages().values()) {
                detalle.append(" | ").append(describir(fallo));
            }
        }
        Throwable causa = error;
        int profundidad = 0;
        while (causa.getCause() != null && causa.getCause() != causa && profundidad < 5) {
            causa = causa.getCause();
            profundidad++;
            detalle.append(" <- ").append(describir(causa));
        }
        log.warn("Fallo al enviar correo de reserva {} a {}: {}", reservaId, ocultar(destinatario), detalle);
    }

    private static String describir(Throwable error) {
        StringBuilder sb = new StringBuilder(error.getClass().getSimpleName());
        String mensaje = error.getMessage();
        if (mensaje != null && !mensaje.isBlank()) {
            sb.append(": ").append(sanitizarMensaje(mensaje));
        }
        return sb.toString();
    }

    private static String sanitizarMensaje(String mensaje) {
        String limpio = CORREO_EN_TEXTO.matcher(mensaje)
                .replaceAll(coincidencia -> ocultar(coincidencia.group()));
        return limpio.length() > MAX_MENSAJE_LOG ? limpio.substring(0, MAX_MENSAJE_LOG) + "..." : limpio;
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

    // lady vidal - verifica si un correo puede recibir notificaciones no transaccionales
    private boolean puedeRecibirCorreoNoTransaccional(String correo) {
        if (correo == null || correo.isBlank()) {
            return false;
        }
        return usuarioRepository.findByCorreoInstitucional(correo)
                .map(usuario -> !Boolean.FALSE.equals(usuario.getNotificacionesActivas()))
                .orElse(true);
    }

    // lady vidal - filtra destinatarios segun su preferencia de notificaciones por correo
    private Set<String> filtrarDestinatariosPorPreferencia(Integer reservaId, Set<String> destinatarios) {
        if (destinatarios == null || destinatarios.isEmpty()) {
            return Set.of();
        }
        Set<String> filtrados = new LinkedHashSet<>();
        for (String correo : destinatarios) {
            if (puedeRecibirCorreoNoTransaccional(correo)) {
                filtrados.add(correo);
            } else {
                log.info("Correo de reserva {} omitido por preferencia del usuario {}", reservaId, ocultar(correo));
            }
        }
        return filtrados;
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
