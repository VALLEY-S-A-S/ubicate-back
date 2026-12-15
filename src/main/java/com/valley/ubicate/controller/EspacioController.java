package com.valley.ubicate.controller;

import java.time.LocalDateTime;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.EspacioEstadoRequest;
import com.valley.ubicate.dto.EspacioRequest;
import com.valley.ubicate.dto.EspacioResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.service.EspacioService;

import jakarta.validation.Valid;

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
            @RequestParam(defaultValue = "false") boolean soloDisponibles,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        if (inicio != null && fin != null && !inicio.isBefore(fin)) {
            throw new IllegalArgumentException("inicio debe ser anterior a fin");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by("nombre"));
        return ResponseEntity.ok(espacioService.listar(
                sedeId, tipoEspacioId, pisoId, bloqueId, q, inicio, fin, pageable, soloDisponibles));
    }

    @PostMapping
    public ResponseEntity<EspacioResponse> crear(@Valid @RequestBody EspacioRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(espacioService.crear(request, authentication.getName()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<EspacioResponse> editar(@PathVariable Integer id,
            @Valid @RequestBody EspacioRequest request, Authentication authentication) {
        return ResponseEntity.ok(espacioService.editar(id, request, authentication.getName()));
    }

    @PatchMapping("/{id}/estado")
    public ResponseEntity<EspacioResponse> cambiarEstado(@PathVariable Integer id,
            @Valid @RequestBody EspacioEstadoRequest request, Authentication authentication) {
        return ResponseEntity.ok(espacioService.cambiarEstado(id, request.getEstado(), authentication.getName()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id, Authentication authentication) {
        espacioService.eliminar(id, authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
