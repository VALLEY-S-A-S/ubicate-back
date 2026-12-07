package com.valley.ubicate.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.PeriodoAcademicoRequest;
import com.valley.ubicate.dto.PeriodoAcademicoResponse;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.service.PeriodoAcademicoService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/periodos-academicos")
public class PeriodoAcademicoController {

    private final PeriodoAcademicoService periodoAcademicoService;

    public PeriodoAcademicoController(PeriodoAcademicoService periodoAcademicoService) {
        this.periodoAcademicoService = periodoAcademicoService;
    }

    // @juan david - expone el periodo academico activo para el cliente movil.
    @GetMapping("/actual")
    public ResponseEntity<PeriodoAcademicoResponse> actual() {
        return ResponseEntity.ok(toResponse(periodoAcademicoService.obtenerActual()));
    }

    @GetMapping
    public ResponseEntity<List<PeriodoAcademicoResponse>> listar() {
        return ResponseEntity.ok(periodoAcademicoService.listar().stream()
                .map(this::toResponse)
                .toList());
    }

    @PostMapping
    public ResponseEntity<PeriodoAcademicoResponse> crear(
            @Valid @RequestBody PeriodoAcademicoRequest request) {
        return ResponseEntity.ok(toResponse(periodoAcademicoService.crear(request)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PeriodoAcademicoResponse> editar(
            @PathVariable Integer id,
            @Valid @RequestBody PeriodoAcademicoRequest request) {
        return ResponseEntity.ok(toResponse(periodoAcademicoService.editar(id, request)));
    }

    @PatchMapping("/{id}/activar")
    public ResponseEntity<PeriodoAcademicoResponse> activar(@PathVariable Integer id) {
        return ResponseEntity.ok(toResponse(periodoAcademicoService.activar(id)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        periodoAcademicoService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    private PeriodoAcademicoResponse toResponse(PeriodoAcademico periodo) {
        return PeriodoAcademicoResponse.builder()
                .id(periodo.getId())
                .nombre(periodo.getNombre())
                .fechaInicio(periodo.getFechaInicio())
                .fechaFin(periodo.getFechaFin())
                .activo(periodo.isActivo())
                .build();
    }
}
