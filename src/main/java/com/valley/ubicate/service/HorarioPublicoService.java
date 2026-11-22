package com.valley.ubicate.service;

import com.valley.ubicate.dto.HorarioPublicoDtos.Clase;
import com.valley.ubicate.dto.HorarioPublicoDtos.Respuesta;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

//horario general del periodo vigente, pensado para consultar desde el móvil
//sin iniciar sesión. No filtra por usuario ni por matrícula: devuelve todas las
//clases y deja que el cliente acote por docente, asignatura o día.
@Service
public class HorarioPublicoService {

    private static final List<String> NOMBRES_DIA = List.of(
            "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo");
    //la fecha "hoy" se resuelve con la zona de la universidad, no con la del
    //servidor, para que el filtro no cambie según dónde esté desplegado.
    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final int TAMANO_DEFECTO = 50;
    private static final int TAMANO_MAXIMO = 200;

    private final FranjaAcademicaRepository franjas;
    private final AsignacionEspacioRepository asignaciones;
    private final PeriodoAcademicoService periodos;

    public HorarioPublicoService(FranjaAcademicaRepository franjas,
            AsignacionEspacioRepository asignaciones, PeriodoAcademicoService periodos) {
        this.franjas = franjas;
        this.asignaciones = asignaciones;
        this.periodos = periodos;
    }

    @Transactional(readOnly = true)
    public Respuesta consultar(String docente, String asignatura, Integer diaSemana,
            Boolean hoy, Integer page, Integer size) {
        int tamanio = size == null ? TAMANO_DEFECTO : size;
        int pagina = page == null ? 0 : page;
        if (tamanio < 1 || tamanio > TAMANO_MAXIMO)
            throw new IllegalArgumentException("size debe estar entre 1 y " + TAMANO_MAXIMO);
        if (pagina < 0) throw new IllegalArgumentException("page no puede ser negativo");

        Integer dia = diaSemana;
        if (Boolean.TRUE.equals(hoy)) dia = LocalDate.now(ZONA).getDayOfWeek().getValue();
        if (dia != null && (dia < DayOfWeek.MONDAY.getValue() || dia > DayOfWeek.SUNDAY.getValue()))
            throw new IllegalArgumentException("diaSemana debe estar entre 1 y 7");

        Optional<PeriodoAcademico> periodo = periodos.vigente();
        if (periodo.isEmpty()) {
            return new Respuesta(List.of(), pagina, tamanio, 0, 0,
                    "No hay un periodo académico activo.");
        }

        Map<Integer, AsignacionEspacio> porFranja = new HashMap<>();
        for (AsignacionEspacio asignacion : asignaciones.buscarPorPeriodo(periodo.get().getId()))
            porFranja.putIfAbsent(asignacion.getFranja().getId(), asignacion);

        List<Clase> clases = new ArrayList<>();
        for (FranjaAcademica franja : franjas.buscarPorPeriodo(periodo.get().getId()))
            clases.add(aClase(franja, porFranja.get(franja.getId())));

        aplicarFiltroTexto(clases, docente, asignatura, dia);

        clases.sort(Comparator.comparingInt(Clase::diaSemana)
                .thenComparing(Clase::horaInicio)
                .thenComparing(c -> normalizar(c.asignatura()))
                .thenComparing(c -> normalizar(c.docente())));

        long total = clases.size();
        int totalPaginas = (int) ((total + tamanio - 1) / tamanio);
        int desde = pagina * tamanio;
        List<Clase> contenido = desde >= total ? List.of()
                : List.copyOf(clases.subList(desde, Math.min(desde + tamanio, (int) total)));

        String mensaje = contenido.isEmpty() && total == 0
                ? "No hay clases que cumplan con los criterios seleccionados." : null;
        return new Respuesta(contenido, pagina, tamanio, total, totalPaginas, mensaje);
    }

    private void aplicarFiltroTexto(List<Clase> clases, String docente, String asignatura, Integer dia) {
        String filtroDocente = normalizar(docente);
        if (!filtroDocente.isEmpty())
            clases.removeIf(c -> !normalizar(c.docente()).contains(filtroDocente));

        String filtroAsignatura = normalizar(asignatura);
        if (!filtroAsignatura.isEmpty())
            clases.removeIf(c -> !normalizar(c.asignatura()).contains(filtroAsignatura)
                    && !normalizar(c.asignaturaCodigo()).contains(filtroAsignatura));

        if (dia != null) {
            int diaFinal = dia;
            clases.removeIf(c -> c.diaSemana() != diaFinal);
        }
    }

    private Clase aClase(FranjaAcademica franja, AsignacionEspacio asignacion) {
        Grupo grupo = franja.getGrupo();
        var espacio = asignacion == null ? null : asignacion.getEspacio();
        var piso = espacio == null ? null : espacio.getPiso();

        return new Clase(
                franja.getDiaSemana(),
                NOMBRES_DIA.get(franja.getDiaSemana() - 1),
                franja.getHoraInicio(),
                franja.getHoraFin(),
                franja.getFranja(),
                grupo.getAsignatura().getNombre(),
                grupo.getAsignatura().getCodigo(),
                grupo.getId(),
                grupo.getNumeroGrupo(),
                grupo.getCodigo(),
                grupo.getDocente().getNombre(),
                espacio == null ? null : espacio.getSede().getNombre(),
                espacio == null ? null : espacio.getCodigo(),
                piso == null || piso.getBloque() == null ? null : piso.getBloque().getNombre(),
                piso == null ? null : piso.getNumero(),
                grupo.getModalidad(),
                grupo.getPeriodo().getNombre());
    }

    private static String normalizar(String valor) {
        return FranjasExcel.normalizar(valor);
    }
}
