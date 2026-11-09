package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.valley.ubicate.exception.ImportacionInvalidaException;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class FranjasExcelTest {

    private static final List<String> CABECERAS = List.of(
            "SEDE", "PLAN", "JOR", "SEM", "CODIGO", "CATALOGO ASIGNATURA - SRA",
            "PAT", "CUPO", "SALA SIST", "DOCENTE", "DIA", "INICIO", "FINAL", "FRN", "SALON");

    private final FranjasExcel excel = new FranjasExcel();

    @Test
    void leer_archivoValido_parsaLasFilas() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "SISTEMAS DE PRODUCCIÓN AGROFORESTAL I",
                        "NO", "30", "NO", "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109"},
                {"PALMIRA", "3841", "NOC", "1", "801003C", "CÁLCULO",
                        "SI", "52", "NO", "EDUAR VALENCIA MORALES", "JUE", "6:00:00 PM", "9:00:00 PM", "XC", ""}
        });

        var filas = excel.leer(archivo);

        assertThat(filas).hasSize(2);
        assertThat(filas.get(0).semestre()).isEqualTo(4);
        assertThat(filas.get(0).jornada()).isEqualTo("DIURNA");
        assertThat(filas.get(0).codigoAsignatura()).isEqualTo("102129C");
        assertThat(filas.get(0).diaSemana()).isEqualTo(4);
        assertThat(filas.get(0).horaInicio()).hasHour(14);
        assertThat(filas.get(0).virtual()).isFalse();
        assertThat(filas.get(1).virtual()).isTrue();
        assertThat(filas.get(1).jornada()).isEqualTo("NOCTURNA");
    }

    @Test
    void leer_cabeceraIncorrecta_lanza() throws Exception {
        var archivo = archivo(new String[0][]);
        var libro = new XSSFWorkbook(new java.io.ByteArrayInputStream(archivo.getBytes()));
        libro.getSheetAt(0).getRow(0).getCell(0).setCellValue("OTRO");
        try (var out = new ByteArrayOutputStream()) {
            libro.write(out);
            var corregido = new MockMultipartFile("archivo", "franjas.xlsx", null, out.toByteArray());
            assertThatThrownBy(() -> excel.leer(corregido)).isInstanceOf(ImportacionInvalidaException.class);
        }
    }

    @Test
    void leer_inicioNoAnteriorAFinal_lanza() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "X", "NO", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "3:00:00 PM", "6:00:00 AM", "PM", "109"}
        });

        assertThatThrownBy(() -> excel.leer(archivo)).isInstanceOf(ImportacionInvalidaException.class);
    }

    @Test
    void leer_patVacio_virtualNulo() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "X", "", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109"}
        });

        var filas = excel.leer(archivo);

        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).virtual()).isNull();
    }

    @Test
    void leer_franjaInvalida_lanza() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "X", "NO", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "ZZ", "109"}
        });

        assertThatThrownBy(() -> excel.leer(archivo)).isInstanceOf(ImportacionInvalidaException.class);
    }

    @Test
    void leer_formatoNoXlsx_lanza() {
        var archivo = new MockMultipartFile("archivo", "franjas.csv", null, new byte[] {1});
        assertThatThrownBy(() -> excel.leer(archivo)).isInstanceOf(ImportacionInvalidaException.class);
    }

    @Test
    void plantilla_generaCabeceraEsperada() {
        var bytes = excel.plantilla();
        assertThat(bytes).isNotEmpty();
    }

    @Test
    void leer_salonNumerico_loConvierteATexto() throws Exception {
        var libro = new XSSFWorkbook();
        var hoja = libro.createSheet("Franjas");
        escribirCabecera(hoja);
        var fila = hoja.createRow(1);
        String[] datos = {"PALMIRA", "2135", "DIU", "4", "102129C", "X", "NO", "30", "NO",
                "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM"};
        for (int i = 0; i < datos.length; i++) fila.createCell(i).setCellValue(datos[i]);
        fila.createCell(14).setCellValue(109);

        var filas = excel.leer(comoArchivo(libro));

        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).salon()).isEqualTo("109");
    }

    @Test
    void leer_horaComoCeldaDeTiempo_loParsea() throws Exception {
        var libro = new XSSFWorkbook();
        var hoja = libro.createSheet("Franjas");
        escribirCabecera(hoja);
        var fila = hoja.createRow(1);
        String[] datos = {"PALMIRA", "2135", "DIU", "4", "102129C", "X", "NO", "30", "NO",
                "DIEGO MARIA ESCOBAR RIVERO", "JUE", null, null, "PM", "109"};
        for (int i = 0; i < datos.length; i++)
            if (datos[i] != null) fila.createCell(i).setCellValue(datos[i]);
        var estilo = libro.createCellStyle();
        estilo.setDataFormat(libro.createDataFormat().getFormat("h:mm:ss AM/PM"));
        var celdaInicio = fila.createCell(11);
        celdaInicio.setCellValue(java.time.LocalDateTime.of(2024, 1, 1, 14, 0));
        celdaInicio.setCellStyle(estilo);
        var celdaFin = fila.createCell(12);
        celdaFin.setCellValue(java.time.LocalDateTime.of(2024, 1, 1, 16, 0));
        celdaFin.setCellStyle(estilo);

        var filas = excel.leer(comoArchivo(libro));

        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).horaInicio()).hasHour(14).hasMinute(0);
        assertThat(filas.get(0).horaFin()).hasHour(16);
    }

    @Test
    void leer_variasHojas_usaLaQueTieneLaCabecera() throws Exception {
        var libro = new XSSFWorkbook();
        var otra = libro.createSheet("Resumen");
        otra.createRow(0).createCell(0).setCellValue("Notas");
        var hoja = libro.createSheet("Franjas");
        escribirCabecera(hoja);
        var fila = hoja.createRow(1);
        String[] datos = {"PALMIRA", "2135", "DIU", "4", "102129C", "X", "NO", "30", "NO",
                "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109"};
        for (int i = 0; i < datos.length; i++) fila.createCell(i).setCellValue(datos[i]);

        var filas = excel.leer(comoArchivo(libro));

        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).salon()).isEqualTo("109");
    }

    private void escribirCabecera(org.apache.poi.ss.usermodel.Sheet hoja) {
        var cabecera = hoja.createRow(0);
        for (int i = 0; i < CABECERAS.size(); i++) cabecera.createCell(i).setCellValue(CABECERAS.get(i));
    }

    private MockMultipartFile comoArchivo(XSSFWorkbook libro) throws Exception {
        try (var out = new ByteArrayOutputStream()) {
            libro.write(out);
            libro.close();
            return new MockMultipartFile("archivo", "franjas.xlsx", null, out.toByteArray());
        }
    }

    private MockMultipartFile archivo(String[][] filas) throws Exception {
        try (var libro = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var hoja = libro.createSheet("Franjas");
            var cabecera = hoja.createRow(0);
            for (int i = 0; i < CABECERAS.size(); i++) cabecera.createCell(i).setCellValue(CABECERAS.get(i));
            for (int r = 0; r < filas.length; r++) {
                var fila = hoja.createRow(r + 1);
                for (int c = 0; c < filas[r].length; c++) fila.createCell(c).setCellValue(filas[r][c]);
            }
            libro.write(out);
            return new MockMultipartFile("archivo", "franjas.xlsx", null, out.toByteArray());
        }
    }
}
