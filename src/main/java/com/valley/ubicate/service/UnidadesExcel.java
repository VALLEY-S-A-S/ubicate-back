package com.valley.ubicate.service;

import com.valley.ubicate.dto.ImportacionDtos.ErrorFila;
import com.valley.ubicate.dto.UnidadImportacionDtos.FilaUnidad;
import com.valley.ubicate.dto.UnidadImportacionDtos.Lectura;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipInputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

// Lee la plantilla de unidades fisicas reutilizando el endurecimiento de
// UsuariosExcel: solo .xlsx, una hoja, sin vinculos externos y celdas de texto.
@Component
public class UnidadesExcel {

    public static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_FILAS = 1000;
    private static final List<String> CABECERAS = List.of("CODIGO", "CATEGORIA", "ELEMENTO", "ESPACIO");
    private static final List<String> CABECERAS_MAX =
            List.of("CODIGO", "CATEGORIA", "ELEMENTO", "ESPACIO", "ESTADO", "NOTAS");
    private static final int[] MAXIMOS = {100, 100, 150, 50, 10, 300};

    public byte[] plantilla() {
        try (var libro = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var hoja = libro.createSheet("Unidades");
            var cabecera = hoja.createRow(0);
            for (int i = 0; i < CABECERAS_MAX.size(); i++) {
                cabecera.createCell(i).setCellValue(CABECERAS_MAX.get(i));
                hoja.setColumnWidth(i, 25 * 256);
            }
            var estilo = libro.createCellStyle();
            estilo.setDataFormat(libro.createDataFormat().getFormat("@"));
            for (int i = 0; i < CABECERAS_MAX.size(); i++) {
                hoja.setDefaultColumnStyle(i, estilo);
            }
            hoja.createFreezePane(0, 1);
            libro.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo crear la plantilla", e);
        }
    }

    public Lectura leer(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) throw error(0, "archivo", "Selecciona un archivo .xlsx.");
        if (archivo.getSize() > MAX_BYTES) throw error(0, "archivo", "El archivo supera 5 MiB.");
        if (archivo.getOriginalFilename() == null
                || !archivo.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw error(0, "archivo", "Solo se permiten archivos .xlsx.");
        }
        try (var input = archivo.getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw error(0, "archivo", "El archivo supera 5 MiB.");
            validarZip(bytes);
            try (var libro = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
                if (!libro.getWorkbookType().equals(org.apache.poi.xssf.usermodel.XSSFWorkbookType.XLSX)
                        || libro.getNumberOfSheets() != 1 || !libro.getExternalLinksTable().isEmpty()) {
                    throw error(0, "archivo", "Se requiere un libro .xlsx de una hoja sin vínculos externos.");
                }
                var hoja = libro.getSheetAt(0);
                var cabecera = hoja.getRow(0);
                if (cabecera == null) throw cabeceraInvalida();
                int columnas = cabecera.getLastCellNum();
                if (columnas < CABECERAS.size() || columnas > CABECERAS_MAX.size()) throw cabeceraInvalida();
                for (int i = 0; i < columnas; i++) {
                    var celda = cabecera.getCell(i);
                    if (celda == null || celda.getCellType() != CellType.STRING
                            || !CABECERAS_MAX.get(i).equals(normalizar(celda.getStringCellValue()))) {
                        throw cabeceraInvalida();
                    }
                }

                var errores = new ArrayList<com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila>();
                var filas = new ArrayList<FilaUnidad>();
                var codigos = new HashSet<String>();
                int procesadas = 0;
                for (var fila : hoja) {
                    if (fila.getRowNum() == 0 || vacia(fila)) continue;
                    if (++procesadas > MAX_FILAS) {
                        throw error(fila.getRowNum() + 1, "archivo",
                                "Máximo " + MAX_FILAS + " unidades por importación.");
                    }
                    int numero = fila.getRowNum() + 1;
                    String[] valores = new String[columnas];
                    for (int i = 0; i < columnas; i++) {
                        valores[i] = texto(fila.getCell(i), numero, CABECERAS_MAX.get(i), errores);
                    }
                    boolean valida = true;
                    for (var celda : fila) {
                        if (celda.getColumnIndex() >= columnas && !vacia(celda)) {
                            errores.add(new com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila(
                                    numero, "No se permiten columnas adicionales."));
                            valida = false;
                        }
                    }
                    for (int i = 0; i < columnas; i++) {
                        boolean obligatorio = i < CABECERAS.size();
                        if ((obligatorio && valores[i].isBlank()) || valores[i].length() > MAXIMOS[i]) {
                            errores.add(new com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila(numero,
                                    "El campo " + CABECERAS_MAX.get(i)
                                            + (obligatorio ? " es obligatorio y admite" : " admite")
                                            + " hasta " + MAXIMOS[i] + " caracteres."));
                            valida = false;
                        }
                    }
                    String estado = columnas > 4 ? normalizar(valores[4]) : "";
                    if (!estado.isEmpty() && !estado.equals("ACTIVO") && !estado.equals("INACTIVO")) {
                        errores.add(new com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila(numero,
                                "El campo ESTADO debe ser ACTIVO o INACTIVO."));
                        valida = false;
                    }
                    String notas = columnas > 5 ? valores[5].trim() : "";
                    if (estado.equals("INACTIVO") && notas.isBlank()) {
                        errores.add(new com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila(numero,
                                "Para una unidad INACTIVO debes indicar el motivo en NOTAS."));
                        valida = false;
                    }
                    if (!valida) continue;
                    if (!codigos.add(valores[0])) {
                        errores.add(new com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila(numero,
                                "El código '" + valores[0] + "' está repetido en el archivo."));
                        continue;
                    }
                    filas.add(new FilaUnidad(numero, valores[0], valores[1], valores[2], valores[3], estado, notas));
                }
                if (filas.isEmpty() && errores.isEmpty()) {
                    errores.add(new com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila(
                            2, "El archivo no contiene unidades."));
                }
                return new Lectura(List.copyOf(filas), List.copyOf(errores));
            }
        } catch (ImportacionInvalidaException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw error(0, "archivo", "Archivo Excel inválido, corrupto o fuera de los límites permitidos.");
        }
    }

    // Comprobar la expansión real antes de construir el modelo XML en memoria.
    private void validarZip(byte[] bytes) throws IOException {
        long total = 0;
        int entradas = 0;
        var nombres = new HashSet<String>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            java.util.zip.ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                if (++entradas > 100 || !nombres.add(entry.getName())
                        || entry.getName().endsWith("vbaProject.bin")) {
                    throw error(0, "archivo", "Estructura de archivo no permitida.");
                }
                int n;
                while ((n = zip.read(buffer)) != -1) {
                    total += n;
                    if (total > 20L * 1024 * 1024) {
                        throw error(0, "archivo", "El contenido descomprimido supera 20 MiB.");
                    }
                }
            }
        }
        if (entradas == 0) throw error(0, "archivo", "El archivo no es un libro .xlsx válido.");
    }

    private boolean vacia(Cell celda) {
        return celda == null || celda.getCellType() == CellType.BLANK
                || (celda.getCellType() == CellType.STRING && celda.getStringCellValue().isBlank());
    }

    private boolean vacia(Row fila) {
        for (var celda : fila) {
            if (!vacia(celda)) return false;
        }
        return true;
    }

    static String normalizar(String valor) {
        return java.text.Normalizer.normalize(valor, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private String texto(Cell celda, int fila, String campo,
            List<com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila> errores) {
        if (vacia(celda)) return "";
        if (celda.getCellType() != CellType.STRING) {
            errores.add(new com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila(fila,
                    "El campo " + campo + " debe ser texto; no se permiten fórmulas ni valores numéricos."));
            return "";
        }
        return celda.getStringCellValue().trim();
    }

    private ImportacionInvalidaException cabeceraInvalida() {
        return error(1, "cabecera",
                "Descarga la nueva plantilla: CODIGO, CATEGORIA, ELEMENTO, ESPACIO y, "
                        + "opcionalmente, ESTADO y NOTAS, en ese orden.");
    }

    private ImportacionInvalidaException error(int fila, String campo, String mensaje) {
        return new ImportacionInvalidaException(List.of(new ErrorFila(fila, campo, mensaje)));
    }
}
