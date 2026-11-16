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
            "SEDE", "PLAN", "JOR", "SEM", "CODIGO", "GR", "CATALOGO ASIGNATURA - SRA",
            "PAT", "CUPO", "SALA SIST", "DOCENTE", "DIA", "INICIO", "FINAL", "FRN", "SALON", "LUGAR");

    private final FranjasExcel excel = new FranjasExcel();

    @Test
    void leer_archivoValido_parsaLasFilas() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "SISTEMAS DE PRODUCCIÓN AGROFORESTAL I",
                        "NO", "30", "NO", "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM",
                        "PM", "109", "BLOQUE A - 1er Piso"},
                {"PALMIRA", "3841", "NOC", "1", "801003C", "51", "CÁLCULO",
                        "SI", "52", "NO", "EDUAR VALENCIA MORALES", "JUE", "6:00:00 PM", "9:00:00 PM",
                        "XC", "", ""}
        });

        var filas = excel.leer(archivo).filas();

        assertThat(filas).hasSize(2);
        assertThat(filas.get(0).semestre()).isEqualTo(4);
        assertThat(filas.get(0).jornada()).isEqualTo("DIURNA");
        assertThat(filas.get(0).codigoAsignatura()).isEqualTo("102129C");
        assertThat(filas.get(0).numeroGrupo()).isEqualTo("50");
        assertThat(filas.get(0).lugar()).isEqualTo("BLOQUE A - 1er Piso");
        assertThat(filas.get(0).diaSemana()).isEqualTo(4);
        assertThat(filas.get(0).horaInicio()).hasHour(14);
        assertThat(filas.get(0).virtual()).isFalse();
        assertThat(filas.get(1).numeroGrupo()).isEqualTo("51");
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
    void leer_grVacio_lanza() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "", "X", "NO", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109", ""}
        });

        assertThatThrownBy(() -> excel.leer(archivo)).isInstanceOf(ImportacionInvalidaException.class);
    }

    @Test
    void leer_inicioNoAnteriorAFinal_lanza() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "3:00:00 PM", "6:00:00 AM", "PM", "109", ""}
        });

        assertThatThrownBy(() -> excel.leer(archivo)).isInstanceOf(ImportacionInvalidaException.class);
    }

    @Test
    void leer_patVacio_virtualNulo() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109", ""}
        });

        var filas = excel.leer(archivo).filas();

        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).virtual()).isNull();
    }

    @Test
    void leer_docenteConValorDeError_seOmiteLaFila() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                        "#N/D", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109", ""},
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109", ""}
        });

        var lectura = excel.leer(archivo);

        assertThat(lectura.filas()).hasSize(1);
        assertThat(lectura.omitidas()).containsExactly(2);
    }

    @Test
    void leer_docenteVacio_seOmiteLaFila() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                        "", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109", ""},
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109", ""}
        });

        assertThat(excel.leer(archivo).omitidas()).containsExactly(2);
    }

    @Test
    void leer_todasLasFilasOmitidas_lanza() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                        "", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109", ""}
        });

        assertThatThrownBy(() -> excel.leer(archivo)).isInstanceOf(ImportacionInvalidaException.class);
    }

    @Test
    void leer_franjaVacia_laDerivaDeLaHoraDeInicio() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "1:00:00 PM", "3:00:00 PM", "", "109", ""},
                {"PALMIRA", "2135", "NOC", "4", "801003C", "51", "Y", "SI", "30", "NO",
                        "EDUAR VALENCIA MORALES", "MAR", "6:00:00 PM", "9:00:00 PM", "", "", ""}
        });

        var lectura = excel.leer(archivo);

        assertThat(lectura.omitidas()).isEmpty();
        assertThat(lectura.filas()).hasSize(2);
        assertThat(lectura.filas().get(0).franja()).isEqualTo("PM");
        assertThat(lectura.filas().get(1).franja()).isEqualTo("XC");
    }

    @Test
    void leer_horaInvertida_seOmiteLaFila() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2725", "DIU", "2", "111021C", "51", "X", "NO", "25", "NO",
                        "JAIME ALBERTO FLOREZ PIAMBA", "JUE", "3:00:00 PM", "6:00:00 AM", "PM", "214", ""},
                {"PALMIRA", "2725", "DIU", "2", "111021C", "51", "X", "NO", "25", "NO",
                        "JAIME ALBERTO FLOREZ PIAMBA", "JUE", "1:00:00 PM", "3:00:00 PM", "PM", "214", ""}
        });

        var lectura = excel.leer(archivo);

        assertThat(lectura.omitidas()).containsExactly(2);
        assertThat(lectura.filas()).hasSize(1);
    }

    @Test
    void leer_filaSinSedeYSinDocente_lanza() throws Exception {
        var archivo = archivo(new String[][] {
                {"", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                        "", "JUE", "2:00:00 PM", "4:00:00 PM", "", "109", ""}
        });

        assertThatThrownBy(() -> excel.leer(archivo)).isInstanceOf(ImportacionInvalidaException.class);
    }

    @Test
    void leer_franjaInvalida_lanza() throws Exception {
        var archivo = archivo(new String[][] {
                {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                        "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "ZZ", "109", ""}
        });

        assertThatThrownBy(() -> excel.leer(archivo)).isInstanceOf(ImportacionInvalidaException.class);
    }

    @Test
    void leer_formatoNoXlsx_lanza() {
        var archivo = new MockMultipartFile("archivo", "franjas.csv", null, new byte[] {1});
        assertThatThrownBy(() -> excel.leer(archivo)).isInstanceOf(ImportacionInvalidaException.class);
    }

    @Test
    void plantilla_generaCabeceraEsperada() throws Exception {
        var bytes = excel.plantilla();
        assertThat(bytes).isNotEmpty();

        var libro = new XSSFWorkbook(new java.io.ByteArrayInputStream(bytes));
        var cabecera = libro.getSheetAt(0).getRow(0);
        assertThat(cabecera.getLastCellNum()).isEqualTo((short) CABECERAS.size());
        for (int i = 0; i < CABECERAS.size(); i++)
            assertThat(cabecera.getCell(i).getStringCellValue()).isEqualTo(CABECERAS.get(i));
        assertThat(libro.getSheetAt(0).getRow(1).getCell(5).getStringCellValue()).isEqualTo("50");
        libro.close();
    }

    @Test
    void leer_salonNumerico_loConvierteATexto() throws Exception {
        var libro = new XSSFWorkbook();
        var hoja = libro.createSheet("HORARIOS");
        escribirCabecera(hoja);
        var fila = hoja.createRow(1);
        String[] datos = {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM"};
        for (int i = 0; i < datos.length; i++) fila.createCell(i).setCellValue(datos[i]);
        fila.createCell(15).setCellValue(109);

        var filas = excel.leer(comoArchivo(libro)).filas();

        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).salon()).isEqualTo("109");
    }

    @Test
    void leer_horaComoCeldaDeTiempo_loParsea() throws Exception {
        var libro = new XSSFWorkbook();
        var hoja = libro.createSheet("HORARIOS");
        escribirCabecera(hoja);
        var fila = hoja.createRow(1);
        String[] datos = {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                "DIEGO MARIA ESCOBAR RIVERO", "JUE", null, null, "PM", "109"};
        for (int i = 0; i < datos.length; i++)
            if (datos[i] != null) fila.createCell(i).setCellValue(datos[i]);
        var estilo = libro.createCellStyle();
        estilo.setDataFormat(libro.createDataFormat().getFormat("h:mm:ss AM/PM"));
        var celdaInicio = fila.createCell(12);
        celdaInicio.setCellValue(java.time.LocalDateTime.of(2024, 1, 1, 14, 0));
        celdaInicio.setCellStyle(estilo);
        var celdaFin = fila.createCell(13);
        celdaFin.setCellValue(java.time.LocalDateTime.of(2024, 1, 1, 16, 0));
        celdaFin.setCellStyle(estilo);

        var filas = excel.leer(comoArchivo(libro)).filas();

        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).horaInicio()).hasHour(14).hasMinute(0);
        assertThat(filas.get(0).horaFin()).hasHour(16);
    }

    @Test
    void leer_lugarConFormulaDeError_noInvalidaLaFila() throws Exception {
        var libro = new XSSFWorkbook();
        var hoja = libro.createSheet("HORARIOS");
        escribirCabecera(hoja);
        var fila = hoja.createRow(1);
        String[] datos = {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109"};
        for (int i = 0; i < datos.length; i++) fila.createCell(i).setCellValue(datos[i]);
        var celdaLugar = fila.createCell(16);
        celdaLugar.setCellErrorValue((byte) 42);

        var filas = excel.leer(comoArchivo(libro)).filas();

        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).lugar()).isEmpty();
    }

    @Test
    void leer_variasHojas_usaLaQueTieneLaCabecera() throws Exception {
        var libro = new XSSFWorkbook();
        var otra = libro.createSheet("ESPACIOS");
        otra.createRow(0).createCell(0).setCellValue("SALÓN");
        var hoja = libro.createSheet("HORARIOS");
        escribirCabecera(hoja);
        var fila = hoja.createRow(1);
        String[] datos = {"PALMIRA", "2135", "DIU", "4", "102129C", "50", "X", "NO", "30", "NO",
                "DIEGO MARIA ESCOBAR RIVERO", "JUE", "2:00:00 PM", "4:00:00 PM", "PM", "109", ""};
        for (int i = 0; i < datos.length; i++) fila.createCell(i).setCellValue(datos[i]);

        var filas = excel.leer(comoArchivo(libro)).filas();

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
            var hoja = libro.createSheet("HORARIOS");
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
