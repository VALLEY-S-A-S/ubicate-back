package com.valley.ubicate.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.HorarioSeguimientoDtos.HorarioMiosResponse;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SeguimientoRequest;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SeguimientoResponse;
import com.valley.ubicate.service.HorarioSeguimientoService;

//@esteban moreno
//horario personal: el usuario autenticado siempre consulta lo suyo y nunca
//recibe el id de otro; el PUT de seguimiento es exclusivo de estudiantes
@RestController
@RequestMapping("/api/horarios")
public class HorarioSeguimientoController {

    private final HorarioSeguimientoService servicio;

    public HorarioSeguimientoController(HorarioSeguimientoService servicio) {
        this.servicio = servicio;
    }

    //@esteban moreno
    //devuelve las sesiones del dia (por defecto hoy en Bogota) del usuario
    //autenticado con su estado temporal y la lista de grupos que sigue;
    //el identificador sale del token, no del query
    //@HU-25 - fecha permite consultar la ocurrencia concreta y ver el salón
    //efectivo de un cambio puntual; diaSeamana sigue funcionando igual.
    @GetMapping("/mios")
    public ResponseEntity<HorarioMiosResponse> consultarMios(
            @RequestParam(required = false) Integer diaSemana,
            @RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
            java.time.LocalDate fecha,
            Authentication authentication) {
        return ResponseEntity.ok(servicio.consultarMios(authentication.getName(), diaSemana, fecha));
    }

    //@esteban moreno
    //guarda la lista completa de grupos que sigue el estudiante autenticado
    //en el periodo vigente; el cuerpo solo trae grupoIds, el usuario se toma
    //del token para que nadie pueda editar la seleccion de otro
    @PutMapping("/seguimiento")
    public ResponseEntity<SeguimientoResponse> actualizarSeguimiento(
            @RequestBody SeguimientoRequest request, Authentication authentication) {
        return ResponseEntity.ok(servicio.actualizarSeguimiento(authentication.getName(), request));
    }
}
