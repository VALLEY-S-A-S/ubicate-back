package com.valley.ubicate.controller;

import java.time.LocalDate;
import java.time.LocalTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.HorarioResponse;
import com.valley.ubicate.service.HorarioService;

//@lady vidal
//endpoint exclusivo del panel web de administracion que entrega el horario
//semanal de asignaciones del campus. Los filtros son opcionales y combinables:
//si no llega ninguno se muestra la sede por defecto con todos sus espacios.
//fecha indica cualquier dia de la semana que se quiere consultar (por defecto
//la semana actual).
@RestController
@RequestMapping("/api/espacios")
public class HorarioController {

    private final HorarioService horarioService;

    public HorarioController(HorarioService horarioService) {
        this.horarioService = horarioService;
    }

    @GetMapping("/horario")
    public ResponseEntity<HorarioResponse> consultar(
            @RequestParam(required = false) Integer sedeId,
            @RequestParam(required = false) Integer tipoEspacioId,
            @RequestParam(required = false) Integer pisoId,
            @RequestParam(required = false) Integer bloqueId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String docente,
            @RequestParam(required = false) String asignatura,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime horaInicio,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime horaFin) {
        return ResponseEntity.ok(horarioService.consultar(
                sedeId, tipoEspacioId, pisoId, bloqueId, q, docente, asignatura,
                fecha, horaInicio, horaFin));
    }
}
