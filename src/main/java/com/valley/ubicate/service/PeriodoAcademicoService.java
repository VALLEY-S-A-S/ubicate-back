package com.valley.ubicate.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.PeriodoAcademicoRequest;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.exception.SolicitudReservaInvalidaException;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.PeriodoAcademicoRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

// @juan david - resuelve, valida y administra los periodos academicos.
@Service
public class PeriodoAcademicoService {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PeriodoAcademicoRepository periodoAcademicoRepository;
    private final AsignacionEspacioRepository asignacionEspacioRepository;
    private final UsuarioRepository usuarioRepository;

    public PeriodoAcademicoService(PeriodoAcademicoRepository periodoAcademicoRepository,
            AsignacionEspacioRepository asignacionEspacioRepository,
            UsuarioRepository usuarioRepository) {
        this.periodoAcademicoRepository = periodoAcademicoRepository;
        this.asignacionEspacioRepository = asignacionEspacioRepository;
        this.usuarioRepository = usuarioRepository;
    }

    // @juan david - el periodo actual es el unico marcado como activo.
    @Transactional(readOnly = true)
    public PeriodoAcademico obtenerActual() {
        return periodoAcademicoRepository.findFirstByActivoTrue()
                .orElseThrow(() -> new RecursoNoEncontradoException("No hay un periodo académico activo"));
    }

    // @juan david - obtiene el periodo vigente para una fecha, util en pruebas.
    @Transactional(readOnly = true)
    PeriodoAcademico obtenerActual(LocalDate fecha) {
        return buscar(fecha)
                .orElseThrow(() -> new RecursoNoEncontradoException("No hay un periodo académico activo"));
    }

    //consultas públicas: sin periodo activo se responde vacío en vez de 404.
    @Transactional(readOnly = true)
    public Optional<PeriodoAcademico> vigente() {
        return periodoAcademicoRepository.findFirstByActivoTrue();
    }

    //@esteban moreno
    //consulta el periodo vigente con una fecha de referencia, para que el
    //horario personal resuelva "hoy" con la zona de Bogotá y no con la del
    //servidor; sin periodo para esa fecha devuelve vacío
    @Transactional(readOnly = true)
    public Optional<PeriodoAcademico> vigente(LocalDate fecha) {
        return buscar(fecha);
    }

    // @juan david - valida una fecha contra el periodo vigente del servidor.
    public void validarFechaEnPeriodoActual(LocalDate fecha) {
        validarFechaEnPeriodoActual(fecha, LocalDate.now());
    }

    // @juan david - valida una fecha contra el periodo vigente de una fecha de referencia.
    void validarFechaEnPeriodoActual(LocalDate fecha, LocalDate hoy) {
        PeriodoAcademico periodo = periodoAcademicoRepository.findFirstByActivoTrue()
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

    @Transactional(readOnly = true)
    public List<PeriodoAcademico> listar() {
        return periodoAcademicoRepository.findAllByOrderByFechaInicioDesc();
    }

    @Transactional
    public PeriodoAcademico crear(PeriodoAcademicoRequest request) {
        validar(request, null, false);
        return periodoAcademicoRepository.save(PeriodoAcademico.builder()
                .nombre(request.getNombre().trim())
                .fechaInicio(request.getFechaInicio())
                .fechaFin(request.getFechaFin())
                .activo(false)
                .build());
    }

    @Transactional
    public PeriodoAcademico editar(Integer id, PeriodoAcademicoRequest request) {
        PeriodoAcademico periodo = buscarPorId(id);
        validar(request, id, periodo.isActivo());
        //@fix-santiago - si cambian las fechas, las asignaciones del periodo
        //deben seguirlas: proximas y el cambio de salon exigen una asignacion
        //vigente en la fecha de la clase.
        boolean cambioFechas = !request.getFechaInicio().equals(periodo.getFechaInicio())
                || !request.getFechaFin().equals(periodo.getFechaFin());
        periodo.setNombre(request.getNombre().trim());
        periodo.setFechaInicio(request.getFechaInicio());
        periodo.setFechaFin(request.getFechaFin());
        PeriodoAcademico guardado = periodoAcademicoRepository.save(periodo);
        if (cambioFechas) {
            sincronizarVigenciaAsignaciones(guardado);
        }
        return guardado;
    }

    @Transactional
    public PeriodoAcademico activar(Integer id) {
        PeriodoAcademico objetivo = buscarPorId(id);
        // Solo un cambio real de periodo desactiva cuentas: reactivar el que ya
        // está activo no debe volver a cerrar todas las sesiones.
        boolean cambioDePeriodo = !objetivo.isActivo();
        for (PeriodoAcademico periodo : periodoAcademicoRepository.findAll()) {
            if (periodo.isActivo() && !periodo.getId().equals(objetivo.getId())) {
                periodo.setActivo(false);
                periodoAcademicoRepository.save(periodo);
            }
        }
        objetivo.setActivo(true);
        PeriodoAcademico guardado = periodoAcademicoRepository.save(objetivo);
        sincronizarVigenciaAsignaciones(guardado);
        if (cambioDePeriodo) {
            // Las cuentas quedan inactivas hasta que la importación del nuevo
            // periodo reactive las que aparecen en el Excel. Los administradores
            // se excluyen para que alguien pueda realizar esa importación.
            usuarioRepository.desactivarExceptoRoles(
                    RolesUsuario.ADMINISTRACION, LocalDateTime.now(), "PERIODO_ACADEMICO");
        }
        return guardado;
    }

    @Transactional
    public void eliminar(Integer id) {
        PeriodoAcademico periodo = buscarPorId(id);
        if (periodo.isActivo()) {
            throw new SolicitudReservaInvalidaException("id",
                    "No se puede eliminar el periodo académico activo.");
        }
        periodoAcademicoRepository.delete(periodo);
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void generarPeriodosAlIniciar() {
        generarPeriodosAnuales();
        //@fix-santiago - repara al arrancar cualquier asignacion desfasada
        //respecto a su periodo (periodo editado sin actualizar las fechas),
        //sin necesidad de una migracion ni de volver a editar el periodo.
        for (PeriodoAcademico periodo : periodoAcademicoRepository.findAll()) {
            sincronizarVigenciaAsignaciones(periodo);
        }
    }

    // @juan david - genera los periodos del año actual y siguiente sin activarlos.
    @Scheduled(cron = "0 0 3 1 12 ?", zone = "America/Bogota")
    @Transactional
    public void generarPeriodosAnuales() {
        int anio = LocalDate.now().getYear();
        generarSiNoExiste(anio + "-1", LocalDate.of(anio, 2, 1), LocalDate.of(anio, 6, 30));
        generarSiNoExiste(anio + "-2", LocalDate.of(anio, 8, 1), LocalDate.of(anio, 12, 15));
        int siguiente = anio + 1;
        generarSiNoExiste(siguiente + "-1", LocalDate.of(siguiente, 2, 1), LocalDate.of(siguiente, 6, 30));
        generarSiNoExiste(siguiente + "-2", LocalDate.of(siguiente, 8, 1), LocalDate.of(siguiente, 12, 15));
    }

    private void generarSiNoExiste(String nombre, LocalDate inicio, LocalDate fin) {
        if (periodoAcademicoRepository.findByNombreIgnoreCase(nombre).isPresent()) return;
        periodoAcademicoRepository.save(PeriodoAcademico.builder()
                .nombre(nombre)
                .fechaInicio(inicio)
                .fechaFin(fin)
                .activo(false)
                .build());
    }

    private void validar(PeriodoAcademicoRequest request, Integer id, boolean esActivo) {
        if (request.getNombre() == null || request.getNombre().isBlank()) {
            throw new SolicitudReservaInvalidaException("nombre", "El nombre es obligatorio.");
        }
        if (request.getFechaInicio() == null || request.getFechaFin() == null) {
            throw new SolicitudReservaInvalidaException("fechaInicio", "Las fechas son obligatorias.");
        }
        if (!request.getFechaFin().isAfter(request.getFechaInicio())) {
            throw new SolicitudReservaInvalidaException("fechaFin",
                    "La fecha de fin debe ser posterior a la fecha de inicio.");
        }
        LocalDate hoy = LocalDate.now();
        if (request.getFechaInicio().isBefore(hoy)
                && (!esActivo || !request.getFechaInicio().equals(buscarPorId(id).getFechaInicio()))) {
            throw new SolicitudReservaInvalidaException("fechaInicio",
                    "La fecha de inicio de un periodo nuevo no puede ser anterior a hoy.");
        }
        periodoAcademicoRepository.findByNombreIgnoreCase(request.getNombre().trim())
                .filter(periodo -> !periodo.getId().equals(id))
                .ifPresent(periodo -> {
                    throw new SolicitudReservaInvalidaException("nombre",
                            "Ya existe un periodo académico con ese nombre.");
                });
        int idBusqueda = id == null ? -1 : id;
        if (!periodoAcademicoRepository.findSolapados(
                idBusqueda, request.getFechaInicio(), request.getFechaFin()).isEmpty()) {
            throw new SolicitudReservaInvalidaException("fechaInicio",
                    "El periodo se cruza con otro periodo académico.");
        }
    }

    private PeriodoAcademico buscarPorId(Integer id) {
        return periodoAcademicoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Periodo académico no encontrado"));
    }

    //@fix-santiago - refleja las fechas del periodo en la vigencia de sus
    //asignaciones; se asume una asignacion por franja con la vigencia del
    //periodo, que es como se crean en la importacion y en el modulo de
    //asignaciones.
    private void sincronizarVigenciaAsignaciones(PeriodoAcademico periodo) {
        asignacionEspacioRepository.actualizarVigenciaPorPeriodo(
                periodo.getId(), periodo.getFechaInicio(), periodo.getFechaFin());
    }

    // @juan david - busca el primer periodo que contiene la fecha indicada.
    private Optional<PeriodoAcademico> buscar(LocalDate fecha) {
        return periodoAcademicoRepository.findVigentes(fecha).stream().findFirst();
    }
}
