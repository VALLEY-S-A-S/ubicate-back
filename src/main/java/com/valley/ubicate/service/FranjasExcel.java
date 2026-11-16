package com.valley.ubicate.service;

import com.valley.ubicate.dto.FranjaImportDtos.FilaFranja;
import com.valley.ubicate.dto.ImportacionDtos.ErrorFila;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipInputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class FranjasExcel {
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    public static final int MAX_FILAS = 10_000;

    //orden real de la hoja HORARIOS del libro de programacion de salones.
    //GR es el numero oficial del grupo y LUGAR la ubicacion de referencia.
    private static final List<String> CABECERAS = List.of(
            "SEDE", "PLAN", "JOR", "SEM", "CODIGO", "GR", "CATALOGO ASIGNATURA - SRA",
            "PAT", "CUPO", "SALA SIST", "DOCENTE", "DIA", "INICIO", "FINAL", "FRN", "SALON", "LUGAR");

    private static final Map<String, Integer> DIAS = Map.of(
            "LUN", 1, "MAR", 2, "MIE", 3, "JUE", 4, "VIE", 5, "SAB", 6, "DOM", 7);

    private static final Set<String> FRANJAS = Set.of("AM", "PM", "XC");
    private static final Set<String> JORNADAS = Set.of("DIU", "NOC");

    //una fila que no puede representar una clase (sin docente, sin día o con
    //horario incoherente) se omite y se reporta en vez de bloquear la carga
    //completa. El resto de errores sigue deteniendo la importación.
    private static final Set<String> CAMPOS_OMISIBLES = Set.of(
            "DOCENTE", "DIA", "INICIO", "FINAL", "FRN");

    private static final DateTimeFormatter HORA = DateTimeFormatter
            .ofPattern("h:mm:ss a", Locale.US)
            .withResolverStyle(ResolverStyle.SMART);

    //resultado de leer un libro: las filas válidas y el número de las que se
    //descartaron por no poder formar una clase.
    public record Lectura(List<FilaFranja> filas, List<Integer> omitidas) {}

    public byte[] plantilla() {
        try (var libro = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var hoja = libro.createSheet("HORARIOS");
            var cabecera = hoja.createRow(0);
            for (int i = 0; i < CABECERAS.size(); i++) {
                cabecera.createCell(i).setCellValue(CABECERAS.get(i));
                hoja.setColumnWidth(i, 22 * 256);
            }
            var ejemplo = hoja.createRow(1);
            String[] fila = {
                    "PALMIRA", "2135", "DIU", "4", "102129C", "50",
                    "SISTEMAS DE PRODUCCIÓN AGROFORESTAL I",
                    "NO", "30", "NO", "DIEGO MARIA ESCOBAR RIVERO", "JUE",
                    "2:00:00 PM", "4:00:00 PM", "PM", "109", "BLOQUE A - 1er Piso"
            };
            for (int i = 0; i < fila.length; i++) ejemplo.createCell(i).setCellValue(fila[i]);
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
        if (archivo.getOriginalFilename() == null || !archivo.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx"))
            throw error(0, "archivo", "Solo se permiten archivos .xlsx.");
        try (var input = archivo.getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw error(0, "archivo", "El archivo supera 5 MiB.");
            validarZip(bytes);
            try (var libro = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
                // Se aceptan libros con varias hojas y con vínculos externos (POI no
                // descarga nada al leer): se usa la primera hoja con la cabecera válida.
                var hoja = hojaValida(libro);
                if (hoja == null) throw cabeceraInvalida();
                var errores = new ArrayList<ErrorFila>();
                var filas = new ArrayList<FilaFranja>();
                var omitidas = new ArrayList<Integer>();
                for (var fila : hoja) {
                    if (fila.getRowNum() == 0 || vacia(fila)) continue;
                    if (filas.size() + omitidas.size() >= MAX_FILAS)
                        throw error(fila.getRowNum() + 1, "archivo", "Máximo " + MAX_FILAS + " filas por importación.");
                    var erroresFila = new ArrayList<ErrorFila>();
                    for (var celda : fila)
                        if (celda.getColumnIndex() >= CABECERAS.size() && !vacia(celda))
                            erroresFila.add(new ErrorFila(fila.getRowNum() + 1, "columnas",
                                    "No se permiten columnas después de LUGAR."));
                    var parseada = parsearFila(fila, erroresFila);
                    if (erroresFila.isEmpty()) {
                        filas.add(parseada);
                    } else if (omisible(erroresFila)) {
                        omitidas.add(fila.getRowNum() + 1);
                    } else {
                        errores.addAll(erroresFila);
                    }
                }
                if (filas.isEmpty()) errores.add(new ErrorFila(2, "archivo", "El archivo no contiene franjas."));
                if (!errores.isEmpty()) throw new ImportacionInvalidaException(errores);
                return new Lectura(List.copyOf(filas), List.copyOf(omitidas));
            }
        } catch (ImportacionInvalidaException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw error(0, "archivo", "Archivo Excel inválido, corrupto o fuera de los límites permitidos.");
        }
    }

    private static boolean omisible(List<ErrorFila> errores) {
        return errores.stream().allMatch(e -> CAMPOS_OMISIBLES.contains(e.campo()));
    }

    private Sheet hojaValida(XSSFWorkbook libro) {
        for (int i = 0; i < libro.getNumberOfSheets(); i++) {
            var hoja = libro.getSheetAt(i);
            if (cabeceraValida(hoja)) return hoja;
        }
        return null;
    }

    private boolean cabeceraValida(Sheet hoja) {
        var cabecera = hoja.getRow(0);
        if (cabecera == null || cabecera.getLastCellNum() != CABECERAS.size()) return false;
        for (int i = 0; i < CABECERAS.size(); i++) {
            var celda = cabecera.getCell(i);
            if (celda == null || celda.getCellType() != CellType.STRING
                    || !normalizar(CABECERAS.get(i)).equals(normalizar(celda.getStringCellValue())))
                return false;
        }
        return true;
    }

    private FilaFranja parsearFila(Row fila, List<ErrorFila> errores) {
        int numero = fila.getRowNum() + 1;
        String sede = texto(fila.getCell(0), numero, "SEDE", errores);
        String plan = identificacion(fila.getCell(1), numero, "PLAN", errores);
        String jornada = texto(fila.getCell(2), numero, "JOR", errores);
        Integer semestre = entero(fila.getCell(3), numero, "SEM", errores);
        String codigo = texto(fila.getCell(4), numero, "CODIGO", errores);
        String numeroGrupo = identificacion(fila.getCell(5), numero, "GR", errores);
        String nombreAsignatura = texto(fila.getCell(6), numero, "CATALOGO ASIGNATURA - SRA", errores);
        Boolean virtual = siNoOpcional(fila.getCell(7), numero, "PAT", errores);
        Integer cupo = entero(fila.getCell(8), numero, "CUPO", errores);
        boolean salaSist = siNo(fila.getCell(9), numero, "SALA SIST", errores);
        String docente = texto(fila.getCell(10), numero, "DOCENTE", errores);
        Integer dia = dia(fila.getCell(11), numero, errores);
        LocalTime inicio = hora(fila.getCell(12), numero, "INICIO", errores);
        LocalTime fin = hora(fila.getCell(13), numero, "FINAL", errores);
        String franja = franja(fila.getCell(14), numero, errores);
        if (franja == null && inicio != null) franja = franjaPorHora(inicio);
        if (franja == null)
            errores.add(new ErrorFila(numero, "FRN", "La franja es obligatoria (AM, PM o XC)."));
        String salon = identificacion(fila.getCell(15), numero, "SALON", errores);
        String lugar = textoInformativo(fila.getCell(16));

        if (sede.isBlank()) errores.add(new ErrorFila(numero, "SEDE", "La sede es obligatoria."));
        if (plan.isBlank()) errores.add(new ErrorFila(numero, "PLAN", "El plan es obligatorio."));
        if (numeroGrupo.isBlank())
            errores.add(new ErrorFila(numero, "GR", "El número de grupo es obligatorio."));
        else if (numeroGrupo.length() > 10)
            errores.add(new ErrorFila(numero, "GR", "El número de grupo no puede superar 10 caracteres."));
        if (!jornada.isBlank() && !JORNADAS.contains(normalizar(jornada)))
            errores.add(new ErrorFila(numero, "JOR", "Jornada permitida: DIU o NOC."));
        if (semestre != null && (semestre < 1 || semestre > 20))
            errores.add(new ErrorFila(numero, "SEM", "El semestre debe estar entre 1 y 20."));
        if (codigo.isBlank()) errores.add(new ErrorFila(numero, "CODIGO", "El código de asignatura es obligatorio."));
        if (nombreAsignatura.isBlank()) errores.add(new ErrorFila(numero, "CATALOGO ASIGNATURA - SRA", "El nombre de la asignatura es obligatorio."));
        if (cupo != null && cupo < 0) errores.add(new ErrorFila(numero, "CUPO", "El cupo no puede ser negativo."));
        if (docente.isBlank()) errores.add(new ErrorFila(numero, "DOCENTE", "El docente es obligatorio."));
        else if (esValorDeError(docente))
            errores.add(new ErrorFila(numero, "DOCENTE",
                    "El docente es un valor de error de Excel (" + docente + ")."));
        if (inicio != null && fin != null && !inicio.isBefore(fin))
            errores.add(new ErrorFila(numero, "INICIO", "La hora de inicio debe ser anterior a la de final."));

        String jor = JORNADAS.contains(normalizar(jornada)) ? ("DIU".equals(normalizar(jornada)) ? "DIURNA" : "NOCTURNA") : null;
        return new FilaFranja(numero, sede, plan, jor, semestre,
                normalizar(codigo), numeroGrupo.trim(), nombreAsignatura.trim(), virtual, cupo, salaSist,
                docente.trim(), dia, inicio, fin, franja, salon.trim(), lugar);
    }

    private void validarZip(byte[] bytes) throws IOException {
        long total = 0;
        int entradas = 0;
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

    //LUGAR es una columna informativa con el resultado de una búsqueda del
    //propio libro: se toma lo que se pueda leer y nunca invalida la fila.
    private String textoInformativo(Cell celda) {
        if (celda == null) return "";
        return switch (celda.getCellType()) {
            case STRING -> celda.getStringCellValue().trim();
            case NUMERIC -> DateUtil.isCellDateFormatted(celda)
                    ? "" : String.valueOf((long) celda.getNumericCellValue());
            default -> "";
        };
    }

    private String identificacion(Cell celda, int fila, String campo, List<ErrorFila> errores) {
        if (!vacia(celda) && celda.getCellType() == CellType.NUMERIC) {
            double n = celda.getNumericCellValue();
            if (!DateUtil.isCellDateFormatted(celda) && Double.isFinite(n) && n >= 0 && n == Math.rint(n) && n < 1e15)
                return java.math.BigDecimal.valueOf(n).toBigIntegerExact().toString();
            errores.add(new ErrorFila(fila, campo, "Usa texto o un entero de hasta 15 dígitos."));
            return "";
        }
        return texto(celda, fila, campo, errores);
    }

    private Integer entero(Cell celda, int fila, String campo, List<ErrorFila> errores) {
        if (vacia(celda)) return null;
        if (celda.getCellType() == CellType.NUMERIC) {
            double n = celda.getNumericCellValue();
            if (Double.isFinite(n) && n == Math.rint(n)) return (int) n;
            errores.add(new ErrorFila(fila, campo, "Debe ser un número entero."));
            return null;
        }
        if (celda.getCellType() == CellType.STRING) {
            try {
                return Integer.parseInt(celda.getStringCellValue().trim());
            } catch (NumberFormatException e) {
                errores.add(new ErrorFila(fila, campo, "Debe ser un número entero."));
                return null;
            }
        }
        errores.add(new ErrorFila(fila, campo, "Debe ser un número entero."));
        return null;
    }

    private boolean siNo(Cell celda, int fila, String campo, List<ErrorFila> errores) {
        String valor = texto(celda, fila, campo, errores);
        if (valor.isBlank()) {
            errores.add(new ErrorFila(fila, campo, "Indica SI o NO."));
            return false;
        }
        String norm = normalizar(valor);
        if (!norm.equals("SI") && !norm.equals("NO")) {
            errores.add(new ErrorFila(fila, campo, "Indica SI o NO."));
            return false;
        }
        return norm.equals("SI");
    }

    private Boolean siNoOpcional(Cell celda, int fila, String campo, List<ErrorFila> errores) {
        String valor = texto(celda, fila, campo, errores);
        if (valor.isBlank()) return null;
        String norm = normalizar(valor);
        if (!norm.equals("SI") && !norm.equals("NO")) {
            errores.add(new ErrorFila(fila, campo, "Indica SI o NO."));
            return null;
        }
        return norm.equals("SI");
    }

    private Integer dia(Cell celda, int fila, List<ErrorFila> errores) {
        String valor = normalizar(texto(celda, fila, "DIA", errores));
        if (valor.isBlank()) {
            errores.add(new ErrorFila(fila, "DIA", "El día es obligatorio (LUN, MAR, MIE, JUE, VIE, SAB o DOM)."));
            return null;
        }
        Integer d = DIAS.get(valor);
        if (d == null) errores.add(new ErrorFila(fila, "DIA", "Día inválido (LUN, MAR, MIE, JUE, VIE, SAB o DOM)."));
        return d;
    }

    private LocalTime hora(Cell celda, int fila, String campo, List<ErrorFila> errores) {
        if (!vacia(celda) && celda.getCellType() == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(celda)) return celda.getLocalDateTimeCellValue().toLocalTime();
            errores.add(new ErrorFila(fila, campo, "Hora inválida (formato 12h, ej. 2:00:00 PM)."));
            return null;
        }
        String valor = texto(celda, fila, campo, errores);
        if (valor.isBlank()) {
            errores.add(new ErrorFila(fila, campo, "La hora es obligatoria (ej. 2:00:00 PM)."));
            return null;
        }
        try {
            return LocalTime.parse(valor.toUpperCase(Locale.ROOT), HORA);
        } catch (java.time.format.DateTimeParseException e) {
            errores.add(new ErrorFila(fila, campo, "Hora inválida (formato 12h, ej. 2:00:00 PM)."));
            return null;
        }
    }

    private String franja(Cell celda, int fila, List<ErrorFila> errores) {
        String valor = normalizar(texto(celda, fila, "FRN", errores));
        if (valor.isBlank()) return null;
        if (!FRANJAS.contains(valor)) {
            errores.add(new ErrorFila(fila, "FRN", "Franja inválida (AM, PM o XC)."));
            return null;
        }
        return valor;
    }

    //el libro no siempre trae FRN: se completa con la hora de inicio para no
    //rechazar una clase por un dato derivable. AM antes del mediodía, PM hasta
    //las seis de la tarde y XC a partir de ahí.
    private String franjaPorHora(LocalTime inicio) {
        int hora = inicio.getHour();
        if (hora < 12) return "AM";
        return hora < 18 ? "PM" : "XC";
    }

    public static String normalizar(String valor) {
        if (valor == null) return "";
        return java.text.Normalizer.normalize(valor, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    //las celdas de error de Excel (p.ej. #N/D) no son un nombre de docente real.
    public static boolean esValorDeError(String valor) {
        return valor != null && valor.trim().startsWith("#");
    }

    private ImportacionInvalidaException cabeceraInvalida() {
        return error(1, "cabecera",
                "Descarga la nueva plantilla: " + String.join(", ", CABECERAS) + ", en ese orden.");
    }

    private ImportacionInvalidaException error(int fila, String campo, String mensaje) {
        return new ImportacionInvalidaException(List.of(new ErrorFila(fila, campo, mensaje)));
    }
}
