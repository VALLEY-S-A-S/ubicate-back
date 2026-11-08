package com.valley.ubicate.controller;

import java.time.LocalTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.FranjasPendientesResponse;
import com.valley.ubicate.service.FranjaPendienteService;

//endpoint exclusivo del panel web de administracion para consultar las
//franjas academicas del periodo actual que aun no tienen un espacio asignado.
//Todos los filtros son opcionales y combinables.
@RestController
@RequestMapping("/api/franjas")
public class FranjaPendienteController {

    private final FranjaPendienteService franjaPendienteService;

    public FranjaPendienteController(FranjaPendienteService franjaPendienteService) {
        this.franjaPendienteService = franjaPendienteService;
    }

    @GetMapping("/pendientes")
    public ResponseEntity<FranjasPendientesResponse> pendientes(
            @RequestParam(required = false) String docente,
            @RequestParam(required = false) String asignatura,
            @RequestParam(required = false) String grupo,
            @RequestParam(required = false) String programa,
            @RequestParam(required = false) Integer diaSemana,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime horaInicio,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime horaFin) {
        return ResponseEntity.ok(franjaPendienteService.consultar(
                docente, asignatura, grupo, programa, diaSemana,
                horaInicio, horaFin));
    }
}
