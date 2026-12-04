package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.valley.ubicate.dto.UnidadImportacionDtos.ErrorFila;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class UnidadesExcelTest {

    final UnidadesExcel excel = new UnidadesExcel();

    interface Edicion {
        void aplicar(XSSFWorkbook libro);
    }

    byte[] libro(Edicion edicion) throws Exception {
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(excel.plantilla()));
                var out = new ByteArrayOutputStream()) {
            edicion.aplicar(libro);
            libro.write(out);
            return out.toByteArray();
        }
    }

    static void fila(XSSFWorkbook libro, int numero, String codigo, String categoria,
            String elemento, String espacio) {
        var row = libro.getSheetAt(0).createRow(numero);
        if (codigo.isBlank() && categoria.isBlank() && elemento.isBlank() && espacio.isBlank()) return;
        row.createCell(0).setCellValue(codigo);
        row.createCell(1).setCellValue(categoria);
        row.createCell(2).setCellValue(elemento);
        row.createCell(3).setCellValue(espacio);
    }

    MockMultipartFile archivo(byte[] bytes) {
        return new MockMultipartFile("archivo", "unidades.xlsx", "application/octet-stream", bytes);
    }

    @Test
    void plantillaTieneLasCabecerasEnOrden() throws Exception {
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(excel.plantilla()))) {
            var cabecera = libro.getSheetAt(0).getRow(0);
            assertThat((int) cabecera.getLastCellNum()).isEqualTo(6);
            assertThat(cabecera.getCell(0).getStringCellValue()).isEqualTo("CODIGO");
            assertThat(cabecera.getCell(1).getStringCellValue()).isEqualTo("CATEGORIA");
            assertThat(cabecera.getCell(2).getStringCellValue()).isEqualTo("ELEMENTO");
            assertThat(cabecera.getCell(3).getStringCellValue()).isEqualTo("ESPACIO");
            assertThat(cabecera.getCell(4).getStringCellValue()).isEqualTo("ESTADO");
            assertThat(cabecera.getCell(5).getStringCellValue()).isEqualTo("NOTAS");
        }
    }

    @Test
    void leeFilasValidasYOmitiendoFilasVacias() throws Exception {
        var lectura = excel.leer(archivo(libro(l -> {
            fila(l, 1, "AULA-102-PC-01", "Equipos", "Computador", "AULA-102");
            fila(l, 2, "", "", "", "");
            fila(l, 4, "AULA-102-PC-02", "Equipos", "Computador", "AULA-102");
        })));
        assertThat(lectura.errores()).isEmpty();
        assertThat(lectura.filas()).hasSize(2);
        assertThat(lectura.filas().get(0).fila()).isEqualTo(2);
        assertThat(lectura.filas().get(1).fila()).isEqualTo(5);
    }

    @Test
    void acumulaErroresDeCodigoRepetidoYCampoObligatorio() throws Exception {
        var lectura = excel.leer(archivo(libro(l -> {
            fila(l, 1, "AULA-102-PC-01", "Equipos", "Computador", "AULA-102");
            fila(l, 2, "AULA-102-PC-01", "Equipos", "Computador", "AULA-102");
            fila(l, 3, "", "Equipos", "Computador", "AULA-102");
        })));
        assertThat(lectura.filas()).hasSize(1);
        assertThat(lectura.errores()).extracting(ErrorFila::fila).contains(3, 4);
        assertThat(lectura.errores()).extracting(ErrorFila::motivo)
                .anyMatch(motivo -> motivo.contains("repetido"))
                .anyMatch(motivo -> motivo.contains("obligatorio"));
    }

    @Test
    void rechazaColumnasAdicionalesComoErrorDeFila() throws Exception {
        var lectura = excel.leer(archivo(libro(l -> {
            fila(l, 1, "AULA-102-PC-01", "Equipos", "Computador", "AULA-102");
            l.getSheetAt(0).getRow(1).createCell(6).setCellValue("extra");
        })));
        assertThat(lectura.filas()).isEmpty();
        assertThat(lectura.errores()).extracting(ErrorFila::motivo)
                .anyMatch(motivo -> motivo.contains("columnas adicionales"));
    }

    @Test
    void rechazaCabeceraIncorrecta() throws Exception {
        var bytes = libro(l -> l.getSheetAt(0).getRow(0).getCell(0).setCellValue("CODIGO2"));
        assertThatThrownBy(() -> excel.leer(archivo(bytes)))
                .isInstanceOfSatisfying(ImportacionInvalidaException.class,
                        e -> assertThat(e.getErrores().getFirst().mensaje()).contains("nueva plantilla"));
    }

    @Test
    void rechazaCeldasNumericasYArchivosCorruptos() throws Exception {
        var numerica = libro(l -> {
            fila(l, 1, "AULA-102-PC-01", "Equipos", "Computador", "AULA-102");
            l.getSheetAt(0).getRow(1).getCell(3).setCellValue(102d);
        });
        var lectura = excel.leer(archivo(numerica));
        assertThat(lectura.filas()).isEmpty();
        assertThat(lectura.errores()).extracting(ErrorFila::motivo)
                .anyMatch(motivo -> motivo.contains("texto"));
        assertThatThrownBy(() -> excel.leer(archivo(new byte[] {1, 2, 3})))
                .isInstanceOf(ImportacionInvalidaException.class);
    }
}
