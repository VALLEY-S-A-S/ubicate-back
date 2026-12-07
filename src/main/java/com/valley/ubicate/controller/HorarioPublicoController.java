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

    //@HU-25 - fecha permite consultar la semana que la contiene y ver el
    //salón efectivo de los cambios puntuales; sin fecha se comporta igual
    //que antes.
    @GetMapping("/publicos")
    public ResponseEntity<Respuesta> consultar(
            @RequestParam(required = false) String docente,
            @RequestParam(required = false) String asignatura,
            @RequestParam(required = false) Integer diaSemana,
            @RequestParam(required = false) Boolean hoy,
            @RequestParam(required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
            java.time.LocalDate fecha,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(servicio.consultar(
                docente, asignatura, diaSemana, hoy, fecha, page, size));
    }
}
