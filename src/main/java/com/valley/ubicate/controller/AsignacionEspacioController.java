package com.valley.ubicate.controller;

import java.security.Principal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.AsignacionCandidatoDtos;
import com.valley.ubicate.dto.GuardarAsignacionesRequest;
import com.valley.ubicate.dto.GuardarAsignacionesResponse;
import com.valley.ubicate.service.AsignacionEspacioService;

import jakarta.validation.Valid;

//endpoint del boton Guardar del modulo de asignaciones. Recibe en una sola
//solicitud las franjas nuevas y las asignaciones que se devolvieron al panel
//izquierdo.
@RestController
@RequestMapping("/api/asignaciones")
public class AsignacionEspacioController {

    private final AsignacionEspacioService asignacionEspacioService;

    public AsignacionEspacioController(AsignacionEspacioService asignacionEspacioService) {
        this.asignacionEspacioService = asignacionEspacioService;
    }

    @PutMapping
    public ResponseEntity<GuardarAsignacionesResponse> guardar(
            @Valid @RequestBody GuardarAsignacionesRequest request,
            Principal principal) {
        return ResponseEntity.ok(asignacionEspacioService.guardar(
                request, principal.getName()));
    }

    //@HU-25 - salones candidatos para reubicar una franja, separando los
    //libres de los que ya tienen otra clase del horario oficial.
    @GetMapping("/candidatos")
    public ResponseEntity<AsignacionCandidatoDtos.Candidatos> candidatos(
            @RequestParam Integer franjaId,
            @RequestParam Integer sedeId,
            Principal principal) {
        return ResponseEntity.ok(asignacionEspacioService.candidatos(
                franjaId, sedeId, principal.getName()));
    }
}
