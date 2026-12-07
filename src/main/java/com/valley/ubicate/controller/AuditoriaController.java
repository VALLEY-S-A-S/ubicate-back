package com.valley.ubicate.controller;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.AuditoriaReservaEventoResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.service.AuditoriaService;

@RestController
@RequestMapping("/api/auditoria")
// HU-09: auditoria y trazabilidad de reservas (solo lectura, admin).
public class AuditoriaController {

    private final AuditoriaService auditoriaService;

    public AuditoriaController(AuditoriaService auditoriaService) {
        this.auditoriaService = auditoriaService;
    }

    @GetMapping("/reservas")
    public ResponseEntity<PageResponse<AuditoriaReservaEventoResponse>> listarReservas(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime hasta,
            @RequestParam(required = false) Integer bloqueId,
            @RequestParam(required = false) Integer pisoId,
            @RequestParam(required = false) Integer tipoEspacioId,
            @RequestParam(required = false) String rol,
            @RequestParam(required = false) String tipoEvento,
            @RequestParam(required = false) String situacion,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        int pagina = Math.max(0, page);
        int tamano = Math.max(1, Math.min(size, 100));
        return ResponseEntity.ok(auditoriaService.listarReservas(
                desde, hasta, bloqueId, pisoId, tipoEspacioId, rol, tipoEvento, situacion, q, pagina, tamano));
    }

    @GetMapping("/reservas/export")
    public ResponseEntity<byte[]> exportarReservas(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime hasta,
            @RequestParam(required = false) Integer bloqueId,
            @RequestParam(required = false) Integer pisoId,
            @RequestParam(required = false) Integer tipoEspacioId,
            @RequestParam(required = false) String rol,
            @RequestParam(required = false) String tipoEvento,
            @RequestParam(required = false) String situacion,
            @RequestParam(required = false) String q) {
        String nombre = "auditoria-reservas-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".xlsx";
        ContentDisposition disposition = ContentDisposition.attachment().filename(nombre).build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(auditoriaService.exportarReservas(
                        desde, hasta, bloqueId, pisoId, tipoEspacioId, rol, tipoEvento, situacion, q));
    }
}
