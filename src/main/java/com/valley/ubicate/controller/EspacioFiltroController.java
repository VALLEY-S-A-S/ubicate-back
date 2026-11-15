package com.valley.ubicate.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.BloqueResponse;
import com.valley.ubicate.dto.PisoResponse;
import com.valley.ubicate.dto.TipoEspacioResponse;
import com.valley.ubicate.service.EspacioFiltroService;

@RestController
public class EspacioFiltroController {

    private final EspacioFiltroService espacioFiltroService;

    public EspacioFiltroController(EspacioFiltroService espacioFiltroService) {
        this.espacioFiltroService = espacioFiltroService;
    }

    @GetMapping("/api/tipos-espacio")
    public ResponseEntity<List<TipoEspacioResponse>> listarTipos() {
        return ResponseEntity.ok(espacioFiltroService.listarTiposEspacio());
    }

    @GetMapping("/api/espacios/bloques")
    public ResponseEntity<List<BloqueResponse>> listarBloques(
            @RequestParam(required = false) Integer sedeId) {
        return ResponseEntity.ok(espacioFiltroService.listarBloques(sedeId));
    }

    @GetMapping("/api/pisos")
    public ResponseEntity<List<PisoResponse>> listarPisos(
            @RequestParam(required = false) Integer bloqueId,
            @RequestParam(required = false) Integer sedeId) {
        return ResponseEntity.ok(espacioFiltroService.listarPisos(bloqueId, sedeId));
    }
}
