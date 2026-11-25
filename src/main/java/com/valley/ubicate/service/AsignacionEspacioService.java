package com.valley.ubicate.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.AsignacionCambioRequest;
import com.valley.ubicate.dto.GuardarAsignacionesRequest;
import com.valley.ubicate.dto.GuardarAsignacionesResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

//aplica en una sola transaccion los cambios pendientes del modulo de
//asignaciones: elimina las asignaciones devueltas al panel izquierdo y crea
//las franjas que se soltaron en el horario derecho.
@Service
public class AsignacionEspacioService {

    private final AsignacionEspacioRepository asignacionEspacioRepository;
    private final FranjaAcademicaRepository franjaAcademicaRepository;
    private final EspacioRepository espacioRepository;
    private final UsuarioRepository usuarioRepository;
    private final PeriodoAcademicoService periodoAcademicoService;
    private final DisponibilidadEspacioService disponibilidad;

    public AsignacionEspacioService(AsignacionEspacioRepository asignacionEspacioRepository,
            FranjaAcademicaRepository franjaAcademicaRepository,
            EspacioRepository espacioRepository,
            UsuarioRepository usuarioRepository,
            PeriodoAcademicoService periodoAcademicoService,
            DisponibilidadEspacioService disponibilidad) {
        this.asignacionEspacioRepository = asignacionEspacioRepository;
        this.franjaAcademicaRepository = franjaAcademicaRepository;
        this.espacioRepository = espacioRepository;
        this.usuarioRepository = usuarioRepository;
        this.periodoAcademicoService = periodoAcademicoService;
        this.disponibilidad = disponibilidad;
    }

    @Transactional
    public GuardarAsignacionesResponse guardar(GuardarAsignacionesRequest request,
            String correoAdministrador) {

        List<AsignacionCambioRequest> crear = request.getCrear() != null
                ? request.getCrear() : List.of();
        List<Integer> eliminar = request.getEliminar() != null
                ? new ArrayList<>(new LinkedHashSet<>(request.getEliminar()))
                : List.of();

        if (crear.isEmpty() && eliminar.isEmpty()) {
            throw new IllegalArgumentException("No hay cambios para guardar");
        }

        PeriodoAcademico periodo = periodoAcademicoService.obtenerActual();
        Usuario administrador = usuarioRepository
                .findByCorreoInstitucional(correoAdministrador)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Usuario administrador no encontrado"));

        int eliminadas = eliminarAsignaciones(eliminar, periodo);
        int creadas = crearAsignaciones(crear, periodo, administrador);

        return GuardarAsignacionesResponse.builder()
                .creadas(creadas)
                .eliminadas(eliminadas)
                .mensaje("Cambios guardados")
                .build();
    }

    private int eliminarAsignaciones(List<Integer> ids, PeriodoAcademico periodo) {
        int eliminadas = 0;

        for (Integer id : ids) {
            if (id == null) {
                throw new IllegalArgumentException("El id de la asignación es obligatorio");
            }

            AsignacionEspacio asignacion = asignacionEspacioRepository.findById(id)
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "Asignación no encontrada"));

            validarPeriodo(asignacion.getFranja(), periodo);
            asignacionEspacioRepository.delete(asignacion);
            eliminadas++;
        }

        return eliminadas;
    }

    private int crearAsignaciones(List<AsignacionCambioRequest> cambios,
            PeriodoAcademico periodo, Usuario administrador) {
        Set<Integer> franjasEnSolicitud = new HashSet<>();
        int creadas = 0;

        for (AsignacionCambioRequest cambio : cambios) {
            if (cambio == null || cambio.getFranjaId() == null || cambio.getEspacioId() == null) {
                throw new IllegalArgumentException("La franja y el espacio son obligatorios");
            }

            Integer franjaId = cambio.getFranjaId();
            Integer espacioId = cambio.getEspacioId();

            if (!franjasEnSolicitud.add(franjaId)) {
                throw new IllegalArgumentException("La franja está repetida en la solicitud");
            }

            FranjaAcademica franja = franjaAcademicaRepository.findById(franjaId)
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "Franja académica no encontrada"));
            validarPeriodo(franja, periodo);

            if (asignacionEspacioRepository.existsByFranjaId(franjaId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "La franja ya tiene un espacio asignado");
            }

            Espacio espacio = espacioRepository.findById(espacioId)
                    .orElseThrow(() -> new RecursoNoEncontradoException(
                            "Espacio no encontrado"));

            if (espacio.getEstado() != EstadoEspacio.DISPONIBLE) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El espacio no está disponible para asignación");
            }

            //@HU-25 - se toma el candado del salón y se consulta el validador
            //compartido (clases, reservas y doble bloqueo) para que una
            //asignación no entre en un hueco ya tomado por otra operación.
            LocalDate fechaReferencia = DisponibilidadEspacioService
                    .proximaFechaConDia(LocalDate.now(), franja.getDiaSemana());
            espacioRepository.bloquearPorIds(List.of(espacioId));
            if (!disponibilidad.ocupados(List.of(espacioId), fechaReferencia,
                    franja.getHoraInicio(), franja.getHoraFin()).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "El espacio ya está ocupado en ese día y horario");
            }

            AsignacionEspacio asignacion = AsignacionEspacio.builder()
                    .franja(franja)
                    .espacio(espacio)
                    .asignadoPor(administrador)
                    .vigenteDesde(periodo.getFechaInicio())
                    .vigenteHasta(periodo.getFechaFin())
                    .build();

            asignacionEspacioRepository.save(asignacion);
            creadas++;
        }

        return creadas;
    }

    private void validarPeriodo(FranjaAcademica franja, PeriodoAcademico periodo) {
        if (franja.getGrupo() == null || franja.getGrupo().getPeriodo() == null
                || !periodo.getId().equals(franja.getGrupo().getPeriodo().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Solo se pueden modificar asignaciones del periodo académico actual");
        }
    }
}
