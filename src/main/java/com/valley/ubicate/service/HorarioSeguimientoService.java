package com.valley.ubicate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.HorarioSeguimientoDtos.HorarioMiosResponse;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SeguimientoRequest;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SeguimientoResponse;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SesionMia;
import com.valley.ubicate.enums.EstadoSesionHorario;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.Matricula;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.GrupoRepository;
import com.valley.ubicate.repository.MatriculaRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

//@esteban moreno
//pantalla "mis horarios": el estudiante guarda los grupos que quiere seguir
//(filas en matricula) y cualquier usuario con rol estudiantil o docente
//consulta su propio horario del dia con el estado temporal de cada sesion
@Service
public class HorarioSeguimientoService {

    private static final List<String> NOMBRES_DIA = List.of(
            "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo");
    //la fecha y hora actuales se resuelven con la zona de la universidad para
    //que "hoy" y el estado EN_CURSO no cambien segun donde este el servidor
    private static final ZoneId ZONA = ZoneId.of("America/Bogota");

    private final MatriculaRepository matriculas;
    private final GrupoRepository grupos;
    private final FranjaAcademicaRepository franjas;
    private final AsignacionEspacioRepository asignaciones;
    private final PeriodoAcademicoService periodos;
    private final UsuarioRepository usuarios;
    private final DisponibilidadEspacioService disponibilidad;
    private final Clock clock;

    //@esteban moreno
    //inyeccion de dependencias por constructor: repositorios para leer y
    //escribir la seleccion, el servicio de periodos para el vigente y el
    //clock para poder fijar la hora en las pruebas
    public HorarioSeguimientoService(MatriculaRepository matriculas,
            GrupoRepository grupos, FranjaAcademicaRepository franjas,
            AsignacionEspacioRepository asignaciones, PeriodoAcademicoService periodos,
            UsuarioRepository usuarios, DisponibilidadEspacioService disponibilidad,
            Clock clock) {
        this.matriculas = matriculas;
        this.grupos = grupos;
        this.franjas = franjas;
        this.asignaciones = asignaciones;
        this.periodos = periodos;
        this.usuarios = usuarios;
        this.disponibilidad = disponibilidad;
        this.clock = clock;
    }

    //@esteban moreno
    //reemplaza la lista de grupos que sigue el estudiante autenticado en el
    //periodo vigente: valida primero la lista completa (ids existentes en el
    //periodo, sin nulos ni repetidos), luego borra lo que quedo fuera y agrega
    //lo que falto, todo en una transaccion; [] deja de seguir todos y las
    //filas de otros periodos no se tocan; responde con la seleccion persistida
    @Transactional
    public SeguimientoResponse actualizarSeguimiento(String correoUsuario, SeguimientoRequest request) {
        Set<Integer> pedidos = validarGrupos(request);

        Usuario estudiante = buscarUsuario(correoUsuario);
        if (!RolesUsuario.HORARIOS_SEGUIMIENTO.contains(rolDe(estudiante))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Solo los estudiantes pueden guardar grupos de seguimiento.");
        }

        LocalDate hoy = LocalDate.now(clock.withZone(ZONA));
        Optional<PeriodoAcademico> periodo = periodos.vigente(hoy);
        if (periodo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No hay un periodo académico activo");
        }
        Integer periodoId = periodo.get().getId();

        List<Integer> actuales = matriculas.findGruposSeguidos(estudiante.getId(), periodoId);
        List<Grupo> existentes = pedidos.isEmpty() ? List.of()
                : grupos.buscarEnPeriodo(periodoId, pedidos);

        Set<Integer> validos = new HashSet<>();
        for (Grupo grupo : existentes) validos.add(grupo.getId());
        if (validos.size() != pedidos.size()) {
            Set<Integer> noEncontrados = new HashSet<>(pedidos);
            noEncontrados.removeAll(validos);
            throw new IllegalArgumentException(
                    "Grupos no encontrados en el periodo vigente: " + noEncontrados);
        }

        Set<Integer> actualesSet = new HashSet<>(actuales);
        Set<Integer> aEliminar = new HashSet<>(actuales);
        aEliminar.removeAll(pedidos);
        if (!aEliminar.isEmpty()) {
            matriculas.eliminarSeguimiento(estudiante.getId(), periodoId, aEliminar);
        }

        List<Matricula> nuevas = new ArrayList<>();
        for (Grupo grupo : existentes) {
            if (!actualesSet.contains(grupo.getId())) {
                nuevas.add(Matricula.builder().grupo(grupo).estudiante(estudiante).build());
            }
        }
        if (!nuevas.isEmpty()) {
            matriculas.saveAll(nuevas);
        }

        List<Integer> persistidos = List.copyOf(pedidos);
        return new SeguimientoResponse(persistidos, persistidos.size());
    }

    //@esteban moreno
    //devuelve el horario propio del dia (por defecto hoy en Bogota) del
    //usuario autenticado: el estudiante ve las franjas de los grupos que
    //sigue y el docente las de sus propios grupos, ambos con el estado
    //temporal de cada sesion; si no hay periodo la respuesta sale vacia
    public HorarioMiosResponse consultarMios(String correoUsuario, Integer diaSemana) {
        return consultarMios(correoUsuario, diaSemana, null);
    }

    //@HU-25 - variante con fecha concreta: el servidor resuelve la fecha sobre
    //la que se aplican los cambios puntuales vigentes. Sin fecha, un dia
    //explicito se resuelve como su proxima ocurrencia y sin nada se usa hoy.
    @Transactional(readOnly = true)
    public HorarioMiosResponse consultarMios(String correoUsuario, Integer diaSemana, LocalDate fecha) {
        Usuario usuario = buscarUsuario(correoUsuario);
        String rol = rolDe(usuario);
        if (!RolesUsuario.HORARIOS_MIOS.contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No tienes permisos para consultar este horario.");
        }

        LocalDateTime ahora = LocalDateTime.now(clock.withZone(ZONA));
        LocalDate hoy = ahora.toLocalDate();
        if (diaSemana != null && (diaSemana < 1 || diaSemana > 7)) {
            throw new IllegalArgumentException("diaSemana debe estar entre 1 y 7");
        }
        LocalDate fechaConsulta = fecha != null ? fecha
                : (diaSemana == null ? hoy
                        : DisponibilidadEspacioService.proximaFechaConDia(hoy, diaSemana));
        int dia = fechaConsulta.getDayOfWeek().getValue();

        Optional<PeriodoAcademico> periodo = periodos.vigente(fechaConsulta);
        if (periodo.isEmpty()) {
            return new HorarioMiosResponse(dia, fechaConsulta,
                    ahora.atZone(ZONA).toOffsetDateTime(), null, List.of(), List.of());
        }
        Integer periodoId = periodo.get().getId();

        boolean esEstudiante = RolesUsuario.HORARIOS_SEGUIMIENTO.contains(rol);
        List<Integer> grupoIdsSeguimiento = esEstudiante
                ? matriculas.findGruposSeguidos(usuario.getId(), periodoId)
                : List.of();
        List<FranjaAcademica> franjasDelDia = esEstudiante
                ? franjas.findDelEstudianteDia(usuario.getId(), periodoId, dia)
                : franjas.findDelDocenteDia(usuario.getId(), periodoId, dia);

        Map<Integer, AsignacionEspacio> porFranja = new HashMap<>();
        for (AsignacionEspacio asignacion : asignaciones.buscarPorPeriodo(periodoId)) {
            porFranja.putIfAbsent(asignacion.getFranja().getId(), asignacion);
        }

        boolean esHoy = fechaConsulta.equals(hoy);
        LocalTime horaAhora = ahora.toLocalTime();
        String nombrePeriodo = periodo.get().getNombre();
        List<SesionMia> contenido = new ArrayList<>();
        for (FranjaAcademica franja : franjasDelDia) {
            contenido.add(aSesion(franja, porFranja.get(franja.getId()),
                    esHoy, horaAhora, nombrePeriodo, fechaConsulta));
        }

        return new HorarioMiosResponse(dia, fechaConsulta, ahora.atZone(ZONA).toOffsetDateTime(),
                nombrePeriodo, grupoIdsSeguimiento, contenido);
    }

    //@esteban moreno
    //valida la lista enviada en el PUT: obligatoria, sin elementos nulos y
    //sin repetidos; una lista vacia si es valida y significa dejar de seguir
    private Set<Integer> validarGrupos(SeguimientoRequest request) {
        if (request == null || request.grupoIds() == null) {
            throw new IllegalArgumentException("grupoIds es obligatorio");
        }
        Set<Integer> pedidos = new LinkedHashSet<>();
        for (Integer grupoId : request.grupoIds()) {
            if (grupoId == null) {
                throw new IllegalArgumentException("grupoIds no puede contener elementos nulos");
            }
            if (!pedidos.add(grupoId)) {
                throw new IllegalArgumentException("grupoIds no puede repetir grupos");
            }
        }
        return pedidos;
    }

    //@esteban moreno
    //monta una fila del horario personal con los datos academicos y de
    //ubicacion disponibles; la ubicacion queda nula si la franja no tiene
    //asignacion de espacio vigente
    //@HU-25 - el salón mostrado es el efectivo de la fecha consultada y el
    //habitual se conserva aparte para poder ofrecer volver atrás.
    private SesionMia aSesion(FranjaAcademica franja, AsignacionEspacio asignacion,
            boolean esHoy, LocalTime horaAhora, String nombrePeriodo, LocalDate fechaConsulta) {
        Grupo grupo = franja.getGrupo();
        var habitual = asignacion == null ? null : asignacion.getEspacio();
        var efectivo = habitual == null ? null
                : espacioEfectivo(franja, fechaConsulta, asignacion);
        var espacio = efectivo;
        var piso = espacio == null ? null : espacio.getPiso();

        return new SesionMia(
                grupo.getId(),
                grupo.getNumeroGrupo(),
                grupo.getCodigo(),
                grupo.getAsignatura().getNombre(),
                grupo.getAsignatura().getCodigo(),
                grupo.getDocente().getNombre(),
                franja.getDiaSemana(),
                NOMBRES_DIA.get(franja.getDiaSemana() - 1),
                franja.getHoraInicio(),
                franja.getHoraFin(),
                franja.getFranja(),
                calcularEstado(franja, esHoy, horaAhora),
                espacio == null ? null : espacio.getSede().getNombre(),
                espacio == null ? null : espacio.getCodigo(),
                piso == null || piso.getBloque() == null ? null : piso.getBloque().getNombre(),
                piso == null ? null : piso.getNumero(),
                grupo.getModalidad(),
                nombrePeriodo,
                franja.getId(),
                fechaConsulta,
                habitual == null ? null : habitual.getCodigo(),
                habitual != null && efectivo != null
                        && !Objects.equals(efectivo.getId(), habitual.getId()));
    }

    private Espacio espacioEfectivo(FranjaAcademica franja, LocalDate fecha, AsignacionEspacio asignacion) {
        Espacio efectivo = disponibilidad.espacioEfectivo(franja, fecha, asignacion);
        return efectivo == null ? (asignacion == null ? null : asignacion.getEspacio()) : efectivo;
    }

    //@esteban moreno
    //estado de la sesion al instante consultado: en otro dia es PROGRAMADA y
    //hoy usa el intervalo semiabierto [horaInicio, horaFin) contra la hora
    //de Bogota, es decir EN_CURSO desde el inicio exacto y hasta antes del fin
    private EstadoSesionHorario calcularEstado(FranjaAcademica franja,
            boolean esHoy, LocalTime horaAhora) {
        if (!esHoy) {
            return EstadoSesionHorario.PROGRAMADA;
        }
        if (horaAhora.isBefore(franja.getHoraInicio())) {
            return EstadoSesionHorario.PROXIMA;
        }
        if (horaAhora.isBefore(franja.getHoraFin())) {
            return EstadoSesionHorario.EN_CURSO;
        }
        return EstadoSesionHorario.FINALIZADA;
    }

    //@esteban moreno
    //carga el usuario autenticado por su correo; si no existe se responde
    //como recurso no encontrado
    private Usuario buscarUsuario(String correoUsuario) {
        return usuarios.findByCorreoInstitucional(correoUsuario)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
    }

    //@esteban moreno
    //nombre del rol del usuario o vacio si no tiene rol asignado
    private String rolDe(Usuario usuario) {
        return usuario.getRol() == null ? null : usuario.getRol().getNombre();
    }
}
