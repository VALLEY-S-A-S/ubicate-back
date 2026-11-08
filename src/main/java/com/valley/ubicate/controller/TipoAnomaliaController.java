package com.valley.ubicate.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.TipoAnomaliaResponse;
import com.valley.ubicate.service.ReporteService;

@RestController
@RequestMapping("/api/tipos-anomalia")
// HU-33: catalogo de anomalias para el formulario de reportes.
public class TipoAnomaliaController {

    private final ReporteService reporteService;

    public TipoAnomaliaController(ReporteService reporteService) {
        this.reporteService = reporteService;
    }

    @GetMapping
    public ResponseEntity<List<TipoAnomaliaResponse>> listar() {
        return ResponseEntity.ok(reporteService.listarTiposAnomalia());
    }
}
