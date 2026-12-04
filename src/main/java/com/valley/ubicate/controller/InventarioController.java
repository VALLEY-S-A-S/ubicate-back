package com.valley.ubicate.controller;

import com.valley.ubicate.dto.InventarioItemResponse;
import com.valley.ubicate.service.InventarioService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
}
