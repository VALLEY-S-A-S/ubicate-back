package com.valley.ubicate.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

import com.valley.ubicate.dto.HistorialDtos.*;

// Exportación a Excel del historial. Usa SXSSF (streaming) para que un mes con
// miles de filas no agote la memoria del servidor.
@Component
public class HistorialExcel {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String[] CAB_RESERVAS = {"ID", "Inicio", "Fin", "Espacio", "Bloque", "Piso",
            "Solicitante", "Rol", "Estado", "Descripción", "Creada", "Cancelada", "Liberada"};
    private static final String[] CAB_REPORTES = {"ID", "Fecha", "Espacio", "Bloque", "Piso", "Tipo",
            "Elemento", "Estado", "Reportado por", "Rol", "Descripción", "Completado"};

    public byte[] reservas(ReservasResumen resumen, List<Object[]> detalle, Alcance alcance) {
        return construir(libro -> {
            if (alcance != Alcance.DETALLE) hojaResumenReservas(libro, resumen);
            if (alcance != Alcance.RESUMEN) hojaDetalle(libro, "Reservas", CAB_RESERVAS, detalle,
                    new int[]{8, 18, 18, 26, 18, 8, 30, 14, 14, 36, 18, 18, 18});
        });
    }

    public byte[] reportes(ReportesResumen resumen, List<Object[]> detalle, Alcance alcance) {
        return construir(libro -> {
            if (alcance != Alcance.DETALLE) hojaResumenReportes(libro, resumen);
            if (alcance != Alcance.RESUMEN) hojaDetalle(libro, "Reportes", CAB_REPORTES, detalle,
                    new int[]{8, 18, 26, 18, 8, 22, 26, 14, 30, 14, 36, 18});
        });
    }

    private byte[] construir(Consumer<SXSSFWorkbook> contenido) {
        SXSSFWorkbook libro = new SXSSFWorkbook(200);
        try (var out = new ByteArrayOutputStream()) {
            contenido.accept(libro);
            libro.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el Excel del historial", e);
        } finally {
            libro.dispose();
        }
    }

    // --- Hoja resumen de reservas ---

    private void hojaResumenReservas(SXSSFWorkbook libro, ReservasResumen r) {
        var hoja = libro.createSheet("Resumen");
        var cab = cabecera(libro);
        int f = 0;
        f = titulo(hoja, cab, f, "Historial de reservas · " + r.desde() + " a " + r.hasta());
        f = par(hoja, f, "Total de reservas", r.total());
        f = par(hoja, f, "Canceladas", r.canceladas());
        f = par(hoja, f, "Liberadas", r.liberadas());
        f = par(hoja, f, "Horas reservadas", String.format("%.1f", r.horas()));
        f++;
        f = tabla(hoja, cab, f, "Salones más usados",
                List.of("Espacio", "Bloque", "Reservas y clases", "Horas"),
                r.topEspacios().stream().map(x -> List.of(x.nombre(), x.bloque(),
                        String.valueOf(x.total()), String.format("%.1f", x.horas()))).toList());
        f = tabla(hoja, cab, f, "Personas con más reservas", List.of("Nombre", "Rol", "Reservas", "Horas"),
                r.topSolicitantes().stream().map(x -> List.of(x.nombre(), x.rol(),
                        String.valueOf(x.total()), String.format("%.1f", x.horas()))).toList());
        f = tabla(hoja, cab, f, "Personas con más asignaciones de clase", List.of("Nombre", "Rol", "Asignaciones", "Horas"),
                r.topAsignadores().stream().map(x -> List.of(x.nombre(), x.rol(),
                        String.valueOf(x.total()), String.format("%.1f", x.horas()))).toList());
        f = tabla(hoja, cab, f, "Reservas por estado", List.of("Estado", "Total"),
                r.porEstado().stream().map(x -> List.of(x.etiqueta(), String.valueOf(x.total()))).toList());
        f = tabla(hoja, cab, f, "Reservas por rol", List.of("Rol", "Total"),
                r.porRol().stream().map(x -> List.of(x.etiqueta(), String.valueOf(x.total()))).toList());
        f = tabla(hoja, cab, f, "Reservas por hora de inicio", List.of("Hora", "Total"),
                r.porHora().stream().map(x -> List.of(x.etiqueta(), String.valueOf(x.total()))).toList());
        tabla(hoja, cab, f, "Reservas por mes", List.of("Mes", "Total"),
                r.porMes().stream().map(x -> List.of(x.mes(), String.valueOf(x.total()))).toList());
        anchos(hoja, new int[]{28, 26, 12, 12});
    }

    // --- Hoja resumen de reportes ---

    private void hojaResumenReportes(SXSSFWorkbook libro, ReportesResumen r) {
        var hoja = libro.createSheet("Resumen");
        var cab = cabecera(libro);
        int f = 0;
        f = titulo(hoja, cab, f, "Historial de reportes · " + r.desde() + " a " + r.hasta());
        f = par(hoja, f, "Total de reportes", r.total());
        f = par(hoja, f, "Pendientes", r.pendientes());
        f = par(hoja, f, "Completados", r.completados());
        f++;
        f = tabla(hoja, cab, f, "Elementos más dañados", List.of("Elemento", "Reportes", "Espacios", "Tipos"),
                r.topElementos().stream().map(x -> List.of(x.etiqueta(), String.valueOf(x.total()),
                        x.espacios(), x.tipos())).toList());
        f = tabla(hoja, cab, f, "Personas que más reportes completaron", List.of("Nombre", "Rol", "Completados"),
                r.topCompletadores().stream().map(x -> List.of(x.nombre(), x.rol(),
                        String.valueOf(x.total()))).toList());
        f = tabla(hoja, cab, f, "Reportes completados por anomalía", List.of("Persona", "Anomalía", "Completados"),
                r.completadoresPorAnomalia().stream().map(x -> List.of(x.nombre(), x.anomalia(),
                        String.valueOf(x.total()))).toList());
        f = tabla(hoja, cab, f, "Reportes por tipo de anomalía", List.of("Tipo", "Total"),
                r.porTipo().stream().map(x -> List.of(x.etiqueta(), String.valueOf(x.total()))).toList());
        f = tabla(hoja, cab, f, "Reportes por estado", List.of("Estado", "Total"),
                r.porEstado().stream().map(x -> List.of(x.etiqueta(), String.valueOf(x.total()))).toList());
        f = tabla(hoja, cab, f, "Espacios con más reportes", List.of("Espacio", "Bloque", "Reportes"),
                r.topEspacios().stream().map(x -> List.of(x.nombre(), x.bloque(),
                        String.valueOf(x.total()))).toList());
        tabla(hoja, cab, f, "Reportes por mes", List.of("Mes", "Total"),
                r.porMes().stream().map(x -> List.of(x.mes(), String.valueOf(x.total()))).toList());
        anchos(hoja, new int[]{28, 26, 12});
    }

    // --- Hoja de detalle ---

    private void hojaDetalle(SXSSFWorkbook libro, String nombre, String[] cabeceras,
            List<Object[]> filas, int[] anchos) {
        var hoja = libro.createSheet(nombre);
        var cab = cabecera(libro);
        var filaCab = hoja.createRow(0);
        for (int i = 0; i < cabeceras.length; i++) {
            var celda = filaCab.createCell(i);
            celda.setCellValue(cabeceras[i]);
            celda.setCellStyle(cab);
        }
        hoja.createFreezePane(0, 1);
        int f = 1;
        for (var datos : filas) {
            var fila = hoja.createRow(f++);
            for (int i = 0; i < datos.length; i++) fila.createCell(i).setCellValue(texto(datos[i]));
        }
        if (filas.size() >= HistorialService.MAX_DETALLE) {
            hoja.createRow(f).createCell(0)
                    .setCellValue("Se alcanzó el límite de " + HistorialService.MAX_DETALLE
                            + " filas; refina los filtros para exportar el resto.");
        }
        anchos(hoja, anchos);
    }

    // --- Utilidades de escritura ---

    private int titulo(org.apache.poi.ss.usermodel.Sheet hoja, CellStyle cab, int f, String texto) {
        var fila = hoja.createRow(f);
        var celda = fila.createCell(0);
        celda.setCellValue(texto);
        celda.setCellStyle(cab);
        return f + 1;
    }

    private int par(org.apache.poi.ss.usermodel.Sheet hoja, int f, String etiqueta, long valor) {
        return par(hoja, f, etiqueta, String.valueOf(valor));
    }

    private int par(org.apache.poi.ss.usermodel.Sheet hoja, int f, String etiqueta, String valor) {
        var fila = hoja.createRow(f);
        fila.createCell(0).setCellValue(etiqueta);
        fila.createCell(1).setCellValue(valor);
        return f + 1;
    }

    private int tabla(org.apache.poi.ss.usermodel.Sheet hoja, CellStyle cab, int f, String titulo,
            List<String> columnas, List<List<String>> filas) {
        f = titulo(hoja, cab, f, titulo);
        var filaCab = hoja.createRow(f++);
        for (int i = 0; i < columnas.size(); i++) {
            var celda = filaCab.createCell(i);
            celda.setCellValue(columnas.get(i));
            celda.setCellStyle(cab);
        }
        for (var valores : filas) {
            var fila = hoja.createRow(f++);
            for (int i = 0; i < valores.size(); i++) fila.createCell(i).setCellValue(valores.get(i));
        }
        return f + 1;
    }

    private CellStyle cabecera(SXSSFWorkbook libro) {
        var estilo = libro.createCellStyle();
        Font fuente = libro.createFont();
        fuente.setBold(true);
        estilo.setFont(fuente);
        estilo.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        estilo.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return estilo;
    }

    private void anchos(org.apache.poi.ss.usermodel.Sheet hoja, int[] anchos) {
        for (int i = 0; i < anchos.length; i++) hoja.setColumnWidth(i, anchos[i] * 256);
    }

    private static String texto(Object valor) {
        if (valor == null) return "";
        if (valor instanceof java.sql.Timestamp t) return t.toLocalDateTime().format(FECHA);
        if (valor instanceof LocalDateTime t) return t.format(FECHA);
        if (valor instanceof java.time.LocalDate d) return d.toString();
        return String.valueOf(valor);
    }
}
