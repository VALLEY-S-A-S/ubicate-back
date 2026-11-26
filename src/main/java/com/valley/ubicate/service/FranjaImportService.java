package com.valley.ubicate.service;

import com.valley.ubicate.dto.FranjaImportDtos.Creada;
import com.valley.ubicate.dto.FranjaImportDtos.FilaFranja;
import com.valley.ubicate.dto.ImportacionDtos.ErrorFila;
import com.valley.ubicate.enums.TipoEventoCambioAula;
import com.valley.ubicate.exception.BootstrapException;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.CambioPuntualAula;
import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Programa;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.AsignaturaRepository;
import com.valley.ubicate.repository.CambioPuntualAulaRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.GrupoRepository;
import com.valley.ubicate.repository.ProgramaRepository;
import com.valley.ubicate.repository.SedeRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FranjaImportService {

    private static final String CUENTA_DE_PRUEBA = "@dev.ubicate.local";

    private final FranjasExcel excel;
    private final UsuarioRepository usuarios;
    private final SedeRepository sedes;
    private final ProgramaRepository programas;
    private final AsignaturaRepository asignaturas;
    private final GrupoRepository grupos;
    private final FranjaAcademicaRepository franjas;
    private final AsignacionEspacioRepository asignaciones;
    private final CambioPuntualAulaRepository cambios;
    private final EspacioCatalogoService espacios;
    private final PeriodoAcademicoService periodoService;
    private final DisponibilidadEspacioService disponibilidad;

    public FranjaImportService(FranjasExcel excel, UsuarioRepository usuarios, SedeRepository sedes,
            ProgramaRepository programas, AsignaturaRepository asignaturas, GrupoRepository grupos,
            FranjaAcademicaRepository franjas, AsignacionEspacioRepository asignaciones,
            CambioPuntualAulaRepository cambios,
            EspacioCatalogoService espacios, PeriodoAcademicoService periodoService,
            DisponibilidadEspacioService disponibilidad) {
        this.excel = excel;
        this.usuarios = usuarios;
        this.sedes = sedes;
        this.programas = programas;
        this.asignaturas = asignaturas;
        this.grupos = grupos;
        this.franjas = franjas;
        this.asignaciones = asignaciones;
        this.cambios = cambios;
        this.espacios = espacios;
        this.periodoService = periodoService;
        this.disponibilidad = disponibilidad;
    }

    @Transactional(readOnly = true)
    public byte[] plantilla(String actor) {
        administrador(actor);
        return excel.plantilla();
    }

    @Transactional
    public Creada importar(String actor, MultipartFile archivo) {
        Usuario admin = administrador(actor);
        FranjasExcel.Lectura lectura = excel.leer(archivo);
        List<FilaFranja> filas = lectura.filas();
        List<Integer> omitidas = lectura.omitidas();
        PeriodoAcademico periodo = periodoService.obtenerActual();

        Map<String, Sede> porSede = sedes.findAll().stream()
                .collect(Collectors.toMap(s -> FranjasExcel.normalizar(s.getNombre()), Function.identity()));
        IndiceDocentes indice = indiceDocentes();
        Map<String, Usuario> porDocente = indice.indice();
        List<ErrorFila> errores = new ArrayList<>();
        for (var f : filas) {
            if (!porSede.containsKey(FranjasExcel.normalizar(f.sede())))
                errores.add(new ErrorFila(f.fila(), "SEDE", "Sede no registrada: " + f.sede()));
            String clave = FranjasExcel.normalizar(f.docente());
            if (!porDocente.containsKey(clave)) {
                if (indice.ambiguos().containsKey(clave))
                    errores.add(new ErrorFila(f.fila(), "DOCENTE",
                            "Docente ambiguo, hay más de una cuenta con el nombre " + f.docente()
                                    + ": " + String.join(", ", indice.ambiguos().get(clave))));
                else
                    errores.add(new ErrorFila(f.fila(), "DOCENTE", "Docente no registrado: " + f.docente()));
            }
        }
        if (!errores.isEmpty()) throw new ImportacionInvalidaException(errores);

        Map<String, List<FilaFranja>> gruposFilas = filas.stream().collect(Collectors.groupingBy(
                FranjaImportService::claveGrupo, LinkedHashMap::new, Collectors.toList()));

        int totalGrupos = 0;
        int totalFranjas = 0;
        int conSalon = 0;
        int sinSalon = 0;
        int virtuales = 0;
        List<Integer> colisiones = new ArrayList<>();
        Map<Integer, List<Rango>> ocupadosEnArchivo = new HashMap<>();
        // franjas de cada grupo tocado por el archivo: sirven para reconciliar
        // al final qué franjas del grupo quedaron fuera y deben quedar inactivas
        Map<Integer, Set<String>> franjasVigentesEnArchivo = new LinkedHashMap<>();

        for (List<FilaFranja> filasGrupo : gruposFilas.values()) {
            FilaFranja primero = filasGrupo.get(0);
            Sede sede = porSede.get(FranjasExcel.normalizar(primero.sede()));
            Usuario docente = porDocente.get(FranjasExcel.normalizar(primero.docente()));

            Programa programa = programas.findByCodigo(primero.plan())
                    .orElseGet(() -> programas.save(Programa.builder().codigo(primero.plan()).nombre(null).build()));
            Asignatura asignatura = asignaturas.findByCodigo(primero.codigoAsignatura())
                    .orElseGet(() -> asignaturas.save(Asignatura.builder()
                            .codigo(primero.codigoAsignatura()).nombre(primero.nombreAsignatura()).build()));

            String codigoGrupo = claveGrupo(primero);
            Grupo grupo = grupos.findByCodigo(codigoGrupo).orElseGet(() -> grupos.save(Grupo.builder()
                    .programa(programa).asignatura(asignatura).periodo(periodo).docente(docente)
                    .codigo(codigoGrupo).numeroGrupo(primero.numeroGrupo())
                    .cupo(primero.cupo()).jornada(primero.jornada())
                    .modalidad(primero.virtual() == null ? null : (primero.virtual() ? "VIRTUAL" : "PRESENCIAL"))
                    .semestre(primero.semestre()).requiereSalaSistemas(primero.requiereSalaSistemas()).build()));
            //una reimportación actualiza los datos cambiantes del grupo en vez de
            //crear un registro duplicado con el mismo código.
            boolean cambio = grupo.getDocente() == null
                    || !java.util.Objects.equals(docente.getId(), grupo.getDocente().getId())
                    || !java.util.Objects.equals(primero.numeroGrupo(), grupo.getNumeroGrupo())
                    || !java.util.Objects.equals(primero.cupo(), grupo.getCupo())
                    || !java.util.Objects.equals(primero.jornada(), grupo.getJornada())
                    || !java.util.Objects.equals(primero.semestre(), grupo.getSemestre())
                    || grupo.isRequiereSalaSistemas() != primero.requiereSalaSistemas();
            if (cambio) {
                grupo.setDocente(docente);
                grupo.setNumeroGrupo(primero.numeroGrupo());
                grupo.setCupo(primero.cupo());
                grupo.setJornada(primero.jornada());
                grupo.setSemestre(primero.semestre());
                grupo.setRequiereSalaSistemas(primero.requiereSalaSistemas());
                grupos.save(grupo);
            }
            totalGrupos++;

            for (FilaFranja f : filasGrupo) {
                FranjaAcademica franja = franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(
                        grupo.getId(), f.diaSemana(), f.horaInicio(), f.horaFin())
                        .orElseGet(() -> franjas.save(FranjaAcademica.builder()
                                .grupo(grupo).diaSemana(f.diaSemana()).horaInicio(f.horaInicio())
                                .horaFin(f.horaFin()).franja(f.franja()).activa(true).build()));
                totalFranjas++;
                if (grupo.getId() != null) {
                    franjasVigentesEnArchivo
                            .computeIfAbsent(grupo.getId(), k -> new HashSet<>())
                            .add(claveFranja(f.diaSemana(), f.horaInicio(), f.horaFin()));
                }

                String salon = f.salon() == null ? "" : f.salon().trim();
                if (Boolean.TRUE.equals(f.virtual())) {
                    virtuales++;
                    continue;
                }
                if (salon.isEmpty()) {
                    sinSalon++;
                    continue;
                }

                //el espacio se crea o recupera con su bloque y piso para que la
                //consulta pública pueda indicar cómo llegar al salón.
                var espacio = espacios.crearSiNoExiste(sede, salon, f.lugar());
                if (!asignaciones.existsByFranjaId(franja.getId())) {
                    boolean ocupado = colisionEnArchivo(ocupadosEnArchivo, espacio.getId(),
                            f.diaSemana(), f.horaInicio(), f.horaFin());
                    if (!ocupado) {
                        //@HU-25 - colisión resuelta por el validador compartido
                        LocalDate fechaReferencia = DisponibilidadEspacioService
                                .proximaFechaConDia(LocalDate.now(), f.diaSemana());
                        ocupado = !disponibilidad.ocupados(List.of(espacio.getId()),
                                fechaReferencia, f.horaInicio(), f.horaFin()).isEmpty();
                    }
                    //el libro trae algunas aulas doblemente asignadas: la clase se
                    //carga igual pero queda sin salón para que se resuelva después
                    //en el panel de asignaciones, en vez de frenar toda la importación.
                    if (ocupado) {
                        sinSalon++;
                        colisiones.add(f.fila());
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

        // Reconciliación por grupo: el archivo es un snapshot de los grupos que
        // trae. Las franjas activas de esos grupos que ya no aparecen quedan
        // inactivas y sus eventos futuros dejan de aplicarse; no se bloquea la
        // importación, solo se informa cuántos cambios quedaron sin efecto.
        int cambiosPuntualesSinEfecto = 0;
        for (Map.Entry<Integer, Set<String>> tocado : franjasVigentesEnArchivo.entrySet()) {
            for (FranjaAcademica existente : franjas.findByGrupoIdAndActivaTrue(tocado.getKey())) {
                if (tocado.getValue().contains(claveFranja(
                        existente.getDiaSemana(), existente.getHoraInicio(), existente.getHoraFin()))) {
                    continue;
                }
                existente.setActiva(false);
                franjas.save(existente);
                cambiosPuntualesSinEfecto += cambiosFuturosSinEfecto(existente.getId());
            }
        }

        return new Creada(totalGrupos, totalFranjas, conSalon, sinSalon, virtuales,
                omitidas.size(), omitidas, colisiones, cambiosPuntualesSinEfecto);
    }

    private static String claveFranja(Integer diaSemana, LocalTime horaInicio, LocalTime horaFin) {
        return diaSemana + "|" + horaInicio + "|" + horaFin;
    }

    // Cuenta las fechas futuras cuyo último evento sigue siendo un CAMBIO: al
    // desactivar la franja esos cambios dejan de aplicarse en horarios y en el
    // doble bloqueo.
    private int cambiosFuturosSinEfecto(Integer franjaId) {
        if (franjaId == null) return 0;
        Map<LocalDate, CambioPuntualAula> ultimoPorFecha = new LinkedHashMap<>();
        for (CambioPuntualAula evento : cambios
                .findByFranjaIdAndFechaClaseGreaterThanEqualOrderByFechaClaseAscIdAsc(
                        franjaId, LocalDate.now())) {
            ultimoPorFecha.put(evento.getFechaClase(), evento);
        }
        int total = 0;
        for (CambioPuntualAula evento : ultimoPorFecha.values()) {
            if (evento.getTipoEvento() == TipoEventoCambioAula.CAMBIO) total++;
        }
        return total;
    }

    //el nombre es la única pista que trae el libro: por eso se agrupan todas las
    //cuentas docentes con ese nombre antes de decidir cuál usar.
    private IndiceDocentes indiceDocentes() {
        Map<String, List<Usuario>> agrupados = usuarios.findByRolNombre("DOCENTE").stream()
                .collect(Collectors.groupingBy(u -> FranjasExcel.normalizar(u.getNombre())));
        Map<String, Usuario> indice = new HashMap<>();
        Map<String, List<String>> ambiguos = new HashMap<>();
        for (var entrada : agrupados.entrySet()) {
            List<Usuario> candidatos = entrada.getValue();
            if (candidatos.size() == 1) {
                indice.put(entrada.getKey(), candidatos.get(0));
                continue;
            }
            List<Usuario> reales = candidatos.stream()
                    .filter(u -> u.getCorreoInstitucional() == null
                            || !u.getCorreoInstitucional().endsWith(CUENTA_DE_PRUEBA))
                    .toList();
            if (reales.size() == 1) {
                indice.put(entrada.getKey(), reales.get(0));
            } else if (reales.isEmpty()) {
                //solo cuentas de prueba: se conserva la más antigua de forma estable
                indice.put(entrada.getKey(), candidatos.get(0));
            } else {
                ambiguos.put(entrada.getKey(), reales.stream().map(Usuario::getCorreoInstitucional).sorted().toList());
            }
        }
        return new IndiceDocentes(indice, ambiguos);
    }

    private record IndiceDocentes(Map<String, Usuario> indice, Map<String, List<String>> ambiguos) {}

    private boolean colisionEnArchivo(Map<Integer, List<Rango>> ocupados, Integer espacioId,
            Integer dia, LocalTime inicio, LocalTime fin) {
        var rangos = ocupados.get(espacioId);
        if (rangos == null) return false;
        for (Rango r : rangos) {
            if (r.dia().equals(dia) && r.inicio().isBefore(fin) && r.fin().isAfter(inicio)) return true;
        }
        return false;
    }

    //la identidad del grupo es plan + asignatura + número oficial (GR): con eso
    //dos grupos de la misma materia (50 y 51) nunca se mezclan. El código se
    //mantiene por debajo del límite de 50 caracteres de la columna.
    private static String claveGrupo(FilaFranja f) {
        return FranjasExcel.normalizar(f.plan()) + "-"
                + FranjasExcel.normalizar(f.codigoAsignatura()) + "-"
                + FranjasExcel.normalizar(f.numeroGrupo());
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
