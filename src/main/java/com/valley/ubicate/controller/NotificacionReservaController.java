package com.valley.ubicate.controller;

import java.time.LocalDateTime;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.NotificacionNoLeidasResponse;
import com.valley.ubicate.dto.NotificacionReservaResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.service.NotificacionReservaService;

@RestController
@RequestMapping("/api/notificaciones/reservas")
public class NotificacionReservaController {

    private final NotificacionReservaService notificacionService;

    public NotificacionReservaController(NotificacionReservaService notificacionService) {
        this.notificacionService = notificacionService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<NotificacionReservaResponse>> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime hasta,
            @RequestParam(required = false) String tipoEvento,
            @RequestParam(required = false) Boolean leida,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        int pagina = Math.max(0, page);
        int tamano = Math.max(1, Math.min(size, 100));
        return ResponseEntity.ok(notificacionService.listar(
                authentication.getName(), desde, hasta, tipoEvento, leida, pagina, tamano));
    }

    @GetMapping("/no-leidas")
    public ResponseEntity<NotificacionNoLeidasResponse> contarNoLeidas(Authentication authentication) {
        return ResponseEntity.ok(new NotificacionNoLeidasResponse(
                notificacionService.contarNoLeidas(authentication.getName())));
    }

    @GetMapping("/{id}")
    public ResponseEntity<NotificacionReservaResponse> obtener(@PathVariable Integer id, Authentication authentication) {
        return ResponseEntity.ok(notificacionService.obtener(id, authentication.getName()));
    }

    @PatchMapping("/{id}/leer")
    public ResponseEntity<NotificacionReservaResponse> marcarLeida(@PathVariable Integer id,
            Authentication authentication) {
        return ResponseEntity.ok(notificacionService.marcarLeida(id, authentication.getName()));
    }

    @PatchMapping("/leer-todas")
    public ResponseEntity<Void> marcarTodasLeidas(Authentication authentication) {
        notificacionService.marcarTodasLeidas(authentication.getName());
        return ResponseEntity.noContent().build();
    }
}
