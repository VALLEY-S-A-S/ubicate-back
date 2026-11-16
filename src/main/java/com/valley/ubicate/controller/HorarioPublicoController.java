package com.valley.ubicate.controller;

import com.valley.ubicate.dto.HorarioPublicoDtos.Respuesta;
import com.valley.ubicate.service.HorarioPublicoService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

//horario general público: se puede consultar sin token y sin importar el rol
//de quien entra. No devuelve datos de la sesión ni de matrículas.
@RestController
@RequestMapping("/api/horarios")
public class HorarioPublicoController {

    private final HorarioPublicoService servicio;

    public HorarioPublicoController(HorarioPublicoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/publicos")
    public ResponseEntity<Respuesta> consultar(
            @RequestParam(required = false) String docente,
            @RequestParam(required = false) String asignatura,
            @RequestParam(required = false) Integer diaSemana,
            @RequestParam(required = false) Boolean hoy,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(servicio.consultar(docente, asignatura, diaSemana, hoy, page, size));
    }
}
