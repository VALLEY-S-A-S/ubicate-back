package com.valley.ubicate.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Notificacion;
import com.valley.ubicate.model.OcupacionEspacio;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.NotificacionRepository;
import com.valley.ubicate.repository.OcupacionEspacioRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class AseoNotificacionService {

    private static final Set<String> ROL_ASEO = RolesUsuario.ASEO;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private final OcupacionEspacioRepository ocupacionRepository;
    private final NotificacionRepository notificacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final AsignacionEspacioRepository asignacionRepository;
    private final CorreoTransport correoTransport;
    private final String frontendUrl;

    public AseoNotificacionService(OcupacionEspacioRepository ocupacionRepository,
            NotificacionRepository notificacionRepository,
            UsuarioRepository usuarioRepository,
            AsignacionEspacioRepository asignacionRepository,
            CorreoTransport correoTransport,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.ocupacionRepository = ocupacionRepository;
        this.notificacionRepository = notificacionRepository;
        this.usuarioRepository = usuarioRepository;
        this.asignacionRepository = asignacionRepository;
        this.correoTransport = correoTransport;
        this.frontendUrl = frontendUrl;
    }

    @Transactional
    public void registrarOcupacionReserva(Reserva reserva) {
        if (reserva == null || reserva.getId() == null || reserva.getEspacio() == null) {
            return;
        }
        if (ocupacionRepository.findByReservaId(reserva.getId()).isPresent()) {
            return;
        }
        ocupacionRepository.save(OcupacionEspacio.builder()
                .espacio(reserva.getEspacio())
                .reserva(reserva)
                .inicio(reserva.getInicio())
                .fin(reserva.getFin())
                .estado("CONFIRMADA")
                .build());
    }

    @Transactional
    public void cancelarOcupacionReserva(Integer reservaId) {
        ocupacionRepository.findByReservaId(reservaId).ifPresent(ocupacion -> {
            ocupacion.setEstado("CANCELADA");
            ocupacion.setFinalizadaEn(LocalDateTime.now());
            ocupacionRepository.save(ocupacion);
        });
    }

    @Transactional
    public void notificarLiberacion(Reserva reserva) {
        if (reserva == null || reserva.getEspacio() == null) {
            return;
        }
        OcupacionEspacio ocupacion = ocupacionRepository.findByReservaId(reserva.getId())
                .orElseGet(() -> ocupacionRepository.save(OcupacionEspacio.builder()
                        .espacio(reserva.getEspacio())
                        .reserva(reserva)
                        .inicio(reserva.getInicio())
                        .fin(reserva.getFin())
                        .estado("LIBERADA")
                        .build()));
        ocupacion.setEstado("LIBERADA");
        ocupacion.setFinalizadaEn(LocalDateTime.now());
        ocupacionRepository.save(ocupacion);
        notificar(ocupacion, "El espacio quedó libre antes de lo previsto. Programa el aseo.");
    }

    @Transactional
    public int notificarReservasFinalizadas(LocalDateTime ahora) {
        List<OcupacionEspacio> ocupaciones = ocupacionRepository
                .findFinalizables(ahora.minusMinutes(15), ahora);
        int enviadas = 0;
        for (OcupacionEspacio ocupacion : ocupaciones) {
            Reserva reserva = ocupacion.getReserva();
            boolean cancelada = reserva != null
                    && ("CANCELADA".equalsIgnoreCase(reserva.getEstado())
                            || "LIBERADA".equalsIgnoreCase(reserva.getEstado()));
            ocupacion.setFinalizadaEn(ahora);
            ocupacion.setEstado(cancelada ? "CANCELADA" : "FINALIZADA");
            ocupacionRepository.save(ocupacion);
            if (!cancelada) {
                notificar(ocupacion, "La reserva del espacio terminó. Programa el aseo.");
                enviadas++;
            }
        }
        return enviadas;
    }

    @Transactional
    public int notificarClasesFinalizadas(LocalDateTime ahora) {
        LocalDate fecha = ahora.toLocalDate();
        Integer diaSemana = fecha.getDayOfWeek().getValue();
        List<AsignacionEspacio> asignaciones = asignacionRepository.findVigentesDelDia(fecha, diaSemana);
        int enviadas = 0;
        for (AsignacionEspacio asignacion : asignaciones) {
            FranjaAcademica franja = asignacion.getFranja();
            LocalDateTime inicio = LocalDateTime.of(fecha, franja.getHoraInicio());
            LocalDateTime fin = LocalDateTime.of(fecha, franja.getHoraFin());
            if (fin.isAfter(ahora) || fin.isBefore(ahora.minusMinutes(15))) {
                continue;
            }
            if (ocupacionRepository.existsByFranjaIdAndInicio(franja.getId(), inicio)) {
                continue;
            }
            OcupacionEspacio ocupacion = ocupacionRepository.save(OcupacionEspacio.builder()
                    .espacio(asignacion.getEspacio())
                    .franja(franja)
                    .inicio(inicio)
                    .fin(fin)
                    .finalizadaEn(ahora)
                    .estado("FINALIZADA")
                    .build());
            notificar(ocupacion, "La clase del espacio terminó. Programa el aseo.");
            enviadas++;
        }
        return enviadas;
    }

    //@feat/close-space-teacher - el docente finaliza su clase: avisa a logística
    //de inmediato (mismo flujo de correo + notificacion que el aviso automático).
    @Transactional
    public void notificarClaseFinalizadaPorDocente(OcupacionEspacio ocupacion) {
        notificar(ocupacion, "El docente finalizó la clase. Programa el aseo y cierre del espacio.");
    }

    private void notificar(OcupacionEspacio ocupacion, String motivo) {
        if (ocupacion.getEspacio() == null || ocupacion.getEspacio().getSede() == null) {
            return;
        }
        Integer sedeId = ocupacion.getEspacio().getSede().getId();
        List<Usuario> destinatarios = usuarioRepository.findNotificables(sedeId, ROL_ASEO, 0);
        LocalDateTime ahora = LocalDateTime.now();
        String mensaje = construirMensaje(ocupacion, motivo);
        for (Usuario destinatario : destinatarios) {
            if (notificacionRepository.existsByDestinatarioIdAndOcupacionId(
                    destinatario.getId(), ocupacion.getId())) {
                continue;
            }
            notificacionRepository.save(Notificacion.builder()
                    .destinatario(destinatario)
                    .ocupacion(ocupacion)
                    .mensaje(mensaje)
                    .creada(ahora)
                    .build());
            // lady vidal - respeta la preferencia del usuario para avisos de aseo por correo
            if (!Boolean.FALSE.equals(destinatario.getNotificacionesActivas())) {
                enviarCorreo(destinatario, ocupacion, mensaje);
            }
        }
    }

    private void enviarCorreo(Usuario destinatario, OcupacionEspacio ocupacion, String mensaje) {
        try {
            String espacio = ocupacion.getEspacio().getNombre();
            Map<String, String> detalle = new LinkedHashMap<>();
            detalle.put("Espacio", espacio);
            detalle.put("Inicio", HORA.format(ocupacion.getInicio()));
            detalle.put("Fin", HORA.format(ocupacion.getFin()));
            String html = CorreoUbicatePlantilla.builder("Aviso de aseo")
                    .saludo("Hola " + destinatario.getNombre() + ",")
                    .introduccion(mensaje)
                    .detalle("Estos son los datos del espacio:", "Información del espacio",
                            "Aseo", detalle)
                    .nota("¿Qué sigue?", "Por favor programa el aseo del espacio.")
                    .render();
            correoTransport.enviar(CorreoUbicatePlantilla.mensaje(
                    destinatario.getCorreoInstitucional(),
                    "Aseo pendiente: " + espacio,
                    mensaje + "\n\nEspacio: " + espacio,
                    html));
        } catch (Exception e) {
            log.warn("Fallo al enviar aviso de aseo a {}: {}", destinatario.getCorreoInstitucional(),
                    e.getClass().getSimpleName());
        }
    }

    private String construirMensaje(OcupacionEspacio ocupacion, String motivo) {
        StringBuilder ubicacion = new StringBuilder(ocupacion.getEspacio().getNombre());
        if (ocupacion.getEspacio().getPiso() != null
                && ocupacion.getEspacio().getPiso().getBloque() != null) {
            ubicacion.append(" · ").append(ocupacion.getEspacio().getPiso().getBloque().getNombre());
            ubicacion.append(" · Piso ").append(ocupacion.getEspacio().getPiso().getNumero());
        }
        return motivo + " " + ubicacion + " ("
                + HORA.format(ocupacion.getInicio()) + " - " + HORA.format(ocupacion.getFin()) + ").";
    }
}
