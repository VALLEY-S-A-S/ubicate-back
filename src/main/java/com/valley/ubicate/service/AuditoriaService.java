package com.valley.ubicate.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.dto.AuditoriaReservaEventoResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.EventoReserva;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EventoReservaRepository;

@Service
// HU-09: consulta de auditoria/trazabilidad de reservas (solo lectura, admin).
public class AuditoriaService {

    private static final List<String> CABECERAS_EXPORT = List.of(
            "ID Reserva", "Evento", "Responsable", "Código", "Rol", "Fecha del evento",
            "Inicio", "Fin", "Torre", "Piso", "Aula", "Tipo de espacio", "Descripción", "Situación");
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final EventoReservaRepository eventoReservaRepository;

    public AuditoriaService(EventoReservaRepository eventoReservaRepository) {
        this.eventoReservaRepository = eventoReservaRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditoriaReservaEventoResponse> listarReservas(
            LocalDateTime desde, LocalDateTime hasta, Integer bloqueId, Integer pisoId,
            Integer tipoEspacioId, String rol, String tipoEvento, String situacion, String q,
            int pagina, int tamano) {
        LocalDateTime ahora = LocalDateTime.now();

        Page<EventoReserva> page = eventoReservaRepository.buscarAuditoria(
                desde, hasta, bloqueId, pisoId, tipoEspacioId,
                vacioANull(rol), vacioANull(tipoEvento), vacioANull(situacion), vacioANull(q),
                ahora, PageRequest.of(pagina, tamano));

        return PageResponse.of(page.map(ev -> toDto(ev, ahora)));
    }

    @Transactional(readOnly = true)
    public byte[] exportarReservas(
            LocalDateTime desde, LocalDateTime hasta, Integer bloqueId, Integer pisoId,
            Integer tipoEspacioId, String rol, String tipoEvento, String situacion, String q) {
        LocalDateTime ahora = LocalDateTime.now();
        List<AuditoriaReservaEventoResponse> filas = eventoReservaRepository.buscarAuditoriaTodo(
                desde, hasta, bloqueId, pisoId, tipoEspacioId,
                vacioANull(rol), vacioANull(tipoEvento), vacioANull(situacion), vacioANull(q), ahora)
                .stream()
                .map(ev -> toDto(ev, ahora))
                .toList();
        return construirExcel(filas);
    }

    private byte[] construirExcel(List<AuditoriaReservaEventoResponse> filas) {
        try (var libro = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var hoja = libro.createSheet("Auditoría reservas");
            var estiloCabecera = libro.createCellStyle();
            Font fuente = libro.createFont();
            fuente.setBold(true);
            estiloCabecera.setFont(fuente);

            var cabecera = hoja.createRow(0);
            for (int i = 0; i < CABECERAS_EXPORT.size(); i++) {
                var celda = cabecera.createCell(i);
                celda.setCellValue(CABECERAS_EXPORT.get(i));
                celda.setCellStyle(estiloCabecera);
            }

            for (int i = 0; i < filas.size(); i++) {
                var fila = hoja.createRow(i + 1);
                String[] valores = valoresExport(filas.get(i));
                for (int j = 0; j < valores.length; j++) {
                    fila.createCell(j).setCellValue(valores[j]);
                }
            }
            for (int i = 0; i < CABECERAS_EXPORT.size(); i++) {
                hoja.autoSizeColumn(i);
            }
            libro.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el Excel de auditoría", e);
        }
    }

    private String[] valoresExport(AuditoriaReservaEventoResponse dto) {
        return new String[]{
                texto(dto.getReservaId()), etiquetaEvento(dto.getTipoEvento()),
                texto(dto.getResponsableNombre()), texto(dto.getResponsableCodigo()),
                etiquetaRol(dto.getRol()), fecha(dto.getFechaEvento()),
                fecha(dto.getInicio()), fecha(dto.getFin()),
                texto(dto.getTorre()), texto(dto.getPiso()), texto(dto.getAula()),
                texto(dto.getTipoEspacio()), texto(dto.getDescripcion()),
                etiquetaSituacion(dto.getSituacion())
        };
    }

    private static String texto(Object valor) {
        return valor != null ? String.valueOf(valor) : "";
    }

    private static String fecha(LocalDateTime valor) {
        return valor != null ? valor.format(FORMATO_FECHA) : "";
    }

    private static String etiquetaEvento(String valor) {
        if (valor == null) return "";
        return switch (valor) {
            case "CREADA" -> "Creada";
            case "CANCELADA" -> "Cancelada";
            case "LIBERADA" -> "Liberada";
            default -> valor;
        };
    }

    private static String etiquetaRol(String valor) {
        if (valor == null) return "";
        return switch (valor) {
            case "ESTUDIANTE" -> "Estudiante";
            case "DOCENTE" -> "Docente";
            default -> valor;
        };
    }

    private static String etiquetaSituacion(String valor) {
        if (valor == null) return "";
        return switch (valor) {
            case "PROXIMA" -> "Próxima";
            case "EN_PROCESO" -> "En proceso";
            case "FINALIZADA" -> "Finalizada";
            case "CANCELADA" -> "Cancelada";
            case "LIBERADA" -> "Liberada";
            default -> valor;
        };
    }

    private AuditoriaReservaEventoResponse toDto(EventoReserva ev, LocalDateTime ahora) {
        Reserva r = ev.getReserva();
        Usuario u = r.getSolicitante();
        Espacio e = r.getEspacio();
        Piso piso = e != null ? e.getPiso() : null;
        Bloque bloque = piso != null ? piso.getBloque() : null;

        return AuditoriaReservaEventoResponse.builder()
                .eventoId(ev.getId())
                .reservaId(r.getId())
                .tipoEvento(ev.getTipoEvento())
                .fechaEvento(ev.getFechaEvento())
                .responsableNombre(u != null ? u.getNombre() : null)
                .responsableCodigo(u != null ? codigo(u) : null)
                .rol(u != null && u.getRol() != null ? u.getRol().getNombre() : null)
                .inicio(r.getInicio())
                .fin(r.getFin())
                .torre(bloque != null ? bloque.getNombre() : null)
                .piso(piso != null ? piso.getNumero() : null)
                .aula(e != null ? e.getNombre() : null)
                .espacioCodigo(e != null ? e.getCodigo() : null)
                .tipoEspacio(e != null && e.getTipoEspacio() != null ? e.getTipoEspacio().getNombre() : null)
                .descripcion(r.getDescripcionEvento())
                .situacion(situacion(r, ahora))
                .actorNombre(ev.getActor() != null ? ev.getActor().getNombre() : null)
                .build();
    }

    private String codigo(Usuario u) {
        if (u.getCodigoInstitucional() != null && !u.getCodigoInstitucional().isBlank()) {
            return u.getCodigoInstitucional();
        }
        return u.getCedulaOCodigo();
    }

    private String situacion(Reserva r, LocalDateTime ahora) {
        String estado = r.getEstado();
        if ("CANCELADA".equalsIgnoreCase(estado)) {
            return "CANCELADA";
        }
        if ("LIBERADA".equalsIgnoreCase(estado)) {
            return "LIBERADA";
        }
        if (r.getInicio() != null && r.getInicio().isAfter(ahora)) {
            return "PROXIMA";
        }
        if (r.getFin() != null && r.getFin().isBefore(ahora)) {
            return "FINALIZADA";
        }
        return "EN_PROCESO";
    }

    private static String vacioANull(String s) {
        return (s == null || s.isBlank()) ? null : s;
    }
}
