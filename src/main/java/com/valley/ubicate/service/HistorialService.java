package com.valley.ubicate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.HistorialDtos.*;
import com.valley.ubicate.dto.HistorialProyecciones;
import com.valley.ubicate.exception.BootstrapException;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.ReporteRepository;
import com.valley.ubicate.repository.ReservaRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

// Consultas agregadas del historial de reservas y reportes, acotadas a la sede
// del administrador autenticado.
@Service
public class HistorialService {

    static final int TOP = 10;
    static final int MAX_MATRIZ = 200;
    static final int MAX_DETALLE = 20000;

    private final ReservaRepository reservas;
    private final ReporteRepository reportes;
    private final UsuarioRepository usuarios;
    private final HistorialExcel excel;
    private final Clock clock;

    public HistorialService(ReservaRepository reservas, ReporteRepository reportes,
            UsuarioRepository usuarios, HistorialExcel excel, Clock clock) {
        this.reservas = reservas; this.reportes = reportes; this.usuarios = usuarios;
        this.excel = excel; this.clock = clock;
    }

    private Usuario administrador(String actor) {
        var admin = usuarios.findByCorreoInstitucional(AccountService.normalizar(actor))
                .orElseThrow(this::sinPermiso);
        if (admin.getEstadoUsuario() != com.valley.ubicate.model.EstadoUsuario.VERIFICADO
                || admin.isRequiereDefinirContrasenia()
                || !RolesUsuario.ADMINISTRACION.contains(admin.getRol().getNombre())) throw sinPermiso();
        return admin;
    }

    private BootstrapException sinPermiso() {
        return new BootstrapException(HttpStatus.FORBIDDEN, "HISTORIAL_FORBIDDEN",
                "Se requiere un administrador verificado.");
    }

    record Rango(LocalDate desde, LocalDate hasta, LocalDateTime inicio, LocalDateTime fin) {}

    private Rango rango(LocalDate desde, LocalDate hasta) {
        LocalDate fin = hasta == null ? LocalDate.now(clock) : hasta;
        LocalDate inicio = desde == null ? fin.withDayOfMonth(1).minusMonths(11) : desde;
        if (inicio.isAfter(fin))
            throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final.");
        if (inicio.plusYears(5).isBefore(fin))
            throw new IllegalArgumentException("El rango de consulta no puede superar 5 años.");
        return new Rango(inicio, fin, inicio.atStartOfDay(), fin.plusDays(1).atStartOfDay());
    }

    private static String normalizar(String estado) {
        return estado == null || estado.isBlank() ? null : estado.trim().toUpperCase(Locale.ROOT);
    }

    private static Conteo conteo(HistorialProyecciones.Conteo p) {
        return new Conteo(p.getEtiqueta(), p.getTotal() == null ? 0 : p.getTotal());
    }

    private static PuntoMes punto(HistorialProyecciones.PuntoMes p) {
        return new PuntoMes(p.getMes(), p.getTotal() == null ? 0 : p.getTotal());
    }

    private static UsoEspacio uso(HistorialProyecciones.UsoEspacio p) {
        return new UsoEspacio(p.getEspacioId(), p.getNombre(), p.getBloque(),
                p.getTotal() == null ? 0 : p.getTotal(), p.getHoras() == null ? 0 : p.getHoras());
    }

    private static Reservante reservante(HistorialProyecciones.Reservante p) {
        return new Reservante(p.getNombre(), p.getRol(), p.getTotal() == null ? 0 : p.getTotal(),
                p.getHoras() == null ? 0 : p.getHoras());
    }

    private static Completador completador(HistorialProyecciones.Completador p) {
        return new Completador(p.getNombre(), p.getRol(), p.getTotal() == null ? 0 : p.getTotal());
    }

    private static CompletadorAnomalia completadorAnomalia(HistorialProyecciones.CompletadorAnomalia p) {
        return new CompletadorAnomalia(p.getNombre(), p.getAnomalia(), p.getTotal() == null ? 0 : p.getTotal());
    }

    private static ElementoDano elemento(HistorialProyecciones.ElementoDano p) {
        return new ElementoDano(p.getEtiqueta(), p.getTotal() == null ? 0 : p.getTotal(),
                p.getEspacios() == null ? "" : p.getEspacios(),
                p.getTipos() == null ? "" : p.getTipos());
    }

    @Transactional(readOnly = true)
    public ReservasResumen reservas(String actor, LocalDate desde, LocalDate hasta,
            Integer espacioId, String estado) {
        var r = rango(desde, hasta);
        int sedeId = administrador(actor).getSede().getId();
        String estadoFiltro = normalizar(estado);
        var resumen = reservas.historialResumen(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro);
        return new ReservasResumen(r.desde(), r.hasta(),
                nulo(resumen.getTotal()), nulo(resumen.getCanceladas()), nulo(resumen.getLiberadas()),
                resumen.getHoras() == null ? 0 : resumen.getHoras(),
                reservas.historialTopEspacios(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro, TOP)
                        .stream().map(HistorialService::uso).toList(),
                reservas.historialTopSolicitantes(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro, TOP)
                        .stream().map(HistorialService::reservante).toList(),
                reservas.historialTopAsignadores(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro, TOP)
                        .stream().map(HistorialService::reservante).toList(),
                reservas.historialPorEstado(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro)
                        .stream().map(HistorialService::conteo).toList(),
                reservas.historialPorRol(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro)
                        .stream().map(HistorialService::conteo).toList(),
                reservas.historialPorHora(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro)
                        .stream().map(HistorialService::conteo).toList(),
                reservas.historialPorMes(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro)
                        .stream().map(HistorialService::punto).toList());
    }

    @Transactional(readOnly = true)
    public ReportesResumen reportes(String actor, LocalDate desde, LocalDate hasta,
            Integer espacioId, String estado) {
        var r = rango(desde, hasta);
        int sedeId = administrador(actor).getSede().getId();
        String estadoFiltro = normalizar(estado);
        var resumen = reportes.historialResumen(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro);
        return new ReportesResumen(r.desde(), r.hasta(),
                nulo(resumen.getTotal()), nulo(resumen.getPendientes()), nulo(resumen.getCompletados()),
                reportes.historialTopElementos(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro, TOP)
                        .stream().map(HistorialService::elemento).toList(),
                reportes.historialTopCompletadores(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro, TOP)
                        .stream().map(HistorialService::completador).toList(),
                reportes.historialCompletadoresPorAnomalia(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro, MAX_MATRIZ)
                        .stream().map(HistorialService::completadorAnomalia).toList(),
                reportes.historialPorTipo(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro)
                        .stream().map(HistorialService::conteo).toList(),
                reportes.historialPorEstado(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro)
                        .stream().map(HistorialService::conteo).toList(),
                reportes.historialTopEspacios(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro, TOP)
                        .stream().map(HistorialService::uso).toList(),
                reportes.historialPorMes(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro)
                        .stream().map(HistorialService::punto).toList());
    }

    @Transactional(readOnly = true)
    public byte[] exportarReservas(String actor, LocalDate desde, LocalDate hasta,
            Integer espacioId, String estado, Alcance alcance) {
        var r = rango(desde, hasta);
        int sedeId = administrador(actor).getSede().getId();
        String estadoFiltro = normalizar(estado);
        var resumen = reservas(actor, r.desde(), r.hasta(), espacioId, estado);
        List<Object[]> detalle = alcance == Alcance.RESUMEN ? List.of()
                : reservas.historialDetalle(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro, MAX_DETALLE);
        return excel.reservas(resumen, detalle, alcance);
    }

    @Transactional(readOnly = true)
    public byte[] exportarReportes(String actor, LocalDate desde, LocalDate hasta,
            Integer espacioId, String estado, Alcance alcance) {
        var r = rango(desde, hasta);
        int sedeId = administrador(actor).getSede().getId();
        String estadoFiltro = normalizar(estado);
        var resumen = reportes(actor, r.desde(), r.hasta(), espacioId, estado);
        List<Object[]> detalle = alcance == Alcance.RESUMEN ? List.of()
                : reportes.historialDetalle(sedeId, r.inicio(), r.fin(), espacioId, estadoFiltro, MAX_DETALLE);
        return excel.reportes(resumen, detalle, alcance);
    }

    private static long nulo(Long valor) {
        return valor == null ? 0 : valor;
    }
}
