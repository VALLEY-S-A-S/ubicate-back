package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;
import java.io.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class UsuariosExcelTest {
    final UsuariosExcel excel = new UsuariosExcel(new CorreoInstitucionalValidator());
    interface Edicion { void aplicar(XSSFWorkbook libro); }
    byte[] libro(Edicion edicion) throws Exception {
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(excel.plantilla())); var out = new ByteArrayOutputStream()) {
            edicion.aplicar(libro); libro.write(out); return out.toByteArray();
        }
    }
    static void fila(XSSFWorkbook libro, int numero, String nombre, String correo, String rol) {
        var row = libro.getSheetAt(0).createRow(numero);
        row.createCell(0).setCellValue(nombre); row.createCell(1).setCellValue(correo); row.createCell(2).setCellValue(rol);
    }
    MockMultipartFile archivo(byte[] bytes) { return new MockMultipartFile("archivo", "usuarios.xlsx", "application/octet-stream", bytes); }
    @Test void plantillaConCabeceraSinUsuarios() {
        assertThatThrownBy(() -> excel.leer(archivo(excel.plantilla())))
                .isInstanceOfSatisfying(ImportacionInvalidaException.class, e -> assertThat(e.getErrores().getFirst().mensaje()).contains("no contiene"));
    }
    @Test void normalizaAliasYCorreoConservandoNumeroFila() throws Exception {
        var bytes = libro(l -> {
            fila(l, 1, "  Alejandro  ", "  ALEJO@correounivalle.edu.co  ", "administrador");
            fila(l, 3, "Docente", "doc@correounivalle.edu.co", "Profesor");
            fila(l, 5, "", "", "");
        });
        var filas = excel.leer(archivo(bytes));
        assertThat(filas).hasSize(2);
        assertThat(filas.getFirst().nombre()).isEqualTo("Alejandro");
        assertThat(filas.getFirst().correoInstitucional()).isEqualTo("alejo@correounivalle.edu.co");
        assertThat(filas.getFirst().rol()).isEqualTo("ADMIN");
        assertThat(filas.getLast().rol()).isEqualTo("DOCENTE");
        assertThat(filas.getLast().fila()).isEqualTo(4);
    }
    @Test void acumulaErroresDeDatosYDuplicados() throws Exception {
        var bytes = libro(l -> {
            fila(l, 1, "A", "a@correounivalle.edu.co", "ESTUDIANTE");
            fila(l, 2, "B", " A@CORREOUNIVALLE.EDU.CO ", "INVALIDO");
            fila(l, 3, "", "a..b@correounivalle.edu.co", "LOGISTICA");
            fila(l, 4, "C", "c@gmail.com", "OPERARIO");
        });
        assertThatThrownBy(() -> excel.leer(archivo(bytes)))
                .isInstanceOfSatisfying(ImportacionInvalidaException.class, e -> {
                    assertThat(e.getErrores()).extracting(x -> x.fila()).contains(3, 4, 5);
                    assertThat(e.getErrores()).extracting(x -> x.campo()).contains("rol", "nombre", "correoInstitucional");
                });
    }
    @Test void rechazaFormulasInclusoSiResultadoPareceTexto() throws Exception {
        var bytes = libro(l -> { fila(l, 1, "A", "a@correounivalle.edu.co", "ADMIN"); l.getSheetAt(0).getRow(1).getCell(0).setCellFormula("\"Administrador\""); });
        assertThatThrownBy(() -> excel.leer(archivo(bytes))).isInstanceOf(ImportacionInvalidaException.class);
    }
    @Test void rechazaColumnasExtraCabecerasModificadasYSegundaHoja() throws Exception {
        for (Edicion edicion : java.util.List.<Edicion>of(
                l -> l.createSheet("Otra"),
                l -> l.getSheetAt(0).getRow(0).getCell(0).setCellValue("Nombre"),
                l -> { fila(l, 1, "A", "a@correounivalle.edu.co", "ADMIN"); l.getSheetAt(0).getRow(1).createCell(3).setCellValue("extra"); })) {
            assertThatThrownBy(() -> excel.leer(archivo(libro(edicion)))).isInstanceOf(ImportacionInvalidaException.class);
        }
    }
    @Test void admiteMilYRechazaMilUno() throws Exception {
        var mil = libro(l -> { for (int i=1; i<=1000; i++) fila(l, i, "Nombre", "u"+i+"@correounivalle.edu.co", "ESTUDIANTE"); });
        assertThat(excel.leer(archivo(mil))).hasSize(1000);
        var extra = libro(l -> { for (int i=1; i<=1001; i++) fila(l, i, "Nombre", "u"+i+"@correounivalle.edu.co", "ESTUDIANTE"); });
        assertThatThrownBy(() -> excel.leer(archivo(extra))).isInstanceOf(ImportacionInvalidaException.class);
    }
    @Test void rechazaCorruptosExtensionTamanoYZipExpandido() throws Exception {
        assertThatThrownBy(() -> excel.leer(archivo(new byte[]{1,2,3}))).isInstanceOf(ImportacionInvalidaException.class);
        assertThatThrownBy(() -> excel.leer(new MockMultipartFile("archivo", "u.xls", null, excel.plantilla()))).isInstanceOf(ImportacionInvalidaException.class);
        assertThatThrownBy(() -> excel.leer(archivo(new byte[UsuariosExcel.MAX_BYTES+1]))).isInstanceOf(ImportacionInvalidaException.class);
        var out = new ByteArrayOutputStream();
        try (var zip = new java.util.zip.ZipOutputStream(out)) {
            zip.putNextEntry(new java.util.zip.ZipEntry("xl/big.xml"));
            var block = new byte[1024*1024]; for (int i=0; i<21; i++) zip.write(block);
            zip.closeEntry();
        }
        assertThatThrownBy(() -> excel.leer(archivo(out.toByteArray())))
                .isInstanceOfSatisfying(ImportacionInvalidaException.class, e -> assertThat(e.getErrores().getFirst().mensaje()).contains("descomprimido"));
    }
}
