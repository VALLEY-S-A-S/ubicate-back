package com.valley.ubicate.service;

import com.valley.ubicate.dto.ImportacionDtos.*;
import com.valley.ubicate.exception.*;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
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
    private final UsuariosExcel excel;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final boolean activacionEnImportacion;

    public ImportacionUsuariosService(UsuarioRepository usuarios, RolRepository roles,
            ImportacionUsuarioRepository importaciones, ImportacionUsuarioFilaRepository filas,
            EnvioCorreoRepository correos, UsuariosExcel excel, PasswordEncoder encoder, Clock clock,
            @Value("${app.mail.activation-on-import:true}") boolean activacionEnImportacion) {
        this.usuarios = usuarios; this.roles = roles; this.importaciones = importaciones;
        this.filas = filas; this.correos = correos; this.excel = excel; this.encoder = encoder; this.clock = clock;
        this.activacionEnImportacion = activacionEnImportacion;
    }

    private Usuario administrador(String actor) {
        var admin = usuarios.findByCorreoInstitucional(AccountService.normalizar(actor))
                .orElseThrow(this::sinPermiso);
        if (admin.getEstadoUsuario() != EstadoUsuario.VERIFICADO || admin.isRequiereDefinirContrasenia()
                || !com.valley.ubicate.security.RolesUsuario.ADMINISTRACION.contains(admin.getRol().getNombre())) throw sinPermiso();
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
        var existentes = new HashSet<>(usuarios.findCorreosExistentes(datos.stream().map(FilaExcel::correoInstitucional).toList()));
        var errores = datos.stream().filter(d -> existentes.contains(d.correoInstitucional()))
                .map(d -> new ErrorFila(d.fila(), "correoInstitucional", "El correo ya está registrado.")).toList();
        if (!errores.isEmpty()) throw new ImportacionInvalidaException(errores);
        var rolesPorNombre = roles.findAll().stream().collect(Collectors.toMap(Rol::getNombre, Function.identity()));
        for (var dato : datos) if (!rolesPorNombre.containsKey(dato.rol()))
            throw new BootstrapException(HttpStatus.SERVICE_UNAVAILABLE, "IMPORT_ROLE_NOT_CONFIGURED", "Los roles requeridos no están configurados.");
        var now = LocalDateTime.now(clock);
        var lote = importaciones.save(ImportacionUsuario.builder().administrador(admin).sede(admin.getSede())
                .creadaEn(now).totalUsuarios(datos.size()).build());
        // Orden estable para evitar deadlocks entre archivos solapados en distinto orden.
        for (var dato : datos.stream().sorted(Comparator.comparing(FilaExcel::correoInstitucional)).toList()) {
            // Nunca enviar ni conservar la contraseña aleatoria en texto plano.
            var usuario = usuarios.save(Usuario.builder().nombre(dato.nombre()).nombres(dato.nombres()).apellidos(dato.apellidos()).cedulaOCodigo(dato.cedulaOCodigo()).cargo(dato.cargo()).correoInstitucional(dato.correoInstitucional())
                    .rol(rolesPorNombre.get(dato.rol())).sede(admin.getSede())
                    .contraseniaHash(encoder.encode(UUID.randomUUID().toString()))
                    .estadoUsuario(EstadoUsuario.CREADO).requiereDefinirContrasenia(true)
                    .tokenVersion(0).notificacionesActivas(true).build());
            var fila = filas.save(ImportacionUsuarioFila.builder().importacion(lote).numeroFila(dato.fila()).itemOrigen(dato.item().isBlank() ? null : dato.item()).usuario(usuario).build());
            // Sin activacion en lote no se crea tarea: el detalle muestra SIN_ENVIO y
            // cada cuenta sigue pudiendo pedir su correo desde el login.
            if (activacionEnImportacion) correos.save(tarea(usuario, fila, now));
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
                    u.getRol().getNombre(), u.getEstadoUsuario().name(), estado, correo == null ? 0 : correo.getIntentos(), fila.getItemOrigen(), u.getNombres(), u.getApellidos(), u.getCedulaOCodigo(), u.getCargo()));
        }
        return new Detalle(lote.getId(), lote.getSede().getId(), lote.getCreadaEn(), lote.getTotalUsuarios(), estados, resultados);
    }
    @Transactional
    public Reintento reintentar(String actor, Integer id) {
        buscar(id, administrador(actor));
        int encolados = 0;
        // Orden global de usuarios; compatible con el bloqueo de B3 y del futuro trabajador B5.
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
