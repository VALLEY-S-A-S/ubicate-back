package com.valley.ubicate.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.SolicitudReservaInvalidaException;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.repository.PeriodoAcademicoRepository;

// @juan david - resuelve y valida el periodo academico vigente.
@Service
public class PeriodoAcademicoService {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PeriodoAcademicoRepository periodoAcademicoRepository;

    public PeriodoAcademicoService(PeriodoAcademicoRepository periodoAcademicoRepository) {
        this.periodoAcademicoRepository = periodoAcademicoRepository;
    }

    // @juan david - obtiene el periodo vigente usando la fecha actual del servidor.
    @Transactional(readOnly = true)
    public PeriodoAcademico obtenerActual() {
        return obtenerActual(LocalDate.now());
    }

    // @juan david - obtiene el periodo vigente para una fecha, util en pruebas.
    @Transactional(readOnly = true)
    PeriodoAcademico obtenerActual(LocalDate fecha) {
        return buscar(fecha)
                .orElseThrow(() -> new RecursoNoEncontradoException("No hay un periodo académico activo"));
    }

    //consultas públicas: sin periodo activo se responde vacío en vez de 404.
    @Transactional(readOnly = true)
    public java.util.Optional<PeriodoAcademico> vigente() {
        return vigente(LocalDate.now());
    }

    //@esteban moreno
    //consulta el periodo vigente con una fecha de referencia, para que el
    //horario personal resuelva "hoy" con la zona de Bogota y no con la del
    //servidor; sin periodo para esa fecha devuelve vacio
    @Transactional(readOnly = true)
    public java.util.Optional<PeriodoAcademico> vigente(LocalDate fecha) {
        return buscar(fecha);
    }

    // @juan david - valida una fecha contra el periodo vigente del servidor.
    public void validarFechaEnPeriodoActual(LocalDate fecha) {
        validarFechaEnPeriodoActual(fecha, LocalDate.now());
    }

    // @juan david - valida una fecha contra el periodo vigente de una fecha de referencia.
    void validarFechaEnPeriodoActual(LocalDate fecha, LocalDate hoy) {
        PeriodoAcademico periodo = buscar(hoy)
                .orElseThrow(() -> new SolicitudReservaInvalidaException("fecha",
                        "No hay un periodo académico activo"));

        if (fecha.isBefore(periodo.getFechaInicio()) || fecha.isAfter(periodo.getFechaFin())) {
            throw new SolicitudReservaInvalidaException("fecha",
                    "Solo se pueden realizar reservas dentro del periodo académico actual ("
                            + periodo.getNombre() + ": "
                            + periodo.getFechaInicio().format(FORMATO_FECHA) + " - "
                            + periodo.getFechaFin().format(FORMATO_FECHA) + ")");
        }
    }

    // @juan david - busca el primer periodo que contiene la fecha indicada.
    private Optional<PeriodoAcademico> buscar(LocalDate fecha) {
        return periodoAcademicoRepository.findVigentes(fecha).stream().findFirst();
    }
}
