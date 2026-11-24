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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

//horario general del periodo vigente, pensado para consultar desde el móvil
//sin iniciar sesión. No filtra por usuario ni por matrícula: el filtro y la
//paginación los resuelve la base de datos y el cliente pide de 20 en 20.
@Service
public class HorarioPublicoService {

    private static final List<String> NOMBRES_DIA = List.of(
            "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo");
    //la fecha "hoy" se resuelve con la zona de la universidad, no con la del
    //servidor, para que el filtro no cambie según dónde esté desplegado.
    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    //@esteban moreno
    //pagina chica para que la primera carga del móvil no traiga demasiadas
    //clases; el máximo evita respuestas gigantes de un cliente mal configurado.
    private static final int TAMANO_DEFECTO = 20;
    private static final int TAMANO_MAXIMO = 100;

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

        //@esteban moreno
        //los filtros viajan ya normalizados: sin acentos y en minusculas para
        //que la base de datos compare igual que el filtro que antes se hacía
        //en memoria; en blanco se envía null y el dia ausente viaja como 0.
        String filtroDocente = normalizar(docente);
        String filtroAsignatura = normalizar(asignatura);
        int diaFiltro = dia == null ? 0 : dia;

        Page<FranjaAcademica> resultado = franjas.buscarPublicas(
                periodo.get().getId(), diaFiltro, texto(filtroDocente),
                texto(filtroAsignatura), PageRequest.of(pagina, tamanio));

        List<Clase> contenido = List.of();
        if (!resultado.isEmpty()) {
            //@esteban moreno
            //solo se traen las ubicaciones de la pagina devuelta y en una sola
            //consulta; las franjas sin asignacion siguen apareciendo sin salón.
            List<Integer> franjaIds = resultado.getContent().stream()
                    .map(FranjaAcademica::getId).toList();
            Map<Integer, AsignacionEspacio> porFranja = new HashMap<>();
            for (AsignacionEspacio asignacion : asignaciones.buscarPorFranjas(franjaIds))
                porFranja.putIfAbsent(asignacion.getFranja().getId(), asignacion);
            contenido = resultado.getContent().stream()
                    .map(franja -> aClase(franja, porFranja.get(franja.getId())))
                    .toList();
        }

        long total = resultado.getTotalElements();
        String mensaje = contenido.isEmpty() && total == 0
                ? "No hay clases que cumplan con los criterios seleccionados." : null;
        return new Respuesta(contenido, pagina, tamanio, total, resultado.getTotalPages(), mensaje);
    }

    //@esteban moreno
    //normaliza a minusculas sin acentos y devuelve null cuando no hay filtro,
    //que es como espera la consulta del repositorio.
    private static String texto(String normalizado) {
        return normalizado.isEmpty() ? null : normalizado.toLowerCase(Locale.ROOT);
    }

    private static String normalizar(String valor) {
        return FranjasExcel.normalizar(valor);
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
}
