package com.valley.ubicate.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.PeriodoAcademicoResponse;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.service.PeriodoAcademicoService;

@RestController
@RequestMapping("/api/periodos-academicos")
public class PeriodoAcademicoController {

    private final PeriodoAcademicoService periodoAcademicoService;

    public PeriodoAcademicoController(PeriodoAcademicoService periodoAcademicoService) {
        this.periodoAcademicoService = periodoAcademicoService;
    }

    // @juan david - expone el periodo academico vigente para el cliente movil.
    @GetMapping("/actual")
    public ResponseEntity<PeriodoAcademicoResponse> actual() {
        PeriodoAcademico periodo = periodoAcademicoService.obtenerActual();

        return ResponseEntity.ok(PeriodoAcademicoResponse.builder()
                .id(periodo.getId())
                .nombre(periodo.getNombre())
                .fechaInicio(periodo.getFechaInicio())
                .fechaFin(periodo.getFechaFin())
                .build());
    }
}
