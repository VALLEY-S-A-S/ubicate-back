package com.valley.ubicate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.enums.TipoEventoCambioAula;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.CambioPuntualAula;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.CambioPuntualAulaRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

/**
 * Cambio puntual de salón de una clase: cambia o cancela la próxima ocurrencia
 * de una franja sin tocar la asignación habitual. Cada operación queda como
 * evento histórico; el evento vigente de una (franja, fecha) es el de mayor id.
 *
 * <p>Toda la lógica temporal usa el {@link Clock} inyectado en la zona de
 * negocio (America/Bogota): el CI corre en UTC y el negocio no.
 */
@Service
public class CambioPuntualAulaService {

    static final ZoneId ZONA = ZoneId.of("America/Bogota");
    static final String ROL_DOCENTE = "DOCENTE";
    static final String TIPO_SALA_SISTEMAS = "Sala de sistemas";

    private final UsuarioRepository usuarios;
    private final FranjaAcademicaRepository franjas;
    private final AsignacionEspacioRepository asignaciones;
    private final EspacioRepository espacios;
    private final CambioPuntualAulaRepository cambios;
    private final DisponibilidadEspacioService disponibilidad;
    private final Clock clock;

    public CambioPuntualAulaService(UsuarioRepository usuarios,
            FranjaAcademicaRepository franjas,
            AsignacionEspacioRepository asignaciones,
            EspacioRepository espacios,
            CambioPuntualAulaRepository cambios,
            DisponibilidadEspacioService disponibilidad,
            Clock clock) {
        this.usuarios = usuarios;
        this.franjas = franjas;
        this.asignaciones = asignaciones;
        this.espacios = espacios;
        this.cambios = cambios;
        this.disponibilidad = disponibilidad;
        this.clock = clock;
    }

    /**
     * Cambia el salón de la próxima ocurrencia de la franja. Valida propiedad,
     * vigencia, elegibilidad y disponibilidad bajo bloqueo pesimista de los
     * salones implicados y guarda un evento CAMBIO.
     */
    @Transactional
    public CambioPuntualAula cambiar(String correoDocente, Integer franjaId,
            Integer espacioDestinoId) {
        LocalDateTime ahora = LocalDateTime.now(clock.withZone(ZONA));
        FranjaAcademica franja = franjaDelDocente(correoDocente, franjaId);
        LocalDate fechaClase = fechaObjetivo(franja, ahora);
        AsignacionEspacio habitual = asignacionHabitual(franja, fechaClase);
        Espacio destino = espacioDestino(espacioDestinoId);

        espacios.bloquearPorIds(idsOrdenados(habitual.getEspacio(), destino));

        disponibilidad.validarElegible(destino, sedeDe(habitual.getEspacio()));
        disponibilidad.validarDisponible(List.of(destino.getId()), fechaClase,
                franja.getHoraInicio(), franja.getHoraFin(), franja.getId());

        Espacio anterior = salaActual(franja, fechaClase, habitual.getEspacio());
        CambioPuntualAula evento = CambioPuntualAula.builder()
                .franja(franja)
                .fechaClase(fechaClase)
                .tipoEvento(TipoEventoCambioAula.CAMBIO)
                .espacioAnterior(anterior)
                .espacioNuevo(destino)
                .espacioHabitual(habitual.getEspacio())
                .solicitadoPor(docenteDe(franja, correoDocente))
                .fechaCambio(ahora)
                .build();
        return cambios.saveAndFlush(evento);
    }

    /**
     * Vuelve la próxima ocurrencia de la franja a su salón habitual. Si el
     * habitual es una Sala de sistemas también se registra directamente: el
     * formulario externo solo aplica cuando el docente pide pasar A sistemas.
     */
    @Transactional
    public CambioPuntualAula cancelar(String correoDocente, Integer franjaId) {
        LocalDateTime ahora = LocalDateTime.now(clock.withZone(ZONA));
        FranjaAcademica franja = franjaDelDocente(correoDocente, franjaId);
        LocalDate fechaClase = fechaObjetivo(franja, ahora);
        CambioPuntualAula ultimo = cambios
                .findTopByFranjaIdAndFechaClaseOrderByIdDesc(franja.getId(), fechaClase)
                .orElseThrow(() -> new CambioPuntualAulaException(
                        CodigoErrorAula.CAMBIO_PUNTUAL_NO_VIGENTE));
        if (ultimo.getTipoEvento() != TipoEventoCambioAula.CAMBIO) {
            throw new CambioPuntualAulaException(CodigoErrorAula.CAMBIO_PUNTUAL_NO_VIGENTE);
        }
        AsignacionEspacio habitual = asignacionHabitual(franja, fechaClase);

        espacios.bloquearPorIds(idsOrdenados(habitual.getEspacio(), ultimo.getEspacioNuevo()));

        CambioPuntualAula evento = CambioPuntualAula.builder()
                .franja(franja)
                .fechaClase(fechaClase)
                .tipoEvento(TipoEventoCambioAula.CANCELACION)
                .espacioAnterior(ultimo.getEspacioNuevo())
                .espacioNuevo(ultimo.getEspacioNuevo())
                .espacioHabitual(habitual.getEspacio())
                .solicitadoPor(docenteDe(franja, correoDocente))
                .fechaCambio(ahora)
                .build();
        return cambios.saveAndFlush(evento);
    }

    //@HU-25 - próxima ocurrencia: la fecha de este día de la semana; si esa
    //clase ya empezó se rechaza en vez de saltar en silencio a la semana
    //siguiente, para no cambiar una clase distinta de la que ve el docente.
    static LocalDate fechaObjetivo(FranjaAcademica franja, LocalDateTime ahora) {
        LocalDate fecha = DisponibilidadEspacioService.proximaFechaConDia(
                ahora.toLocalDate(), franja.getDiaSemana());
        if (!LocalDateTime.of(fecha, franja.getHoraInicio()).isAfter(ahora)) {
            throw new CambioPuntualAulaException(CodigoErrorAula.CLASE_YA_INICIADA);
        }
        return fecha;
    }

    private FranjaAcademica franjaDelDocente(String correo, Integer franjaId) {
        Usuario docente = usuarios.findByCorreoInstitucional(AccountService.normalizar(correo))
                .orElseThrow(() -> new CambioPuntualAulaException(
                        CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE));
        if (docente.getRol() == null || !ROL_DOCENTE.equals(docente.getRol().getNombre())) {
            throw new CambioPuntualAulaException(CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE);
        }
        if (franjaId == null) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SOLICITUD_INVALIDA);
        }
        FranjaAcademica franja = franjas.findById(franjaId)
                .orElseThrow(() -> new CambioPuntualAulaException(CodigoErrorAula.FRANJA_NO_VIGENTE));
        if (!franja.isActiva()) {
            throw new CambioPuntualAulaException(CodigoErrorAula.FRANJA_NO_VIGENTE);
        }
        if (franja.getGrupo() == null || franja.getGrupo().getDocente() == null
                || docente.getId() == null
                || !docente.getId().equals(franja.getGrupo().getDocente().getId())) {
            throw new CambioPuntualAulaException(CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE);
        }
        return franja;
    }

    private AsignacionEspacio asignacionHabitual(FranjaAcademica franja, LocalDate fechaClase) {
        return asignaciones.findVigentesDeFranja(franja.getId(), fechaClase).stream()
                .findFirst()
                .orElseThrow(() -> new CambioPuntualAulaException(CodigoErrorAula.CLASE_SIN_SALON));
    }

    private Espacio espacioDestino(Integer espacioDestinoId) {
        if (espacioDestinoId == null) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SOLICITUD_INVALIDA);
        }
        Espacio destino = espacios.findById(espacioDestinoId)
                .orElseThrow(() -> new CambioPuntualAulaException(CodigoErrorAula.SALON_NO_DISPONIBLE));
        // La excepción depende del salón solicitado, no del habitual: pedir
        // pasar a sistemas abre el formulario externo en la etapa 3.
        if (destino.getTipoEspacio() != null
                && TIPO_SALA_SISTEMAS.equalsIgnoreCase(destino.getTipoEspacio().getNombre())) {
            throw new CambioPuntualAulaException(
                    CodigoErrorAula.REQUIERE_FORMULARIO_SALA_SISTEMAS);
        }
        return destino;
    }

    private Espacio salaActual(FranjaAcademica franja, LocalDate fechaClase, Espacio habitual) {
        Optional<CambioPuntualAula> ultimo = cambios
                .findTopByFranjaIdAndFechaClaseOrderByIdDesc(franja.getId(), fechaClase);
        if (ultimo.isPresent()
                && ultimo.get().getTipoEvento() == TipoEventoCambioAula.CAMBIO
                && ultimo.get().getEspacioNuevo() != null) {
            return ultimo.get().getEspacioNuevo();
        }
        return habitual;
    }

    private Usuario docenteDe(FranjaAcademica franja, String correo) {
        return franja.getGrupo().getDocente() != null
                ? franja.getGrupo().getDocente()
                : usuarios.findByCorreoInstitucional(AccountService.normalizar(correo))
                        .orElseThrow(() -> new CambioPuntualAulaException(
                                CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE));
    }

    private Integer sedeDe(Espacio espacio) {
        return espacio.getSede() == null ? null : espacio.getSede().getId();
    }

    private List<Integer> idsOrdenados(Espacio... implicados) {
        return Arrays.stream(implicados)
                .filter(Objects::nonNull)
                .map(Espacio::getId)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }
}
