package com.valley.ubicate.service;

import com.valley.ubicate.dto.ImportacionDtos.*;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;
import java.io.*;
import java.util.*;
import java.util.zip.ZipInputStream;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class UsuariosExcel {
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final List<String> CABECERAS = List.of("nombre", "correoInstitucional", "rol");
    private static final Set<String> ROLES = Set.of("ADMIN", "ESTUDIANTE", "DOCENTE", "LOGISTICA", "OPERARIO");
    private final CorreoInstitucionalValidator validator;
    public UsuariosExcel(CorreoInstitucionalValidator validator) { this.validator = validator; }

    public byte[] plantilla() {
        try (var libro = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var hoja = libro.createSheet("Usuarios");
            var cabecera = hoja.createRow(0);
            for (int i = 0; i < CABECERAS.size(); i++) {
                cabecera.createCell(i).setCellValue(CABECERAS.get(i));
                hoja.setColumnWidth(i, (i == 1 ? 45 : 25) * 256);
            }
            hoja.createFreezePane(0, 1);
            libro.write(out);
            return out.toByteArray();
        } catch (IOException e) { throw new IllegalStateException("No se pudo crear la plantilla", e); }
    }

    public List<FilaExcel> leer(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) throw error(0, "archivo", "Selecciona un archivo .xlsx.");
        if (archivo.getSize() > MAX_BYTES) throw error(0, "archivo", "El archivo supera 5 MiB.");
        if (archivo.getOriginalFilename() == null || !archivo.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx"))
            throw error(0, "archivo", "Solo se permiten archivos .xlsx.");
        try (var input = archivo.getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw error(0, "archivo", "El archivo supera 5 MiB.");
            validarZip(bytes);
            try (var libro = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
                if (!libro.getWorkbookType().equals(org.apache.poi.xssf.usermodel.XSSFWorkbookType.XLSX)
                        || libro.getNumberOfSheets() != 1 || !libro.getExternalLinksTable().isEmpty())
                    throw error(0, "archivo", "Se requiere un libro .xlsx de una hoja sin vínculos externos.");
                var hoja = libro.getSheetAt(0);
                var cabecera = hoja.getRow(0);
                if (cabecera == null || cabecera.getLastCellNum() != 3) throw cabeceraInvalida();
                for (int i = 0; i < 3; i++) {
                    var celda = cabecera.getCell(i);
                    if (celda == null || celda.getCellType() != CellType.STRING
                            || !CABECERAS.get(i).equals(celda.getStringCellValue().trim())) throw cabeceraInvalida();
                }
                var errores = new ArrayList<ErrorFila>();
                var filas = new ArrayList<FilaExcel>();
                var correos = new HashSet<String>();
                for (var fila : hoja) {
                    if (fila.getRowNum() == 0 || vacia(fila)) continue;
                    if (filas.size() >= 1000) throw error(fila.getRowNum() + 1, "archivo", "Máximo 1000 usuarios por importación.");
                    int numero = fila.getRowNum() + 1;
                    String[] valores = new String[3];
                    for (int i = 0; i < 3; i++) valores[i] = texto(fila.getCell(i), numero, CABECERAS.get(i), errores);
                    for (var celda : fila) if (celda.getColumnIndex() >= 3 && !vacia(celda))
                        errores.add(new ErrorFila(numero, "columnas", "No se permiten columnas adicionales."));
                    String nombre = valores[0];
                    String correo = AccountService.normalizar(valores[1]);
                    String rol = valores[2].toUpperCase(Locale.ROOT);
                    rol = switch (rol) { case "PROFESOR" -> "DOCENTE"; case "ADMINISTRADOR" -> "ADMIN"; default -> rol; };
                    if (nombre.isBlank() || nombre.length() > 150) errores.add(new ErrorFila(numero, "nombre", "El nombre es obligatorio y admite hasta 150 caracteres."));
                    try {
                        validator.validar(correo);
                        new jakarta.mail.internet.InternetAddress(correo, true).validate();
                        if (correo.length() > 150) throw new IllegalArgumentException();
                    } catch (IllegalArgumentException | jakarta.mail.internet.AddressException
                            | com.valley.ubicate.exception.CorreoInstitucionalInvalidoException e) {
                        errores.add(new ErrorFila(numero, "correoInstitucional", "Introduce un correo institucional válido de hasta 150 caracteres."));
                    }
                    if (!correos.add(correo)) errores.add(new ErrorFila(numero, "correoInstitucional", "Correo repetido en el archivo."));
                    if (!ROLES.contains(rol)) errores.add(new ErrorFila(numero, "rol", "Rol permitido: ADMIN, ESTUDIANTE, DOCENTE, LOGISTICA u OPERARIO."));
                    filas.add(new FilaExcel(numero, nombre, correo, rol));
                }
                if (filas.isEmpty()) errores.add(new ErrorFila(2, "archivo", "El archivo no contiene usuarios."));
                if (!errores.isEmpty()) throw new ImportacionInvalidaException(errores);
                return List.copyOf(filas);
            }
        } catch (ImportacionInvalidaException e) { throw e; }
        catch (IOException | RuntimeException e) { throw error(0, "archivo", "Archivo Excel inválido, corrupto o fuera de los límites permitidos."); }
    }
    // Comprobar la expansión real antes de construir el modelo XML en memoria.
    private void validarZip(byte[] bytes) throws IOException {
        long total = 0; int entradas = 0;
        var nombres = new HashSet<String>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            java.util.zip.ZipEntry entry;
            byte[] buffer = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                if (++entradas > 100 || !nombres.add(entry.getName()) || entry.getName().endsWith("vbaProject.bin"))
                    throw error(0, "archivo", "Estructura de archivo no permitida.");
                int n;
                while ((n = zip.read(buffer)) != -1) {
                    total += n;
                    if (total > 20L * 1024 * 1024) throw error(0, "archivo", "El contenido descomprimido supera 20 MiB.");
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
        for (var celda : fila) if (!vacia(celda)) return false;
        return true;
    }
    private String texto(Cell celda, int fila, String campo, List<ErrorFila> errores) {
        if (vacia(celda)) return "";
        if (celda.getCellType() != CellType.STRING) {
            errores.add(new ErrorFila(fila, campo, "Usa texto; no se permiten fórmulas ni valores numéricos."));
            return "";
        }
        return celda.getStringCellValue().trim();
    }
    private ImportacionInvalidaException cabeceraInvalida() {
        return error(1, "cabecera", "Las columnas deben ser nombre, correoInstitucional y rol, en ese orden.");
    }
    private ImportacionInvalidaException error(int fila, String campo, String mensaje) {
        return new ImportacionInvalidaException(List.of(new ErrorFila(fila, campo, mensaje)));
    }
}
