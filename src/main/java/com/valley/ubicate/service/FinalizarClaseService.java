package com.valley.ubicate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.CambioPuntualAulaDtos.FinalizarClaseResponse;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.OcupacionEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.OcupacionEspacioRepository;
import com.valley.ubicate.repository.UsuarioRepository;

/**
 * @feat/close-space-teacher - Un docente finaliza una clase que está en curso.
 *
 * <p>La operación escribe una ocupación con estado FINALIZADA usando la misma
 * clave (franja, inicio) que el trabajador de aseo automático
 * ({@link AseoNotificacionWorker}); por lo tanto avisa a logística de inmediato
 * y evita que el aviso programado se vuelva a emitir al terminar la hora.
 */
@Service
public class FinalizarClaseService {

    // Misma zona de negocio del resto del sistema. NO es un cambio de zona horaria.
    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final String ROL_DOCENTE = "DOCENTE";

    private final UsuarioRepository usuarios;
    private final FranjaAcademicaRepository franjas;
    private final AsignacionEspacioRepository asignaciones;
    private final OcupacionEspacioRepository ocupaciones;
    private final DisponibilidadEspacioService disponibilidad;
    private final AseoNotificacionService aseoNotificacion;
    private final Clock clock;

    public FinalizarClaseService(UsuarioRepository usuarios,
            FranjaAcademicaRepository franjas,
            AsignacionEspacioRepository asignaciones,
            OcupacionEspacioRepository ocupaciones,
            DisponibilidadEspacioService disponibilidad,
            AseoNotificacionService aseoNotificacion,
            Clock clock) {
        this.usuarios = usuarios;
        this.franjas = franjas;
        this.asignaciones = asignaciones;
        this.ocupaciones = ocupaciones;
        this.disponibilidad = disponibilidad;
        this.aseoNotificacion = aseoNotificacion;
        this.clock = clock;
    }

    @Transactional
    public FinalizarClaseResponse finalizar(String correoDocente, Integer franjaId) {
        LocalDateTime ahora = LocalDateTime.now(clock.withZone(ZONA));
        Usuario docente = docenteVerificado(correoDocente);
        FranjaAcademica franja = franjaDelDocente(docente, franjaId);

        LocalDate hoy = ahora.toLocalDate();
        if (franja.getDiaSemana() == null || franja.getDiaSemana() != hoy.getDayOfWeek().getValue()) {
            throw new CambioPuntualAulaException(CodigoErrorAula.CLASE_NO_INICIADA);
        }
        LocalDateTime inicio = LocalDateTime.of(hoy, franja.getHoraInicio());
        LocalDateTime fin = LocalDateTime.of(hoy, franja.getHoraFin());
        if (ahora.isBefore(inicio)) {
            throw new CambioPuntualAulaException(CodigoErrorAula.CLASE_NO_INICIADA);
        }
        if (!ahora.isBefore(fin)) {
            throw new CambioPuntualAulaException(CodigoErrorAula.CLASE_YA_FINALIZADA);
        }

        AsignacionEspacio asignacion = asignaciones.findVigentesDeFranja(franja.getId(), hoy)
                .stream()
                .findFirst()
                .orElseThrow(() -> new CambioPuntualAulaException(CodigoErrorAula.CLASE_SIN_SALON));
        Espacio efectivo = disponibilidad.espacioEfectivo(franja, hoy, asignacion);
        if (efectivo == null) {
            efectivo = asignacion.getEspacio();
        }

        // Idempotencia: si ya existe ocupación para (franja, inicio) no se duplica
        // el aviso. Esto también evita que el AseoNotificacionWorker vuelva a notificar.
        if (ocupaciones.existsByFranjaIdAndInicio(franja.getId(), inicio)) {
            return new FinalizarClaseResponse(franja.getId(), hoy, efectivo.getNombre(),
                    "La clase ya fue finalizada.");
        }

        OcupacionEspacio ocupacion = ocupaciones.save(OcupacionEspacio.builder()
                .espacio(efectivo)
                .franja(franja)
                .inicio(inicio)
                .fin(fin)
                .finalizadaEn(ahora)
                .estado("FINALIZADA")
                .build());

        aseoNotificacion.notificarClaseFinalizadaPorDocente(ocupacion);

        return new FinalizarClaseResponse(franja.getId(), hoy, efectivo.getNombre(),
                "Clase finalizada. Se notificó a logística.");
    }

    private Usuario docenteVerificado(String correo) {
        return usuarios.findByCorreoInstitucional(correo)
                .orElseThrow(() -> new CambioPuntualAulaException(
                        CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE));
    }

    private FranjaAcademica franjaDelDocente(Usuario docente, Integer franjaId) {
        if (franjaId == null) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SOLICITUD_INVALIDA);
        }
        FranjaAcademica franja = franjas.findById(franjaId)
                .orElseThrow(() -> new CambioPuntualAulaException(CodigoErrorAula.FRANJA_NO_VIGENTE));
        if (!franja.isActiva()) {
            throw new CambioPuntualAulaException(CodigoErrorAula.FRANJA_NO_VIGENTE);
        }
        boolean rolDocente = docente.getRol() != null && ROL_DOCENTE.equals(docente.getRol().getNombre());
        boolean propietario = franja.getGrupo() != null
                && franja.getGrupo().getDocente() != null
                && docente.getId() != null
                && docente.getId().equals(franja.getGrupo().getDocente().getId());
        if (!rolDocente || !propietario) {
            throw new CambioPuntualAulaException(CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE);
        }
        return franja;
    }
}
