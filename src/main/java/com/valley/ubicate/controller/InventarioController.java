package com.valley.ubicate.controller;

import com.valley.ubicate.dto.InventarioAgregarRequest;
import com.valley.ubicate.dto.InventarioCantidadRequest;
import com.valley.ubicate.dto.InventarioItemResponse;
import com.valley.ubicate.service.InventarioService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InventarioController {

    private final InventarioService inventarioService;

    public InventarioController(InventarioService inventarioService) {
        this.inventarioService = inventarioService;
    }

    @GetMapping("/api/espacios/{espacioId}/inventario")
    public ResponseEntity<List<InventarioItemResponse>> listar(@PathVariable Integer espacioId) {
        return ResponseEntity.ok(inventarioService.listar(espacioId));
    }

    @PostMapping("/api/espacios/{espacioId}/inventario")
    public ResponseEntity<InventarioItemResponse> agregar(@PathVariable Integer espacioId,
            @Valid @RequestBody InventarioAgregarRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(inventarioService.agregar(espacioId, request.getElementoId(), request.getCantidad()));
    }

    @PutMapping("/api/espacios/{espacioId}/inventario/{elementoId}")
    public ResponseEntity<InventarioItemResponse> actualizar(@PathVariable Integer espacioId,
            @PathVariable Integer elementoId, @Valid @RequestBody InventarioCantidadRequest request) {
        InventarioItemResponse actualizado =
                inventarioService.actualizarCantidad(espacioId, elementoId, request.getCantidad());
        return actualizado == null
                ? ResponseEntity.noContent().build()
                : ResponseEntity.ok(actualizado);
    }

    @DeleteMapping("/api/espacios/{espacioId}/inventario/{elementoId}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer espacioId,
            @PathVariable Integer elementoId) {
        inventarioService.eliminar(espacioId, elementoId);
        return ResponseEntity.noContent().build();
    }
}
