package com.valley.ubicate.controller;

import java.time.LocalDateTime;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.EspacioResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.service.EspacioService;

@RestController
@RequestMapping("/api/espacios")
public class EspacioController {

    private final EspacioService espacioService;

    public EspacioController(EspacioService espacioService) {
        this.espacioService = espacioService;
    }

    //@esteban moreno
    //endpoint publico para listar espacios con filtros opcionales, busqueda
    //por texto (q) y paginacion; si llegan inicio/fin se calcula disponibilidad
    @GetMapping
    public ResponseEntity<PageResponse<EspacioResponse>> listar(
            @RequestParam(required = false) Integer sedeId,
            @RequestParam(required = false) Integer tipoEspacioId,
            @RequestParam(required = false) Integer pisoId,
            @RequestParam(required = false) Integer bloqueId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime inicio,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fin,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (inicio != null && fin != null && !inicio.isBefore(fin)) {
            throw new IllegalArgumentException("inicio debe ser anterior a fin");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by("nombre"));
        return ResponseEntity.ok(espacioService.listar(
                sedeId, tipoEspacioId, pisoId, bloqueId, q, inicio, fin, pageable));
    }
}
