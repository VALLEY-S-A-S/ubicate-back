package com.valley.ubicate.controller;

import com.valley.ubicate.dto.UnidadElementoActualizarRequest;
import com.valley.ubicate.dto.UnidadElementoCrearRequest;
import com.valley.ubicate.dto.UnidadElementoResponse;
import com.valley.ubicate.dto.UnidadEstadoRequest;
import com.valley.ubicate.service.UnidadElementoService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UnidadElementoController {

    private final UnidadElementoService unidadService;

    public UnidadElementoController(UnidadElementoService unidadService) {
        this.unidadService = unidadService;
    }

    @GetMapping("/api/espacios/{espacioId}/unidades")
    public ResponseEntity<List<UnidadElementoResponse>> listar(@PathVariable Integer espacioId) {
        return ResponseEntity.ok(unidadService.listar(espacioId));
    }

    @PostMapping("/api/espacios/{espacioId}/unidades")
    public ResponseEntity<UnidadElementoResponse> crear(@PathVariable Integer espacioId,
            @Valid @RequestBody UnidadElementoCrearRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(unidadService.crear(espacioId, request));
    }

    @PutMapping("/api/unidades/{id}")
    public ResponseEntity<UnidadElementoResponse> actualizar(@PathVariable Integer id,
            @Valid @RequestBody UnidadElementoActualizarRequest request) {
        return ResponseEntity.ok(unidadService.actualizar(id, request));
    }

    @DeleteMapping("/api/unidades/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        unidadService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/unidades")
    public ResponseEntity<List<UnidadElementoResponse>> listarTodas() {
        return ResponseEntity.ok(unidadService.listarTodas());
    }

    @PatchMapping("/api/unidades/{id}/estado")
    public ResponseEntity<UnidadElementoResponse> cambiarEstado(@PathVariable Integer id,
            @Valid @RequestBody UnidadEstadoRequest request) {
        return ResponseEntity.ok(unidadService.cambiarEstado(id, request.getActivo(), request.getNota()));
    }
}
