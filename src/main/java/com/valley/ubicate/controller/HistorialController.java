package com.valley.ubicate.controller;

import java.security.Principal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.HistorialDtos.Alcance;
import com.valley.ubicate.dto.HistorialDtos.ReportesResumen;
import com.valley.ubicate.dto.HistorialDtos.ReservasResumen;
import com.valley.ubicate.service.HistorialService;

// Historial de trazabilidad de reservas y reportes (solo administración).
@RestController
@RequestMapping("/api/historial")
public class HistorialController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final HistorialService service;

    public HistorialController(HistorialService service) {
        this.service = service;
    }

    @GetMapping("/reservas")
    public ReservasResumen reservas(Principal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Integer espacioId,
            @RequestParam(required = false) String estado) {
        return service.reservas(principal.getName(), desde, hasta, espacioId, estado);
    }

    @GetMapping("/reportes")
    public ReportesResumen reportes(Principal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Integer espacioId,
            @RequestParam(required = false) String estado) {
        return service.reportes(principal.getName(), desde, hasta, espacioId, estado);
    }

    @GetMapping("/reservas/export")
    public ResponseEntity<byte[]> exportarReservas(Principal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Integer espacioId,
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "TODO") String alcance) {
        return excel("historial-reservas",
                service.exportarReservas(principal.getName(), desde, hasta, espacioId, estado, alcance(alcance)));
    }

    @GetMapping("/reportes/export")
    public ResponseEntity<byte[]> exportarReportes(Principal principal,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) Integer espacioId,
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "TODO") String alcance) {
        return excel("historial-reportes",
                service.exportarReportes(principal.getName(), desde, hasta, espacioId, estado, alcance(alcance)));
    }

    private static Alcance alcance(String valor) {
        try {
            return Alcance.valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Alcance permitido: RESUMEN, DETALLE o TODO.");
        }
    }

    private ResponseEntity<byte[]> excel(String prefijo, byte[] contenido) {
        String nombre = prefijo + "-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx";
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nombre).build().toString())
                .body(contenido);
    }
}
