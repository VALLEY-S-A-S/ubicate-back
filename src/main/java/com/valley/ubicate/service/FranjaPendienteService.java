package com.valley.ubicate.service;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.FranjaPendienteResponse;
import com.valley.ubicate.dto.FranjasPendientesResponse;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.FranjaAcademicaRepository;

//consulta las franjas academicas del periodo actual que todavia no tienen
//un espacio asignado. La informacion academica no se modifica desde aqui:
//solo se lista y se filtra.
@Service
public class FranjaPendienteService {

    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final List<String> NOMBRES_DIA = List.of(
            "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado");
    private static final int ULTIMO_DIA_SEMANA = 6;

    private final FranjaAcademicaRepository franjaAcademicaRepository;
    private final PeriodoAcademicoService periodoAcademicoService;

    public FranjaPendienteService(FranjaAcademicaRepository franjaAcademicaRepository,
            PeriodoAcademicoService periodoAcademicoService) {
        this.franjaAcademicaRepository = franjaAcademicaRepository;
        this.periodoAcademicoService = periodoAcademicoService;
    }

    @Transactional(readOnly = true)
    public FranjasPendientesResponse consultar(String docente, String asignatura,
            String grupo, String programa, Integer diaSemana,
            LocalTime horaInicio, LocalTime horaFin) {

        validarFiltros(diaSemana, horaInicio, horaFin);

        PeriodoAcademico periodo = periodoAcademicoService.obtenerActual();
        Integer diaFiltro = diaSemana != null ? diaSemana : 0;
        LocalTime inicioFiltro = horaInicio != null ? horaInicio : LocalTime.MIN;
        LocalTime finFiltro = horaFin != null ? horaFin : LocalTime.of(23, 59, 59);

        List<FranjaAcademica> pendientes = franjaAcademicaRepository.buscarCandidatasPendientes(
                        periodo.getId(), normalizar(docente), normalizar(asignatura),
                        normalizar(grupo), normalizar(programa), diaFiltro, inicioFiltro, finFiltro)
                .stream()
                //PAT=SI se importa como modalidad VIRTUAL: no hay salón que
                //asignar aunque la franja no tenga una asignación_espacio.
                .filter(f -> f.getGrupo() == null
                        || !"VIRTUAL".equalsIgnoreCase(f.getGrupo().getModalidad()))
                .toList();

        List<FranjaPendienteResponse> franjas = pendientes.stream()
                .map(this::toResponse)
                .toList();

        return armarRespuesta(periodo, franjas,
                franjas.isEmpty()
                        ? "No hay franjas pendientes que cumplan con los criterios seleccionados"
                        : null);
    }

    private FranjaPendienteResponse toResponse(FranjaAcademica franja) {
        Grupo grupo = franja.getGrupo();
        Asignatura asignatura = grupo != null ? grupo.getAsignatura() : null;
        Usuario docente = grupo != null ? grupo.getDocente() : null;
        PeriodoAcademico periodo = grupo != null ? grupo.getPeriodo() : null;
        Integer diaSemana = franja.getDiaSemana();

        return FranjaPendienteResponse.builder()
                .id(franja.getId())
                .diaSemana(diaSemana)
                .diaNombre(diaSemana != null && diaSemana >= 1 && diaSemana <= ULTIMO_DIA_SEMANA
                        ? NOMBRES_DIA.get(diaSemana - 1)
                        : null)
                .horaInicio(franja.getHoraInicio())
                .horaFin(franja.getHoraFin())
                .etiqueta(etiqueta(franja))
                .docenteId(docente != null ? docente.getId() : null)
                .docenteNombre(docente != null ? docente.getNombre() : null)
                .asignaturaId(asignatura != null ? asignatura.getId() : null)
                .asignaturaCodigo(asignatura != null ? asignatura.getCodigo() : null)
                .asignaturaNombre(asignatura != null ? asignatura.getNombre() : null)
                .grupoId(grupo != null ? grupo.getId() : null)
                .grupoCodigo(grupo != null ? grupo.getCodigo() : null)
                .programaId(grupo != null && grupo.getPrograma() != null
                        ? grupo.getPrograma().getId() : null)
                                // @lady vidal - fallback a código cuando import dejó nombre de programa nulo (no cambia JSON)
                .programaNombre(grupo != null && grupo.getPrograma() != null
                        ? (grupo.getPrograma().getNombre() != null
                            ? grupo.getPrograma().getNombre()
                            : grupo.getPrograma().getCodigo())
                        : null)
                .periodoId(periodo != null ? periodo.getId() : null)
                .periodoNombre(periodo != null ? periodo.getNombre() : null)
                .estado("PENDIENTE")
                .build();
    }

    private String etiqueta(FranjaAcademica franja) {
        if (franja.getHoraInicio() == null || franja.getHoraFin() == null) {
            return null;
        }
        return franja.getHoraInicio().format(FORMATO_HORA) + " - "
                + franja.getHoraFin().format(FORMATO_HORA);
    }

    private FranjasPendientesResponse armarRespuesta(PeriodoAcademico periodo,
            List<FranjaPendienteResponse> franjas, String mensaje) {
        return FranjasPendientesResponse.builder()
                .periodoId(periodo != null ? periodo.getId() : null)
                .periodoNombre(periodo != null ? periodo.getNombre() : null)
                .franjas(franjas)
                .mensaje(mensaje)
                .build();
    }

    private void validarFiltros(Integer diaSemana, LocalTime horaInicio, LocalTime horaFin) {
        if (diaSemana != null && (diaSemana < 1 || diaSemana > ULTIMO_DIA_SEMANA)) {
            throw new IllegalArgumentException("diaSemana debe estar entre 1 y 6");
        }
        if (horaInicio != null && horaFin != null && !horaInicio.isBefore(horaFin)) {
            throw new IllegalArgumentException("horaInicio debe ser anterior a horaFin");
        }
    }

    private String normalizar(String valor) {
        if (valor == null) {
            return null;
        }
        String limpio = valor.trim();
        return limpio.isEmpty() ? null : limpio;
    }
}
