package com.valley.ubicate.controller;

import com.valley.ubicate.dto.CategoriaRequest;
import com.valley.ubicate.dto.CategoriaResponse;
import com.valley.ubicate.dto.ElementoCatalogoResponse;
import com.valley.ubicate.dto.ElementoRequest;
import com.valley.ubicate.dto.EstadoActivoRequest;
import com.valley.ubicate.service.CatalogoService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/catalogo")
public class CatalogoController {

    private final CatalogoService catalogoService;

    public CatalogoController(CatalogoService catalogoService) {
        this.catalogoService = catalogoService;
    }

    @GetMapping("/elementos")
    public ResponseEntity<List<ElementoCatalogoResponse>> buscarElementos(
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean incluirInactivos) {
        return ResponseEntity.ok(catalogoService.buscarElementos(q, incluirInactivos));
    }

    @PostMapping("/elementos")
    public ResponseEntity<ElementoCatalogoResponse> crearElemento(
            @Valid @RequestBody ElementoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogoService.crearElemento(request));
    }

    @PutMapping("/elementos/{id}")
    public ResponseEntity<ElementoCatalogoResponse> actualizarElemento(@PathVariable Integer id,
            @Valid @RequestBody ElementoRequest request) {
        return ResponseEntity.ok(catalogoService.actualizarElemento(id, request));
    }

    @PatchMapping("/elementos/{id}/estado")
    public ResponseEntity<ElementoCatalogoResponse> estadoElemento(@PathVariable Integer id,
            @Valid @RequestBody EstadoActivoRequest request) {
        return ResponseEntity.ok(catalogoService.cambiarEstadoElemento(id, request.getActivo()));
    }

    @GetMapping("/categorias")
    public ResponseEntity<List<CategoriaResponse>> listarCategorias(
            @RequestParam(required = false, defaultValue = "false") boolean incluirInactivas) {
        return ResponseEntity.ok(catalogoService.listarCategorias(incluirInactivas));
    }

    @PostMapping("/categorias")
    public ResponseEntity<CategoriaResponse> crearCategoria(
            @Valid @RequestBody CategoriaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalogoService.crearCategoria(request));
    }

    @PutMapping("/categorias/{id}")
    public ResponseEntity<CategoriaResponse> actualizarCategoria(@PathVariable Integer id,
            @Valid @RequestBody CategoriaRequest request) {
        return ResponseEntity.ok(catalogoService.actualizarCategoria(id, request));
    }

    @PatchMapping("/categorias/{id}/estado")
    public ResponseEntity<CategoriaResponse> estadoCategoria(@PathVariable Integer id,
            @Valid @RequestBody EstadoActivoRequest request) {
        return ResponseEntity.ok(catalogoService.cambiarEstadoCategoria(id, request.getActivo()));
    }
}
