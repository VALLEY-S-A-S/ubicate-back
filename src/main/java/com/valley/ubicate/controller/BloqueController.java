package com.valley.ubicate.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.BloqueAdminResponse;
import com.valley.ubicate.dto.BloqueRequest;
import com.valley.ubicate.service.BloqueService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/bloques")
public class BloqueController {

    private final BloqueService bloqueService;

    public BloqueController(BloqueService bloqueService) {
        this.bloqueService = bloqueService;
    }

    @GetMapping
    public ResponseEntity<List<BloqueAdminResponse>> listar(Authentication authentication) {
        return ResponseEntity.ok(bloqueService.listar(authentication.getName()));
    }

    @PostMapping
    public ResponseEntity<BloqueAdminResponse> crear(@Valid @RequestBody BloqueRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bloqueService.crear(request, authentication.getName()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BloqueAdminResponse> editar(@PathVariable Integer id,
            @Valid @RequestBody BloqueRequest request, Authentication authentication) {
        return ResponseEntity.ok(bloqueService.editar(id, request, authentication.getName()));
    }
}
