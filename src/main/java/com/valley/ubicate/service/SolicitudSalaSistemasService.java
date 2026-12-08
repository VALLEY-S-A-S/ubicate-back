package com.valley.ubicate.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import com.valley.ubicate.dto.CambioPuntualAulaDtos.SolicitudSalaSistemasRequest;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.UsuarioRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * Formulario externo de Sala de sistemas: no crea reserva ni cambia el
 * horario, solo envía el correo al responsable con copia al solicitante.
 *
 * <p>El destinatario sale únicamente de UBICATE_SALA_SISTEMAS_DESTINATARIO y
 * no tiene valor por defecto. En el perfil prod la aplicación no arranca si
 * falta; en el resto de perfiles el endpoint responde 503.
 */
@Slf4j
@Service
public class SolicitudSalaSistemasService implements InitializingBean {

    static final int LIMITE_ENVIOS = 5;
    static final Duration VENTANA = Duration.ofMinutes(10);
    static final int MAX_DESCRIPCION = 500;
    static final String TIPO_SALA_SISTEMAS = "Sala de sistemas";
    static final String PERFIL_PROD = "prod";

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

    private final CorreoTransport transporte;
    private final UsuarioRepository usuarios;
    private final EspacioRepository espacios;
    private final CambioPuntualAulaService cambios;
    private final Environment environment;
    private final Clock clock;
    private final String destinatario;
    private final DisponibilidadEspacioService disponibilidad;
    private final Map<Integer, Deque<LocalDateTime>> envios = new ConcurrentHashMap<>();

    public SolicitudSalaSistemasService(CorreoTransport transporte,
            UsuarioRepository usuarios,
            EspacioRepository espacios,
            CambioPuntualAulaService cambios,
            Environment environment,
            Clock clock,
            DisponibilidadEspacioService disponibilidad,
            @Value("${app.sala-sistemas.destinatario:}") String destinatario) {
        this.transporte = transporte;
        this.usuarios = usuarios;
        this.espacios = espacios;
        this.cambios = cambios;
        this.environment = environment;
        this.clock = clock;
        this.disponibilidad = disponibilidad;
        this.destinatario = destinatario;
    }

    //@HU-25 - fail-fast en producción: sin la variable de entorno la
    //aplicación no arranca en lugar de usar un destinatario por defecto.
    @Override
    public void afterPropertiesSet() {
        if (esProductivo() && (destinatario == null || destinatario.isBlank())) {
            throw new IllegalStateException(
                    "Falta la variable de entorno UBICATE_SALA_SISTEMAS_DESTINATARIO: "
                            + "es el destinatario de las solicitudes de Sala de sistemas y "
                            + "no tiene valor por defecto.");
        }
    }

    public void enviar(SolicitudSalaSistemasRequest request, String correoSolicitante) {
        if (destinatario == null || destinatario.isBlank()) {
            throw new CambioPuntualAulaException(CodigoErrorAula.CONFIGURACION_SALA_SISTEMAS);
        }
        Usuario solicitante = usuarios.findByCorreoInstitucional(
                        AccountService.normalizar(correoSolicitante))
                .orElseThrow(() -> new CambioPuntualAulaException(
                        CodigoErrorAula.SOLICITUD_INVALIDA));
        validar(request);
        Espacio espacio = espacios.findByIdConTipoEspacio(request.espacioId())
                .orElseThrow(() -> new CambioPuntualAulaException(CodigoErrorAula.SOLICITUD_INVALIDA));
        if (espacio.getTipoEspacio() == null
                || !TIPO_SALA_SISTEMAS.equalsIgnoreCase(espacio.getTipoEspacio().getNombre())) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SOLICITUD_INVALIDA);
        }
        if ("CAMBIO_CLASE".equalsIgnoreCase(request.tipoSolicitud().trim())) {
            validarContextoCambio(request, correoSolicitante);
        }

        //@HU-25 - el horario puede ocuparse mientras la persona completa el
        //formulario: se vuelve a comprobar habilitación y disponibilidad justo
        //antes de enviar el correo. Si está ocupado no se envía nada.
        disponibilidad.validarElegible(espacio, null);
        disponibilidad.validarDisponible(List.of(espacio.getId()), request.fecha(),
                request.horaInicio(), request.horaFin(),
                "CAMBIO_CLASE".equalsIgnoreCase(request.tipoSolicitud().trim())
                        ? request.franjaId()
                        : null);

        registrarEnvio(solicitante.getId());

        String descripcion = sanitizar(request.descripcion());
        String asunto = "Solicitud de Sala de sistemas: " + request.fecha().format(FECHA)
                + " " + request.horaInicio().format(HORA);
        String solicitanteLinea = solicitante.getNombre() + " ("
                + solicitante.getCorreoInstitucional() + ")"
                + (solicitante.getRol() == null || solicitante.getRol().getNombre() == null
                        ? ""
                        : " · " + solicitante.getRol().getNombre());
        //@HU-25 - cada dato del formulario en su propia línea: el móvil los
        //une con " | " y aquí se convierten en saltos de línea reales.
        String descripcionLineas = descripcion.replace(" | ", "\n");
        String texto = "Hola, coordinador.\n\n"
                + "Se recibe una solicitud para la Sala de sistemas.\n\n"
                + "Solicitante: " + solicitanteLinea + "\n"
                + "Tipo: " + request.tipoSolicitud()
                + "\nFecha: " + request.fecha().format(FECHA)
                + "\nHorario: " + request.horaInicio().format(HORA) + " - "
                + request.horaFin().format(HORA)
                + "\n\nInformación suministrada:\n" + descripcionLineas
                + "\n\nEsta solicitud no crea reserva ni modifica el horario: "
                + "queda pendiente de gestión externa.\n";
        Map<String, String> detalle = new LinkedHashMap<>();
        detalle.put("Solicitante", solicitanteLinea);
        detalle.put("Tipo", request.tipoSolicitud());
        detalle.put("Fecha", request.fecha().format(FECHA));
        detalle.put("Horario", request.horaInicio().format(HORA) + " - "
                + request.horaFin().format(HORA));
        detalle.put("Información suministrada", descripcionLineas);
        String html = CorreoUbicatePlantilla.builder("Solicitud de Sala de sistemas")
                .saludo("Hola, coordinador.")
                .introduccion("Se recibe una solicitud para la Sala de sistemas.")
                .detalle("Datos de la solicitud:", "Solicitud", "Pendiente", detalle)
                .nota("Importante", "Esta solicitud no crea reserva ni modifica el horario: "
                        + "queda pendiente de gestión externa.")
                .render();

        CorreoMensaje mensaje = CorreoUbicatePlantilla.mensajeConCopia(destinatario,
                solicitante.getCorreoInstitucional(), asunto, texto, html);
        try {
            transporte.enviar(mensaje);
            log.info("Solicitud de Sala de sistemas enviada a {}. solicitante={}, fecha={}",
                    destinatario, solicitante.getCorreoInstitucional(), request.fecha());
        } catch (Exception e) {
            log.error("No se pudo enviar la solicitud de Sala de sistemas. solicitante={}, "
                            + "fecha={}, hora={}: {}",
                    solicitante.getCorreoInstitucional(), request.fecha(), request.horaInicio(),
                    e.getMessage(), e);
            throw new CambioPuntualAulaException(CodigoErrorAula.CORREO_NO_ENVIADO);
        }
    }

    private void validar(SolicitudSalaSistemasRequest request) {
        if (request == null || request.tipoSolicitud() == null || request.espacioId() == null
                || request.fecha() == null || request.horaInicio() == null
                || request.horaFin() == null || !request.horaFin().isAfter(request.horaInicio())) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SOLICITUD_INVALIDA);
        }
        String tipo = request.tipoSolicitud().trim().toUpperCase(Locale.ROOT);
        if (!"RESERVA".equals(tipo) && !"CAMBIO_CLASE".equals(tipo)) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SOLICITUD_INVALIDA);
        }
        if ("CAMBIO_CLASE".equals(tipo) && request.franjaId() == null) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SOLICITUD_INVALIDA);
        }
    }

    //@HU-25 - CAMBIO_CLASE solo puede solicitarse para la próxima ocurrencia
    //de una franja propia; fecha y horas se contrastan con el backend, nunca
    //con valores libres enviados por el cliente.
    private void validarContextoCambio(SolicitudSalaSistemasRequest request, String correoSolicitante) {
        var proxima = cambios.proximas(correoSolicitante).contenido().stream()
                .filter(clase -> Objects.equals(clase.franjaId(), request.franjaId()))
                .findFirst()
                .orElseThrow(() -> new CambioPuntualAulaException(
                        CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE));

        if (!Objects.equals(proxima.fechaClase(), request.fecha())
                || !Objects.equals(proxima.horaInicio(), request.horaInicio())
                || !Objects.equals(proxima.horaFin(), request.horaFin())) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SOLICITUD_INVALIDA);
        }
    }

    //@HU-25 - límite simple por usuario: 5 envíos cada 10 minutos.
    private void registrarEnvio(Integer usuarioId) {
        LocalDateTime ahora = LocalDateTime.now(clock);
        envios.compute(usuarioId, (clave, historial) -> {
            Deque<LocalDateTime> cola = historial == null ? new ArrayDeque<>() : historial;
            while (!cola.isEmpty() && cola.peekFirst().isBefore(ahora.minus(VENTANA))) {
                cola.removeFirst();
            }
            if (cola.size() >= LIMITE_ENVIOS) {
                throw new CambioPuntualAulaException(CodigoErrorAula.LIMITE_SOLICITUDES);
            }
            cola.addLast(ahora);
            return cola;
        });
    }

    //@HU-25 - sin CRLF ni caracteres de control: evita inyección de cabeceras.
    static String sanitizar(String descripcion) {
        if (descripcion == null) {
            return "";
        }
        String limpio = descripcion.replaceAll("[\\p{Cntrl}&&[^\t]]", " ")
                .replaceAll("[\\r\\n]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return limpio.length() <= MAX_DESCRIPCION
                ? limpio
                : limpio.substring(0, MAX_DESCRIPCION);
    }

    private boolean esProductivo() {
        for (String perfil : environment.getActiveProfiles()) {
            if (PERFIL_PROD.equalsIgnoreCase(perfil)) {
                return true;
            }
        }
        return false;
    }
}
