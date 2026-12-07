package com.valley.ubicate.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.enums.TipoEventoCambioAula;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.CambioPuntualAula;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.CambioPuntualAulaRepository;
import com.valley.ubicate.repository.ReservaRepository;

/**
 * Único punto de verdad de disponibilidad de un salón. Lo usan el cambio
 * puntual, la creación de reservas, la asignación administrativa de espacios,
 * la importación de franjas y la consulta pública de disponibilidad.
 *
 * <p>Un salón está ocupado en una fecha/rango por tres fuentes: clases
 * académicas vigentes, reservas activas y cambios puntuales vigentes. La regla
 * de doble bloqueo dice que mientras el último evento de una (franja, fecha)
 * sea un CAMBIO, la clase ocupa a la vez el salón habitual y el nuevo; si el
 * último evento es una CANCELACION solo cuenta el habitual, que ya cubre la
 * asignación académica.
 */
@Service
public class DisponibilidadEspacioService {

    private final AsignacionEspacioRepository asignaciones;
    private final ReservaRepository reservas;
    private final CambioPuntualAulaRepository cambios;

    public DisponibilidadEspacioService(AsignacionEspacioRepository asignaciones,
            ReservaRepository reservas, CambioPuntualAulaRepository cambios) {
        this.asignaciones = asignaciones;
        this.reservas = reservas;
        this.cambios = cambios;
    }

    //@HU-25 - solape semiabierto [inicio, fin): dos intervalos contiguos
    //(10:00-11:00 y 11:00-12:00) no chocan, pero 8:00-10:00 sí choca con
    //9:00-11:00.
    public static boolean solapan(LocalDateTime aInicio, LocalDateTime aFin,
            LocalDateTime bInicio, LocalDateTime bFin) {
        return aInicio.isBefore(bFin) && aFin.isAfter(bInicio);
    }

    public static boolean solapan(LocalTime aInicio, LocalTime aFin,
            LocalTime bInicio, LocalTime bFin) {
        return aInicio.isBefore(bFin) && aFin.isAfter(bInicio);
    }

    //@HU-25 - primera fecha desde `desde` (inclusive) que cae en el día dado.
    public static LocalDate proximaFechaConDia(LocalDate desde, int diaSemana) {
        LocalDate fecha = desde;
        while (fecha.getDayOfWeek().getValue() != diaSemana) {
            fecha = fecha.plusDays(1);
        }
        return fecha;
    }

    /** Espacios bloqueados en la fecha/rango, sin excluir ninguna clase. */
    public Set<Integer> ocupados(List<Integer> espacioIds, LocalDate fecha,
            LocalTime horaInicio, LocalTime horaFin) {
        return ocupados(espacioIds, fecha, horaInicio, horaFin, null);
    }

    /**
     * Espacios bloqueados en la fecha/rango. {@code franjaExcluida} omite la
     * propia ocurrencia de una clase al validar su cambio de salón: su
     * asignación habitual y sus eventos anteriores no deben contar como choque
     * contra sí misma.
     */
    public Set<Integer> ocupados(List<Integer> espacioIds, LocalDate fecha,
            LocalTime horaInicio, LocalTime horaFin, Integer franjaExcluida) {
        Set<Integer> bloqueados = bloqueosNoAcademicos(espacioIds, fecha,
                horaInicio, horaFin, franjaExcluida);
        List<Integer> ids = normalizarIds(espacioIds);
        if (ids.isEmpty() || fecha == null || horaInicio == null || horaFin == null) {
            return bloqueados;
        }

        bloqueados.addAll(asignaciones.findEspaciosOcupadosPorClases(
                ids, fecha, fecha.getDayOfWeek().getValue(), horaInicio, horaFin,
                franjaExcluida));
        return bloqueados;
    }

    /**
     * Bloqueos duros del espacio: reservas activas y cambios puntuales
     * vigentes, sin contar las clases. Es la comprobación que aplican la
     * importación y la asignación administrativa del horario oficial: dos
     * clases distintas pueden compartir espacio, día y franja.
     */
    public Set<Integer> bloqueosNoAcademicos(List<Integer> espacioIds, LocalDate fecha,
            LocalTime horaInicio, LocalTime horaFin, Integer franjaExcluida) {
        Set<Integer> bloqueados = new HashSet<>();
        List<Integer> ids = normalizarIds(espacioIds);
        if (ids.isEmpty() || fecha == null || horaInicio == null || horaFin == null) {
            return bloqueados;
        }

        int diaSemana = fecha.getDayOfWeek().getValue();
        LocalDateTime inicio = LocalDateTime.of(fecha, horaInicio);
        LocalDateTime fin = LocalDateTime.of(fecha, horaFin);

        bloqueados.addAll(reservas.findEspaciosOcupadosPorReserva(ids, inicio, fin));

        for (CambioPuntualAula evento : cambios.findCambiosVigentes(
                fecha, diaSemana, horaInicio, horaFin, ids, franjaExcluida,
                TipoEventoCambioAula.CAMBIO)) {
            if (evento.getEspacioHabitual() != null) {
                bloqueados.add(evento.getEspacioHabitual().getId());
            }
            if (evento.getEspacioNuevo() != null) {
                bloqueados.add(evento.getEspacioNuevo().getId());
            }
        }
        return bloqueados;
    }

    private static List<Integer> normalizarIds(List<Integer> espacioIds) {
        return espacioIds == null ? List.of()
                : espacioIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
    }

    /** Lanza SALON_NO_DISPONIBLE si el salón está ocupado en ese rango. */
    public void validarDisponible(List<Integer> espacioIds, LocalDate fecha,
            LocalTime horaInicio, LocalTime horaFin, Integer franjaExcluida) {
        if (!ocupados(espacioIds, fecha, horaInicio, horaFin, franjaExcluida).isEmpty()) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SALON_NO_DISPONIBLE);
        }
    }

    /**
     * Elegibilidad de un salón destino: habilitado y, si se conoce, de la
     * misma sede que la clase. Los conflictos de horario se validan aparte con
     * {@link #ocupados}.
     */
    public void validarElegible(Espacio espacio, Integer sedeEsperada) {
        if (espacio == null) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SALON_NO_DISPONIBLE);
        }
        if (espacio.getEstado() != EstadoEspacio.DISPONIBLE) {
            throw new CambioPuntualAulaException(CodigoErrorAula.SALON_NO_HABILITADO);
        }
        if (sedeEsperada != null) {
            Integer sedeReal = espacio.getSede() == null ? null : espacio.getSede().getId();
            if (!sedeEsperada.equals(sedeReal)) {
                throw new CambioPuntualAulaException(CodigoErrorAula.SEDE_INCORRECTA);
            }
        }
    }

    /**
     * Salón efectivo de una franja en una fecha concreta: el del último evento
     * si es un CAMBIO, o el habitual. Se ignoran las franjas retiradas, las
     * fechas que no caen en el día de la clase y los eventos que ya no son el
     * último de su (franja, fecha).
     */
    public Espacio espacioEfectivo(FranjaAcademica franja, LocalDate fecha, Espacio habitual) {
        if (habitual == null || franja == null || fecha == null || !franja.isActiva()) {
            return habitual;
        }
        if (fecha.getDayOfWeek().getValue() != franja.getDiaSemana()) {
            return habitual;
        }
        return cambios.findTopByFranjaIdAndFechaClaseOrderByIdDesc(franja.getId(), fecha)
                .filter(evento -> evento.getTipoEvento() == TipoEventoCambioAula.CAMBIO)
                .map(CambioPuntualAula::getEspacioNuevo)
                .orElse(habitual);
    }

    /**
     * Variante para proyectar horarios: además de la franja y la fecha exige
     * que la asignación esté vigente ese día, que es la condición con la que
     * se creó el evento de cambio.
     */
    public Espacio espacioEfectivo(FranjaAcademica franja, LocalDate fecha, AsignacionEspacio asignacion) {
        if (asignacion == null) {
            return null;
        }
        Espacio habitual = asignacion.getEspacio();
        if (fecha == null || habitual == null
                || fecha.isBefore(asignacion.getVigenteDesde())
                || fecha.isAfter(asignacion.getVigenteHasta())) {
            return habitual;
        }
        return espacioEfectivo(franja, fecha, habitual);
    }
}
