package com.valley.ubicate.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.ReservaRequest;
import com.valley.ubicate.dto.ReservaResponse;
import com.valley.ubicate.service.ReservaService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/reservas")
// @juan david - expone la creacion, consulta, cancelacion y liberacion de reservas.
public class ReservaController {

    private final ReservaService reservaService;

    public ReservaController(ReservaService reservaService) {
        this.reservaService = reservaService;
    }

    // @juan david - crea una reserva para el usuario autenticado.
    @PostMapping
    public ResponseEntity<ReservaResponse> crear(@Valid @RequestBody ReservaRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reservaService.crear(request, authentication.getName()));
    }

    // @juan david - lista las reservas del usuario autenticado.
    @GetMapping("/mis-reservas")
    public ResponseEntity<List<ReservaResponse>> listarMisReservas(Authentication authentication) {
        return ResponseEntity.ok(reservaService.listarMisReservas(authentication.getName()));
    }

    // @juan david - cancela una reserva del usuario autenticado.
    @PatchMapping("/{id}/cancelar")
    public ResponseEntity<ReservaResponse> cancelar(@PathVariable Integer id,
            Authentication authentication) {
        return ResponseEntity.ok(reservaService.cancelar(id, authentication.getName()));
    }

    // @juan david - libera una reserva en curso del usuario autenticado.
    @PatchMapping("/{id}/liberar")
    public ResponseEntity<ReservaResponse> liberar(@PathVariable Integer id,
            Authentication authentication) {
        return ResponseEntity.ok(reservaService.liberar(id, authentication.getName()));
    }
}
