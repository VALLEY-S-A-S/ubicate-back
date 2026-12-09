package com.valley.ubicate.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.DiaHorarioResponse;
import com.valley.ubicate.dto.EspacioHorarioResponse;
import com.valley.ubicate.dto.FranjaHorariaResponse;
import com.valley.ubicate.dto.HorarioResponse;
import com.valley.ubicate.dto.OcupacionHorarioResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.BloqueRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.PisoRepository;
import com.valley.ubicate.repository.TipoEspacioRepository;

/**
 * @lady vidal
 * Servicio encargado de construir el horario semanal de asignaciones del
 * campus, es decir, el horario institucional fijo que define secretaria
 * academica. Se encarga de aplicar los filtros combinables (sede, bloque, piso,
 * tipo, nombre del espacio, docente y asignatura), generar los dias y las
 * franjas horarias (eje horizontal) y agrupar las asignaciones de cada espacio
 * (eje vertical). Las reservas individuales de usuarios no forman parte de
 * este horario maestro.
 */
@Service
public class HorarioService {

    private static final LocalTime HORA_INICIO_DEFECTO = LocalTime.of(7, 0);
    private static final LocalTime HORA_FIN_DEFECTO = LocalTime.of(22, 0);
    private static final int MINUTOS_POR_FRANJA = 60;
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final int ULTIMO_DIA_SEMANA = 6;
    private static final List<String> NOMBRES_DIA = List.of(
            "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado");

    //@lady vidal
    //orden estable del eje vertical: bloque, piso y nombre. Evita que la
    //parrilla cambie de orden entre consultas y facilita comparar filtros.
    private static final Comparator<Espacio> ORDEN_ESPACIOS = Comparator
            .comparing((Espacio e) -> e.getPiso() != null
                    ? e.getPiso().getBloque().getNombre() : null,
                    Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
            .thenComparing(e -> e.getPiso() != null ? e.getPiso().getNumero() : null,
                    Comparator.nullsLast(Integer::compareTo))
            .thenComparing(Espacio::getNombre, String.CASE_INSENSITIVE_ORDER);

    private final EspacioRepository espacioRepository;
    private final AsignacionEspacioRepository asignacionEspacioRepository;
    private final TipoEspacioRepository tipoEspacioRepository;
    private final PisoRepository pisoRepository;
    private final BloqueRepository bloqueRepository;
    private final SedeService sedeService;
    private final DisponibilidadEspacioService disponibilidad;

    public HorarioService(EspacioRepository espacioRepository,
            AsignacionEspacioRepository asignacionEspacioRepository,
            TipoEspacioRepository tipoEspacioRepository,
            PisoRepository pisoRepository,
            BloqueRepository bloqueRepository,
            SedeService sedeService,
            DisponibilidadEspacioService disponibilidad) {
        this.espacioRepository = espacioRepository;
        this.asignacionEspacioRepository = asignacionEspacioRepository;
        this.tipoEspacioRepository = tipoEspacioRepository;
        this.pisoRepository = pisoRepository;
        this.bloqueRepository = bloqueRepository;
        this.sedeService = sedeService;
        this.disponibilidad = disponibilidad;
    }

    //@lady vidal
    //consulta el horario semanal (lunes a sabado) de una sede para la semana
    //que contiene la fecha indicada y un rango de horas. Los filtros son
    //opcionales y combinables. Si no coinciden con ningun espacio se responde
    //200 con una lista vacia y un mensaje, mientras que si la sede o un filtro
    //referencian datos inexistentes se responde 404.
    @Transactional(readOnly = true)
    public HorarioResponse consultar(Integer sedeId, Integer tipoEspacioId, Integer pisoId,
            Integer bloqueId, String q, String docente, String asignatura,
            LocalDate fecha, LocalTime horaInicio, LocalTime horaFin) {

        Sede sede = sedeService.resolverSede(sedeId);
        validarFiltros(tipoEspacioId, pisoId, bloqueId);

        LocalDate referencia = fecha != null ? fecha : LocalDate.now();
        LocalDate lunes = referencia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate sabado = lunes.plusDays(ULTIMO_DIA_SEMANA - 1);

        LocalTime inicio = horaInicio != null ? horaInicio : HORA_INICIO_DEFECTO;
        LocalTime fin = horaFin != null ? horaFin : HORA_FIN_DEFECTO;

        if (!inicio.isBefore(fin)) {
            throw new IllegalArgumentException("horaInicio debe ser anterior a horaFin");
        }

        if (!espacioRepository.existsBySedeId(sede.getId())) {
            throw new RecursoNoEncontradoException("No hay espacios en el sistema");
        }

        List<DiaHorarioResponse> dias = construirDias(lunes);
        List<FranjaHorariaResponse> franjas = construirFranjas(inicio, fin);

        String filtroEspacio = normalizar(q);
        String filtroDocente = normalizar(docente);
        String filtroAsignatura = normalizar(asignatura);

        List<Espacio> espacios = new ArrayList<>(espacioRepository.filtrarEspaciosParaHorario(
                sede.getId(), tipoEspacioId, pisoId, bloqueId, filtroEspacio));
        //@lady vidal
        //se ordena en memoria para que el eje vertical siempre muestre los
        //espacios en el mismo orden (bloque, piso y nombre)
        espacios.sort(ORDEN_ESPACIOS);

        if (espacios.isEmpty()) {
            return armarRespuesta(sede, lunes, sabado, inicio, fin, dias, franjas,
                    List.of(), "No existen espacios que cumplan con los criterios seleccionados");
        }

        Map<Integer, List<OcupacionHorarioResponse>> ocupacionesPorEspacio =
                buscarOcupaciones(espacios, lunes, sabado, inicio, fin,
                        filtroDocente, filtroAsignatura);

        //@lady vidal
        //cuando se filtra por docente o asignatura solo tienen sentido los
        //espacios que tienen al menos una asignacion que cumple el filtro.
        if (filtroDocente != null || filtroAsignatura != null) {
            espacios = espacios.stream()
                    .filter(espacio -> ocupacionesPorEspacio.containsKey(espacio.getId()))
                    .toList();
        }

        if (espacios.isEmpty()) {
            return armarRespuesta(sede, lunes, sabado, inicio, fin, dias, franjas,
                    List.of(), "No existen espacios que cumplan con los criterios seleccionados");
        }

        List<EspacioHorarioResponse> filas = espacios.stream()
                .map(espacio -> toEspacioHorario(espacio,
                        ocupacionesPorEspacio.getOrDefault(espacio.getId(), List.of())))
                .toList();

        return armarRespuesta(sede, lunes, sabado, inicio, fin, dias, franjas, filas, null);
    }

    //@lady vidal
    //valida que los filtros que referencian entidades existan para responder
    //404 en vez de un horario vacio cuando el id no es valido.
    private void validarFiltros(Integer tipoEspacioId, Integer pisoId, Integer bloqueId) {
        if (tipoEspacioId != null && !tipoEspacioRepository.existsById(tipoEspacioId)) {
            throw new RecursoNoEncontradoException("Tipo de espacio no encontrado");
        }
        if (pisoId != null && !pisoRepository.existsById(pisoId)) {
            throw new RecursoNoEncontradoException("Piso no encontrado");
        }
        if (bloqueId != null && !bloqueRepository.existsById(bloqueId)) {
            throw new RecursoNoEncontradoException("Bloque no encontrado");
        }
    }

    //@lady vidal
    //busca las asignaciones academicas de la semana para todos los espacios
    //consultados y las agrupa por espacio. Solo se incluyen asignaciones
    //institucionales vigentes en el dia concreto de la semana, no reservas.
    private Map<Integer, List<OcupacionHorarioResponse>> buscarOcupaciones(
            List<Espacio> espacios, LocalDate lunes, LocalDate sabado,
            LocalTime inicio, LocalTime fin, String docente, String asignatura) {

        List<Integer> ids = espacios.stream().map(Espacio::getId).toList();
        Map<Integer, List<OcupacionHorarioResponse>> ocupaciones = new HashMap<>();

        //@lady vidal
        //la consulta trae las asignaciones que se solapan con la semana; luego
        //se valida la vigencia contra la fecha exacta de cada dia para no
        //dibujar una asignacion que aun no regia o ya habia terminado.
        for (AsignacionEspacio asignacion : asignacionEspacioRepository
                .findAsignacionesSemana(ids, lunes, sabado, inicio, fin, docente, asignatura)) {

            LocalDate fechaDia = lunes.plusDays(asignacion.getFranja().getDiaSemana() - 1);
            if (fechaDia.isBefore(asignacion.getVigenteDesde())
                    || fechaDia.isAfter(asignacion.getVigenteHasta())) {
                continue;
            }

            //@HU-25 - la clase se dibuja en el salón efectivo de su fecha:
            //si hay un cambio puntual vigente la ocupación pasa a la fila del
            //salón nuevo; el habitual deja de mostrarla ese día.
            Espacio efectivo = espacioEfectivo(asignacion, fechaDia);
            agregarOcupacion(ocupaciones, efectivo.getId(),
                    toOcupacion(asignacion, inicio, fin));
        }

        ocupaciones.values().forEach(lista -> lista.sort(
                Comparator.comparing(OcupacionHorarioResponse::getDiaSemana)
                        .thenComparing(OcupacionHorarioResponse::getHoraInicio)));

        return ocupaciones;
    }

    //@lady vidal
    //agrega la ocupacion solo si su franja tiene interseccion real con la
    //ventana consultada
    private void agregarOcupacion(Map<Integer, List<OcupacionHorarioResponse>> ocupaciones,
            Integer espacioId, OcupacionHorarioResponse ocupacion) {
        if (ocupacion != null) {
            ocupaciones.computeIfAbsent(espacioId, k -> new ArrayList<>()).add(ocupacion);
        }
    }

    private Espacio espacioEfectivo(AsignacionEspacio asignacion, LocalDate fechaDia) {
        Espacio efectivo = disponibilidad.espacioEfectivo(
                asignacion.getFranja(), fechaDia, asignacion);
        return efectivo == null ? asignacion.getEspacio() : efectivo;
    }

    //@lady vidal
    //genera las columnas del eje horizontal con los dias de la semana
    private List<DiaHorarioResponse> construirDias(LocalDate lunes) {
        List<DiaHorarioResponse> dias = new ArrayList<>();
        for (int i = 0; i < ULTIMO_DIA_SEMANA; i++) {
            LocalDate fechaDia = lunes.plusDays(i);
            dias.add(DiaHorarioResponse.builder()
                    .diaSemana(i + 1)
                    .nombre(NOMBRES_DIA.get(i))
                    .fecha(fechaDia)
                    .build());
        }
        return dias;
    }

    //@lady vidal
    //genera las franjas horarias en intervalos de una hora. Si el rango no es
    //multiplo de una hora, la ultima franja se recorta hasta horaFin.
    private List<FranjaHorariaResponse> construirFranjas(LocalTime inicio, LocalTime fin) {
        List<FranjaHorariaResponse> franjas = new ArrayList<>();
        LocalTime actual = inicio;

        while (actual.isBefore(fin)) {
            LocalTime siguiente = actual.plusMinutes(MINUTOS_POR_FRANJA);
            if (siguiente.isAfter(fin)) {
                siguiente = fin;
            }
            franjas.add(FranjaHorariaResponse.builder()
                    .horaInicio(actual)
                    .horaFin(siguiente)
                    .etiqueta(actual.format(FORMATO_HORA) + " - " + siguiente.format(FORMATO_HORA))
                    .build());
            actual = siguiente;
        }

        return franjas;
    }

    private HorarioResponse armarRespuesta(Sede sede, LocalDate lunes, LocalDate sabado,
            LocalTime inicio, LocalTime fin, List<DiaHorarioResponse> dias,
            List<FranjaHorariaResponse> franjas, List<EspacioHorarioResponse> espacios,
            String mensaje) {
        return HorarioResponse.builder()
                .sedeId(sede.getId())
                .sedeNombre(sede.getNombre())
                .fechaInicioSemana(lunes)
                .fechaFinSemana(sabado)
                .horaInicio(inicio)
                .horaFin(fin)
                .dias(dias)
                .franjas(franjas)
                .espacios(espacios)
                .mensaje(mensaje)
                .build();
    }

    //@lady vidal
    //mapea el espacio y su ubicacion para que el administrador pueda consultar
    //la informacion del espacio directamente desde la fila del horario
    private EspacioHorarioResponse toEspacioHorario(Espacio espacio,
            List<OcupacionHorarioResponse> ocupaciones) {

        EspacioHorarioResponse.EspacioHorarioResponseBuilder builder =
                EspacioHorarioResponse.builder()
                        .id(espacio.getId())
                        .codigo(espacio.getCodigo())
                        .nombre(espacio.getNombre())
                        .estado(espacio.getEstado() == null ? null : espacio.getEstado().name())
                        .tipoEspacioId(espacio.getTipoEspacio().getId())
                        .tipoEspacioNombre(espacio.getTipoEspacio().getNombre())
                        .ocupaciones(ocupaciones);

        if (espacio.getPiso() != null) {
            builder.pisoId(espacio.getPiso().getId())
                    .pisoNumero(espacio.getPiso().getNumero())
                    .bloqueId(espacio.getPiso().getBloque().getId())
                    .bloqueNombre(espacio.getPiso().getBloque().getNombre());
        }

        return builder.build();
    }

    //@lady vidal
    //mapea la asignacion recortando su franja a la ventana consultada
    private OcupacionHorarioResponse toOcupacion(AsignacionEspacio asignacion,
            LocalTime inicioVentana, LocalTime finVentana) {
        FranjaAcademica franja = asignacion.getFranja();
        Grupo grupo = franja.getGrupo();

        LocalTime inicioEfectivo = franja.getHoraInicio().isBefore(inicioVentana)
                ? inicioVentana : franja.getHoraInicio();
        LocalTime finEfectivo = franja.getHoraFin().isAfter(finVentana)
                ? finVentana : franja.getHoraFin();

        if (!inicioEfectivo.isBefore(finEfectivo)) {
            return null;
        }

        return OcupacionHorarioResponse.builder()
                .id(asignacion.getId())
                .franjaId(franja.getId())
                .tipo("ASIGNACION")
                .diaSemana(franja.getDiaSemana())
                .horaInicio(inicioEfectivo)
                .horaFin(finEfectivo)
                .titulo(grupo.getAsignatura() != null
                        ? grupo.getAsignatura().getNombre()
                        : "Asignación académica")
                .descripcion(grupo.getCodigo())
                .asignaturaCodigo(grupo.getAsignatura() != null
                        ? grupo.getAsignatura().getCodigo()
                        : null)
                .grupoCodigo(grupo.getCodigo())
                .docenteNombre(grupo.getDocente() != null ? grupo.getDocente().getNombre() : null)
                                // @lady vidal - fallback a código cuando import dejó nombre de programa nulo (no cambia JSON)
                .programaNombre(grupo.getPrograma() != null
                        ? (grupo.getPrograma().getNombre() != null
                            ? grupo.getPrograma().getNombre()
                            : grupo.getPrograma().getCodigo())
                        : null)
                .build();
    }

    //@lady vidal
    //normaliza los filtros de texto: recorta espacios y convierte vacio en null
    private String normalizar(String valor) {
        if (valor == null) {
            return null;
        }
        String limpio = valor.trim();
        return limpio.isEmpty() ? null : limpio;
    }

}
