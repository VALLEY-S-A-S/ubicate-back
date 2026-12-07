package com.valley.ubicate.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.dto.ReporteAsignarUnidadRequest;
import com.valley.ubicate.dto.ReporteRequest;
import com.valley.ubicate.dto.ReporteResponse;
import com.valley.ubicate.service.EvidenciaDescargable;
import com.valley.ubicate.service.ReporteService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/reportes")
// HU-33: crea reportes, consulta historiales, atiende pendientes y entrega evidencias.
public class ReporteController {

    private final ReporteService reporteService;

    public ReporteController(ReporteService reporteService) {
        this.reporteService = reporteService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    // Crea un reporte con datos JSON y hasta tres imágenes opcionales.
    public ResponseEntity<ReporteResponse> crear(@Valid @RequestPart("datos") ReporteRequest datos,
            @RequestPart(value = "evidencias", required = false) List<MultipartFile> evidencias,
            @RequestPart(value = "evidencia", required = false) MultipartFile evidencia,
            Authentication authentication) {
        List<MultipartFile> archivos = new ArrayList<>();
        if (evidencias != null) {
            archivos.addAll(evidencias);
        }
        if (evidencia != null && !evidencia.isEmpty()) {
            archivos.add(evidencia);
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reporteService.crear(datos, archivos, authentication.getName()));
    }

    @GetMapping("/mis-reportes")
    // Lista el historial propio del usuario autenticado.
    public ResponseEntity<List<ReporteResponse>> listarMisReportes(Authentication authentication) {
        return ResponseEntity.ok(reporteService.listarMisReportes(authentication.getName()));
    }

    @GetMapping("/pendientes")
    // Lista la cola pendiente de la sede para administracion y Logistica.
    public ResponseEntity<List<ReporteResponse>> listarPendientes(Authentication authentication) {
        return ResponseEntity.ok(reporteService.listarPendientes(authentication.getName()));
    }

    @GetMapping
    // Lista el historial global de la sede para administracion y atencion.
    public ResponseEntity<PageResponse<ReporteResponse>> listarAdministracion(
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime hasta,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Integer tipoAnomaliaId,
            @RequestParam(required = false) String rolReportante,
            @RequestParam(required = false) String responsable,
            @RequestParam(required = false) Integer espacioId,
            @RequestParam(required = false) Integer bloqueId,
            @RequestParam(required = false) Integer pisoId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        int pagina = Math.max(0, page);
        int tamano = Math.max(1, Math.min(size, 100));
        return ResponseEntity.ok(reporteService.listarAdministracion(
                authentication.getName(), estado, desde, hasta, q, tipoAnomaliaId,
                rolReportante, responsable, espacioId, bloqueId, pisoId, pagina, tamano));
    }

    @GetMapping("/{id}")
    // Devuelve el detalle de un reporte permitido.
    public ResponseEntity<ReporteResponse> obtener(@PathVariable Integer id, Authentication authentication) {
        return ResponseEntity.ok(reporteService.obtener(id, authentication.getName()));
    }

    @PatchMapping("/{id}/completar")
    // Marca como completado un reporte pendiente de la misma sede.
    public ResponseEntity<ReporteResponse> completar(@PathVariable Integer id, Authentication authentication) {
        return ResponseEntity.ok(reporteService.completar(id, authentication.getName()));
    }

    @PatchMapping("/{id}/unidad")
    // Asigna o quita la unidad fisica que atiende el reporte.
    public ResponseEntity<ReporteResponse> asignarUnidad(@PathVariable Integer id,
            @RequestBody ReporteAsignarUnidadRequest request, Authentication authentication) {
        return ResponseEntity.ok(reporteService.asignarUnidad(id, request.getUnidadId(), authentication.getName()));
    }

    @GetMapping("/{id}/evidencia")
    // Entrega la primera evidencia en linea; se conserva por compatibilidad.
    public ResponseEntity<org.springframework.core.io.Resource> obtenerEvidencia(@PathVariable Integer id,
            Authentication authentication) {
        return respuestaEvidencia(reporteService.obtenerEvidencia(id, authentication.getName()));
    }

    @GetMapping("/{id}/evidencias/{evidenciaId}")
    // Entrega una evidencia concreta del reporte.
    public ResponseEntity<org.springframework.core.io.Resource> obtenerEvidencia(
            @PathVariable Integer id,
            @PathVariable Integer evidenciaId,
            Authentication authentication) {
        return respuestaEvidencia(reporteService.obtenerEvidencia(id, evidenciaId, authentication.getName()));
    }

    private ResponseEntity<org.springframework.core.io.Resource> respuestaEvidencia(EvidenciaDescargable evidencia) {
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(evidencia.nombreArchivo(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(evidencia.tipoArchivo()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(evidencia.recurso());
    }
}
