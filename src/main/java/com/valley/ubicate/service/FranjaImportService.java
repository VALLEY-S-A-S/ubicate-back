package com.valley.ubicate.service;

import com.valley.ubicate.dto.FranjaImportDtos.Creada;
import com.valley.ubicate.dto.FranjaImportDtos.FilaFranja;
import com.valley.ubicate.dto.ImportacionDtos.ErrorFila;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.BootstrapException;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Programa;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.AsignaturaRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.GrupoRepository;
import com.valley.ubicate.repository.ProgramaRepository;
import com.valley.ubicate.repository.SedeRepository;
import com.valley.ubicate.repository.TipoEspacioRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FranjaImportService {

    private final FranjasExcel excel;
    private final UsuarioRepository usuarios;
    private final SedeRepository sedes;
    private final ProgramaRepository programas;
    private final AsignaturaRepository asignaturas;
    private final GrupoRepository grupos;
    private final FranjaAcademicaRepository franjas;
    private final EspacioRepository espacios;
    private final TipoEspacioRepository tipos;
    private final AsignacionEspacioRepository asignaciones;
    private final PeriodoAcademicoService periodoService;

    public FranjaImportService(FranjasExcel excel, UsuarioRepository usuarios, SedeRepository sedes,
            ProgramaRepository programas, AsignaturaRepository asignaturas, GrupoRepository grupos,
            FranjaAcademicaRepository franjas, EspacioRepository espacios, TipoEspacioRepository tipos,
            AsignacionEspacioRepository asignaciones, PeriodoAcademicoService periodoService) {
        this.excel = excel;
        this.usuarios = usuarios;
        this.sedes = sedes;
        this.programas = programas;
        this.asignaturas = asignaturas;
        this.grupos = grupos;
        this.franjas = franjas;
        this.espacios = espacios;
        this.tipos = tipos;
        this.asignaciones = asignaciones;
        this.periodoService = periodoService;
    }

    @Transactional(readOnly = true)
    public byte[] plantilla(String actor) {
        administrador(actor);
        return excel.plantilla();
    }

    @Transactional
    public Creada importar(String actor, MultipartFile archivo) {
        Usuario admin = administrador(actor);
        List<FilaFranja> filas = excel.leer(archivo);
        PeriodoAcademico periodo = periodoService.obtenerActual();

        Map<String, Sede> porSede = sedes.findAll().stream()
                .collect(Collectors.toMap(s -> FranjasExcel.normalizar(s.getNombre()), Function.identity()));
        Map<String, Usuario> porDocente = usuarios.findByRolNombre("DOCENTE").stream()
                .collect(Collectors.toMap(u -> FranjasExcel.normalizar(u.getNombre()), Function.identity(), (a, b) -> a));
        Map<String, TipoEspacio> porTipo = tipos.findAll().stream()
                .collect(Collectors.toMap(t -> FranjasExcel.normalizar(t.getNombre()), Function.identity()));

        var errores = new ArrayList<ErrorFila>();
        for (var f : filas) {
            if (!porSede.containsKey(FranjasExcel.normalizar(f.sede())))
                errores.add(new ErrorFila(f.fila(), "SEDE", "Sede no registrada: " + f.sede()));
            if (!porDocente.containsKey(FranjasExcel.normalizar(f.docente())))
                errores.add(new ErrorFila(f.fila(), "DOCENTE", "Docente no registrado: " + f.docente()));
        }
        if (!errores.isEmpty()) throw new ImportacionInvalidaException(errores);

        Map<String, List<FilaFranja>> gruposFilas = filas.stream().collect(Collectors.groupingBy(
                FranjaImportService::claveGrupo, LinkedHashMap::new, Collectors.toList()));

        int totalGrupos = 0;
        int totalFranjas = 0;
        int conSalon = 0;
        int sinSalon = 0;
        int virtuales = 0;
        Map<Integer, List<Rango>> ocupadosEnArchivo = new HashMap<>();

        for (List<FilaFranja> filasGrupo : gruposFilas.values()) {
            FilaFranja primero = filasGrupo.get(0);
            Sede sede = porSede.get(FranjasExcel.normalizar(primero.sede()));
            Usuario docente = porDocente.get(FranjasExcel.normalizar(primero.docente()));

            Programa programa = programas.findByCodigo(primero.plan())
                    .orElseGet(() -> programas.save(Programa.builder().codigo(primero.plan()).nombre(null).build()));
            Asignatura asignatura = asignaturas.findByCodigo(primero.codigoAsignatura())
                    .orElseGet(() -> asignaturas.save(Asignatura.builder()
                            .codigo(primero.codigoAsignatura()).nombre(primero.nombreAsignatura()).build()));

            String codigoGrupo = primero.codigoAsignatura() + "-" + docente.getId() + "-" + primero.semestre() + "-" + primero.jornada();
            Grupo grupo = grupos.findByCodigo(codigoGrupo).orElseGet(() -> grupos.save(Grupo.builder()
                    .programa(programa).asignatura(asignatura).periodo(periodo).docente(docente).codigo(codigoGrupo)
                    .cupo(primero.cupo()).jornada(primero.jornada())
                    .modalidad(primero.virtual() == null ? null : (primero.virtual() ? "VIRTUAL" : "PRESENCIAL"))
                    .semestre(primero.semestre()).requiereSalaSistemas(primero.requiereSalaSistemas()).build()));
            totalGrupos++;

            for (FilaFranja f : filasGrupo) {
                FranjaAcademica franja = franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(
                        grupo.getId(), f.diaSemana(), f.horaInicio(), f.horaFin())
                        .orElseGet(() -> franjas.save(FranjaAcademica.builder()
                                .grupo(grupo).diaSemana(f.diaSemana()).horaInicio(f.horaInicio())
                                .horaFin(f.horaFin()).franja(f.franja()).build()));
                totalFranjas++;

                String salon = f.salon() == null ? "" : f.salon().trim();
                if (Boolean.TRUE.equals(f.virtual())) {
                    virtuales++;
                    continue;
                }
                if (salon.isEmpty()) {
                    sinSalon++;
                    continue;
                }

                Espacio espacio = espacios.findBySedeIdAndCodigo(sede.getId(), salon)
                        .orElseGet(() -> espacios.save(crearEspacio(sede, porTipo, salon)));
                if (!asignaciones.existsByFranjaId(franja.getId())) {
                    if (colisionEnArchivo(ocupadosEnArchivo, espacio.getId(), f.diaSemana(), f.horaInicio(), f.horaFin())) {
                        errores.add(new ErrorFila(f.fila(), "SALON",
                                "El salón " + salon + " ya está ocupado en ese día y horario dentro del archivo."));
                        continue;
                    }
                    var ocupadosBd = asignaciones.findEspaciosOcupadosPorAsignacion(
                            List.of(espacio.getId()), LocalDate.now(), f.diaSemana(), f.horaInicio(), f.horaFin());
                    if (!ocupadosBd.isEmpty()) {
                        errores.add(new ErrorFila(f.fila(), "SALON",
                                "El salón " + salon + " ya está ocupado en ese día y horario."));
                        continue;
                    }
                    asignaciones.save(AsignacionEspacio.builder()
                            .franja(franja).espacio(espacio).asignadoPor(admin)
                            .vigenteDesde(periodo.getFechaInicio()).vigenteHasta(periodo.getFechaFin()).build());
                    ocupadosEnArchivo.computeIfAbsent(espacio.getId(), k -> new ArrayList<>())
                            .add(new Rango(f.diaSemana(), f.horaInicio(), f.horaFin()));
                }
                conSalon++;
            }
        }

        if (!errores.isEmpty()) throw new ImportacionInvalidaException(errores);
        return new Creada(totalGrupos, totalFranjas, conSalon, sinSalon, virtuales);
    }

    private Espacio crearEspacio(Sede sede, Map<String, TipoEspacio> porTipo, String salon) {
        String tipo = inferirTipo(salon);
        TipoEspacio tipoEspacio = porTipo.getOrDefault(tipo, porTipo.get("SALON"));
        return Espacio.builder()
                .sede(sede).tipoEspacio(tipoEspacio)
                .codigo(salon).nombre(salon).estado(EstadoEspacio.DISPONIBLE)
                .build();
    }

    private String inferirTipo(String salon) {
        String s = FranjasExcel.normalizar(salon);
        if (s.contains("SIS")) return "SALA DE SISTEMAS";
        if (s.startsWith("LAB")) return "LABORATORIO";
        if (s.startsWith("CANCHA")) return "CANCHA";
        if (s.startsWith("GIMNASIO")) return "GIMNASIO";
        return "SALON";
    }

    private boolean colisionEnArchivo(Map<Integer, List<Rango>> ocupados, Integer espacioId,
            Integer dia, LocalTime inicio, LocalTime fin) {
        var rangos = ocupados.get(espacioId);
        if (rangos == null) return false;
        for (Rango r : rangos) {
            if (r.dia().equals(dia) && r.inicio().isBefore(fin) && r.fin().isAfter(inicio)) return true;
        }
        return false;
    }

    private static String claveGrupo(FilaFranja f) {
        return FranjasExcel.normalizar(f.sede()) + "|" + FranjasExcel.normalizar(f.plan()) + "|"
                + FranjasExcel.normalizar(f.jornada()) + "|" + f.semestre() + "|"
                + FranjasExcel.normalizar(f.codigoAsignatura()) + "|" + FranjasExcel.normalizar(f.docente());
    }

    private record Rango(Integer dia, LocalTime inicio, LocalTime fin) {}

    private Usuario administrador(String actor) {
        var admin = usuarios.findByCorreoInstitucional(AccountService.normalizar(actor)).orElseThrow(this::sinPermiso);
        if (admin.getEstadoUsuario() != EstadoUsuario.VERIFICADO || admin.isRequiereDefinirContrasenia()
                || !com.valley.ubicate.security.RolesUsuario.ADMINISTRACION.contains(admin.getRol().getNombre()))
            throw sinPermiso();
        return admin;
    }

    private BootstrapException sinPermiso() {
        return new BootstrapException(HttpStatus.FORBIDDEN, "IMPORT_FORBIDDEN", "Se requiere un administrador verificado.");
    }
}
