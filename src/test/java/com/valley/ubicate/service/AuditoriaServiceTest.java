package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.EventoReserva;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EventoReservaRepository;

@ExtendWith(MockitoExtension.class)
class AuditoriaServiceTest {

    @Mock
    private EventoReservaRepository eventos;

    @Test
    void exportaReservasConEtiquetasFechasYFiltrosNormalizados() throws Exception {
        LocalDateTime fecha = LocalDateTime.of(2026, 11, 26, 10, 15);
        LocalDateTime inicio = LocalDateTime.now().plusHours(2).withNano(0);
        LocalDateTime fin = inicio.plusHours(2);

        Piso piso = Piso.builder().numero(2)
                .bloque(Bloque.builder().nombre("BLOQUE A").build()).build();
        Espacio espacio = Espacio.builder().nombre("101").codigo("A-101").piso(piso)
                .tipoEspacio(TipoEspacio.builder().nombre("Aula").build()).build();
        Usuario docente = Usuario.builder().nombre("Ana").cedulaOCodigo("CC1")
                .rol(Rol.builder().nombre("DOCENTE").build()).build();
        Reserva reserva = Reserva.builder().id(42).solicitante(docente).espacio(espacio)
                .inicio(inicio).fin(fin).estado("CONFIRMADA").descripcionEvento("Clase").build();
        EventoReserva creada = EventoReserva.builder().id(1).reserva(reserva)
                .tipoEvento("CREADA").fechaEvento(fecha).build();

        Usuario estudiante = Usuario.builder().nombre("Luis")
                .codigoInstitucional("COD9").cedulaOCodigo("CC2")
                .rol(Rol.builder().nombre("ESTUDIANTE").build()).build();
        Reserva cancelada = Reserva.builder().id(43).solicitante(estudiante).espacio(espacio)
                .inicio(inicio).fin(fin).estado("CANCELADA").descripcionEvento("Cancelada").build();
        EventoReserva eventoCancelada = EventoReserva.builder().id(2).reserva(cancelada)
                .tipoEvento("CANCELADA").fechaEvento(fecha.plusHours(1)).build();

        when(eventos.buscarAuditoriaTodo(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(List.of(creada, eventoCancelada));

        byte[] bytes = new AuditoriaService(eventos).exportarReservas(
                null, null, null, null, null, " ", "", "", "  ");

        verify(eventos).buscarAuditoriaTodo(
                isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), any());

        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            var hoja = libro.getSheet("Auditoría reservas");
            assertThat(hoja).isNotNull();
            var cabecera = hoja.getRow(0);
            assertThat(cabecera.getLastCellNum()).isEqualTo((short) 14);
            assertThat(libro.getFontAt(cabecera.getCell(0).getCellStyle().getFontIndex()).getBold()).isTrue();
            assertThat(celda(hoja, 1, 0)).isEqualTo("42");
            assertThat(celda(hoja, 1, 1)).isEqualTo("Creada");
            assertThat(celda(hoja, 1, 3)).isEqualTo("CC1");
            assertThat(celda(hoja, 1, 4)).isEqualTo("Docente");
            assertThat(celda(hoja, 1, 5)).isEqualTo("26/11/2026 10:15");
            assertThat(celda(hoja, 1, 6))
                    .isEqualTo(inicio.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
            assertThat(celda(hoja, 1, 8)).isEqualTo("BLOQUE A");
            assertThat(celda(hoja, 1, 9)).isEqualTo("2");
            assertThat(celda(hoja, 1, 11)).isEqualTo("Aula");
            assertThat(celda(hoja, 1, 12)).isEqualTo("Clase");
            assertThat(celda(hoja, 1, 13)).isEqualTo("Próxima");
            assertThat(celda(hoja, 2, 1)).isEqualTo("Cancelada");
            assertThat(celda(hoja, 2, 3)).isEqualTo("COD9");
            assertThat(celda(hoja, 2, 4)).isEqualTo("Estudiante");
            assertThat(celda(hoja, 2, 13)).isEqualTo("Cancelada");
        }
    }

    private static String celda(Sheet hoja, int fila, int columna) {
        return hoja.getRow(fila).getCell(columna).getStringCellValue();
    }
}
