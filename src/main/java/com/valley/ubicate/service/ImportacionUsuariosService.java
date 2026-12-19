package com.valley.ubicate.service;

import com.valley.ubicate.dto.ImportacionDtos.*;
import com.valley.ubicate.exception.*;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import com.valley.ubicate.security.RolesUsuario;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ImportacionUsuariosService {
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final ImportacionUsuarioRepository importaciones;
    private final ImportacionUsuarioFilaRepository filas;
    private final EnvioCorreoRepository correos;
    private final PeriodoAcademicoRepository periodos;
    private final UsuariosExcel excel;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final boolean activacionEnImportacion;

    public ImportacionUsuariosService(UsuarioRepository usuarios, RolRepository roles,
            ImportacionUsuarioRepository importaciones, ImportacionUsuarioFilaRepository filas,
            EnvioCorreoRepository correos, PeriodoAcademicoRepository periodos, UsuariosExcel excel,
            PasswordEncoder encoder, Clock clock,
            @Value("${app.mail.activation-on-import:true}") boolean activacionEnImportacion) {
        this.usuarios = usuarios; this.roles = roles; this.importaciones = importaciones;
        this.filas = filas; this.correos = correos; this.periodos = periodos;
        this.excel = excel; this.encoder = encoder; this.clock = clock;
        this.activacionEnImportacion = activacionEnImportacion;
    }

    private Usuario administrador(String actor) {
        var admin = usuarios.findByCorreoInstitucional(AccountService.normalizar(actor))
                .orElseThrow(this::sinPermiso);
        if (admin.getEstadoUsuario() != EstadoUsuario.VERIFICADO || admin.isRequiereDefinirContrasenia()
                || !RolesUsuario.ADMINISTRACION.contains(admin.getRol().getNombre())) throw sinPermiso();
        return admin;
    }
    private BootstrapException sinPermiso() {
        return new BootstrapException(HttpStatus.FORBIDDEN, "IMPORT_FORBIDDEN", "Se requiere un administrador verificado.");
    }
    @Transactional(readOnly = true)
    public byte[] plantilla(String actor) {
        administrador(actor);
        return excel.plantilla();
    }
    @Transactional
    public Creada importar(String actor, MultipartFile archivo) {
        var admin = administrador(actor);
        var datos = excel.leer(archivo);
        var rolesPorNombre = roles.findAll().stream().collect(Collectors.toMap(Rol::getNombre, Function.identity()));
        for (var dato : datos) if (!rolesPorNombre.containsKey(dato.rol()))
            throw new BootstrapException(HttpStatus.SERVICE_UNAVAILABLE, "IMPORT_ROLE_NOT_CONFIGURED", "Los roles requeridos no están configurados.");

        // Bloqueo en orden de id (correos ordenados) para serializar archivos
        // simultáneos sin deadlocks. La reimportación actualiza cuentas existentes.
        var correosArchivo = datos.stream().map(FilaExcel::correoInstitucional).sorted().toList();
        var existentes = usuarios.findPorCorreosParaActualizar(correosArchivo).stream()
                .collect(Collectors.toMap(u -> AccountService.normalizar(u.getCorreoInstitucional()),
                        Function.identity()));

        // Reglas que dependen de cuentas ya registradas. Se validan antes de
        // crear el lote para no dejar rastros de una importación rechazada.
        var errores = new ArrayList<ErrorFila>();
        for (var dato : datos) {
            var u = existentes.get(dato.correoInstitucional());
            if (u == null) continue;
            if (RolesUsuario.ADMINISTRACION.contains(u.getRol().getNombre()))
                errores.add(new ErrorFila(dato.fila(), "correoInstitucional",
                        "El correo pertenece a un administrador; no se modifica por importación."));
            else if (u.getSede() == null || !u.getSede().getId().equals(admin.getSede().getId()))
                errores.add(new ErrorFila(dato.fila(), "correoInstitucional",
                        "El correo ya está registrado en otra sede."));
        }
        if (!errores.isEmpty()) throw new ImportacionInvalidaException(errores);

        var now = LocalDateTime.now(clock);
        var periodo = periodos.findFirstByActivoTrue().orElse(null);
        var lote = importaciones.save(ImportacionUsuario.builder().administrador(admin).sede(admin.getSede())
                .creadaEn(now).totalUsuarios(datos.size()).periodoAcademico(periodo).build());
        // Orden estable para evitar deadlocks entre archivos solapados en distinto orden.
        for (var dato : datos.stream().sorted(Comparator.comparing(FilaExcel::correoInstitucional)).toList()) {
            var rol = rolesPorNombre.get(dato.rol());
            var usuario = existentes.get(dato.correoInstitucional());
            String resultado;
            if (usuario == null) {
                // Nunca enviar ni conservar la contraseña aleatoria en texto plano.
                usuario = usuarios.save(Usuario.builder().nombre(dato.nombre()).nombres(dato.nombres()).apellidos(dato.apellidos()).cedulaOCodigo(dato.cedulaOCodigo()).cargo(dato.cargo()).correoInstitucional(dato.correoInstitucional())
                        .rol(rol).sede(admin.getSede())
                        .contraseniaHash(encoder.encode(UUID.randomUUID().toString()))
                        .estadoUsuario(EstadoUsuario.CREADO).requiereDefinirContrasenia(true)
                        .tokenVersion(0).notificacionesActivas(true).build());
                resultado = "NUEVO";
            } else {
                // La hoja manda sobre los datos personales y el rol; la
                // suspensión por sanción nunca se reabre desde el Excel.
                usuario.setNombre(dato.nombre());
                usuario.setNombres(dato.nombres());
                usuario.setApellidos(dato.apellidos());
                usuario.setCedulaOCodigo(dato.cedulaOCodigo());
                usuario.setCargo(dato.cargo());
                usuario.setRol(rol);
                if (usuario.getEstadoUsuario() == EstadoUsuario.SUSPENDIDO) {
                    resultado = "SUSPENDIDO";
                } else if (!usuario.isActivo()) {
                    usuario.setActivo(true);
                    usuario.setDesactivadoEn(null);
                    usuario.setMotivoDesactivacion(null);
                    resultado = "REACTIVADO";
                } else {
                    resultado = "ACTUALIZADO";
                }
                usuarios.save(usuario);
            }
            var fila = filas.save(ImportacionUsuarioFila.builder().importacion(lote).numeroFila(dato.fila())
                    .itemOrigen(dato.item().isBlank() ? null : dato.item()).usuario(usuario)
                    .resultado(resultado).build());
            // Sin activación en lote no se crea tarea: el detalle muestra SIN_ENVIO y
            // cada cuenta sigue pudiendo pedir su correo desde el login. Las cuentas
            // existentes conservan su historial de correos.
            if (activacionEnImportacion && "NUEVO".equals(resultado)) correos.save(tarea(usuario, fila, now));
        }
        // Forzar también las restricciones diferidas por Hibernate antes de responder.
        correos.flush();
        return new Creada(lote.getId(), datos.size());
    }
    private ImportacionUsuario buscar(Integer id, Usuario admin) {
        return importaciones.findByIdAndSedeId(id, admin.getSede().getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Importación no encontrada."));
    }
    @Transactional(readOnly = true)
    public Detalle detalle(String actor, Integer id) {
        var lote = buscar(id, administrador(actor));
        var ultimos = new HashMap<Integer, EnvioCorreo>();
        for (var correo : correos.findByImportacionFilaImportacionIdAndProcesamientoAsyncTrueOrderByCreadoEnDescIdDesc(id))
            ultimos.putIfAbsent(correo.getImportacionFila().getId(), correo);
        var resultados = new ArrayList<FilaResultado>();
        var estados = new LinkedHashMap<String, Long>();
        for (var estado : List.of("PENDIENTE", "ENVIANDO", "ENVIADO", "FALLIDO", "CANCELADO", "SIN_ENVIO")) estados.put(estado, 0L);
        for (var fila : filas.findByImportacionIdOrderByNumeroFila(id)) {
            var u = fila.getUsuario();
            var correo = ultimos.get(fila.getId());
            var estado = correo == null ? "SIN_ENVIO" : correo.getEstado();
            estados.merge(estado, 1L, Long::sum);
            resultados.add(new FilaResultado(fila.getNumeroFila(), u.getId(), u.getNombre(), u.getCorreoInstitucional(),
                    u.getRol().getNombre(), u.getEstadoUsuario().name(), estado, correo == null ? 0 : correo.getIntentos(), fila.getItemOrigen(), u.getNombres(), u.getApellidos(), u.getCedulaOCodigo(), u.getCargo(),
                    fila.getResultado(), u.isActivo()));
        }
        return new Detalle(lote.getId(), lote.getSede().getId(), lote.getCreadaEn(), lote.getTotalUsuarios(), estados, resultados,
                lote.getPeriodoAcademico() == null ? null : lote.getPeriodoAcademico().getNombre());
    }
    @Transactional
    public Reintento reintentar(String actor, Integer id) {
        buscar(id, administrador(actor));
        int encolados = 0;
        // Orden global de usuarios; compatible con el bloqueo de B3 y del trabajador de correos.
        var pendientes = filas.findReferenciasParaReintento(id);
        for (var fila : pendientes) {
            // Obtener solo ids antes del lock evita reutilizar entidades leídas antes de esperar.
            var u = usuarios.findParaActualizar(fila.getUsuarioId()).orElse(null);
            if (u == null || u.getEstadoUsuario() != EstadoUsuario.CREADO || !u.isRequiereDefinirContrasenia()) continue;
            var historial = correos.findByDestinatarioIdAndTipoIn(u.getId(), List.of("ACTIVACION", "VERIFICACION"));
            if (historial.stream().anyMatch(c -> c.isProcesamientoAsync() && Set.of("PENDIENTE", "ENVIANDO").contains(c.getEstado()))) continue;
            var ultimo = historial.stream().filter(c -> c.isProcesamientoAsync() && c.getTipo().equals("ACTIVACION")
                    && c.getImportacionFila() != null && c.getImportacionFila().getId().equals(fila.getId()))
                    .max(Comparator.comparing(EnvioCorreo::getCreadoEn).thenComparing(EnvioCorreo::getId));
            if (ultimo.isEmpty() || !ultimo.get().getEstado().equals("FALLIDO")) continue;
            correos.saveAndFlush(tarea(u, filas.getReferenceById(fila.getId()), LocalDateTime.now(clock)));
            encolados++;
        }
        return new Reintento(encolados);
    }
    private EnvioCorreo tarea(Usuario u, ImportacionUsuarioFila fila, LocalDateTime now) {
        return EnvioCorreo.builder().destinatario(u).importacionFila(fila).tipo("ACTIVACION")
                .estado("PENDIENTE").procesamientoAsync(true).intentos(0).creadoEn(now).proximoIntentoEn(now).build();
    }
}
