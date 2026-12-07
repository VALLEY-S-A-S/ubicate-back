package com.valley.ubicate.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.AsignacionCandidatoDtos;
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

            //@HU-25 - se toma el candado del salón y se revisan los bloqueos
            //duros (reservas y cambios puntuales). Las clases del horario
            //oficial no impiden la asignación: pueden solaparse en un mismo
            //espacio.
            LocalDate fechaReferencia = DisponibilidadEspacioService
                    .proximaFechaConDia(LocalDate.now(), franja.getDiaSemana());
            espacioRepository.bloquearPorIds(List.of(espacioId));
            if (!disponibilidad.bloqueosNoAcademicos(List.of(espacioId), fechaReferencia,
                    franja.getHoraInicio(), franja.getHoraFin(), null).isEmpty()) {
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

    //@HU-25 - candidatos del selector "Cambiar espacio" para una franja del
    //horario oficial: separa los salones LIBRE de los que ya tienen otra clase
    //(SOLAPAMIENTO_ACADEMICO, seleccionable pero no libre) y omite los
    //deshabilitados y los bloqueados por reserva o cambio puntual.
    @Transactional(readOnly = true)
    public AsignacionCandidatoDtos.Candidatos candidatos(Integer franjaId, Integer sedeId,
            String correoAdministrador) {
        if (franjaId == null || sedeId == null) {
            throw new IllegalArgumentException("La franja y la sede son obligatorias");
        }
        PeriodoAcademico periodo = periodoAcademicoService.obtenerActual();
        usuarioRepository.findByCorreoInstitucional(correoAdministrador)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Usuario administrador no encontrado"));
        FranjaAcademica franja = franjaAcademicaRepository.findById(franjaId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "Franja académica no encontrada"));
        validarPeriodo(franja, periodo);

        LocalDate fecha = DisponibilidadEspacioService
                .proximaFechaConDia(LocalDate.now(), franja.getDiaSemana());
        List<Espacio> espacios = new ArrayList<>(espacioRepository
                .filtrarEspaciosParaHorario(sedeId, null, null, null, null));
        espacios.sort(Comparator.comparing(Espacio::getNombre,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        List<Integer> ids = espacios.stream().map(Espacio::getId).toList();

        Set<Integer> bloqueados = disponibilidad.bloqueosNoAcademicos(
                ids, fecha, franja.getHoraInicio(), franja.getHoraFin(), franja.getId());
        Map<Integer, List<AsignacionEspacio>> solapadas = asignacionEspacioRepository
                .findClasesSolapadas(ids, fecha, franja.getDiaSemana(),
                        franja.getHoraInicio(), franja.getHoraFin(), franja.getId())
                .stream().collect(Collectors.groupingBy(a -> a.getEspacio().getId()));

        List<AsignacionCandidatoDtos.CandidatoEspacio> candidatos = new ArrayList<>();
        for (Espacio espacio : espacios) {
            if (espacio.getEstado() != EstadoEspacio.DISPONIBLE
                    || bloqueados.contains(espacio.getId())) {
                continue;
            }
            List<AsignacionCandidatoDtos.ConflictoClase> conflictos = solapadas
                    .getOrDefault(espacio.getId(), List.of()).stream()
                    .map(AsignacionEspacioService::aConflicto)
                    .toList();
            candidatos.add(new AsignacionCandidatoDtos.CandidatoEspacio(
                    espacio.getId(), espacio.getCodigo(), espacio.getNombre(),
                    espacio.getTipoEspacio() == null ? null : espacio.getTipoEspacio().getNombre(),
                    espacio.getPiso() == null || espacio.getPiso().getBloque() == null
                            ? null : espacio.getPiso().getBloque().getNombre(),
                    espacio.getPiso() == null ? null : espacio.getPiso().getNumero(),
                    conflictos.isEmpty() ? "LIBRE" : "SOLAPAMIENTO_ACADEMICO",
                    conflictos));
        }
        return new AsignacionCandidatoDtos.Candidatos(franjaId, fecha,
                franja.getDiaSemana(), franja.getHoraInicio(), franja.getHoraFin(),
                candidatos);
    }

    private static AsignacionCandidatoDtos.ConflictoClase aConflicto(AsignacionEspacio a) {
        var grupo = a.getFranja().getGrupo();
        return new AsignacionCandidatoDtos.ConflictoClase(
                a.getFranja().getId(),
                grupo.getAsignatura().getNombre(),
                grupo.getAsignatura().getCodigo(),
                grupo.getCodigo(),
                grupo.getDocente().getNombre(),
                a.getFranja().getDiaSemana(),
                a.getFranja().getHoraInicio(),
                a.getFranja().getHoraFin());
    }

    private void validarPeriodo(FranjaAcademica franja, PeriodoAcademico periodo) {
        if (franja.getGrupo() == null || franja.getGrupo().getPeriodo() == null
                || !periodo.getId().equals(franja.getGrupo().getPeriodo().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Solo se pueden modificar asignaciones del periodo académico actual");
        }
    }
}
