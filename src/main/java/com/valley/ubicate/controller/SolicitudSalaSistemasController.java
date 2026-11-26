package com.valley.ubicate.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.CambioPuntualAulaDtos.SolicitudSalaSistemasRequest;
import com.valley.ubicate.service.SolicitudSalaSistemasService;

/**
 * Formulario externo de Sala de sistemas. No crea reserva ni cambia el
 * horario: solo envía el correo al responsable con copia al solicitante.
 */
@RestController
@RequestMapping("/api/solicitudes/sala-sistemas")
public class SolicitudSalaSistemasController {

    private final SolicitudSalaSistemasService servicio;

    public SolicitudSalaSistemasController(SolicitudSalaSistemasService servicio) {
        this.servicio = servicio;
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> enviar(
            @RequestBody SolicitudSalaSistemasRequest request,
            Authentication authentication) {
        servicio.enviar(request, authentication.getName());
        return ResponseEntity.ok(Map.of("mensaje",
                "Solicitud enviada. Se envió una copia a tu correo institucional."));
    }
}
