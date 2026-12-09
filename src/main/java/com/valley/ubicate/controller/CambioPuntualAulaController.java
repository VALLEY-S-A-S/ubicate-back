package com.valley.ubicate.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.CambioPuntualAulaDtos.CambioRequest;
import com.valley.ubicate.dto.CambioPuntualAulaDtos.CambioResponse;
import com.valley.ubicate.dto.CambioPuntualAulaDtos.FinalizarClaseResponse;
import com.valley.ubicate.dto.CambioPuntualAulaDtos.ProximasResponse;
import com.valley.ubicate.service.CambioPuntualAulaService;
import com.valley.ubicate.service.FinalizarClaseService;

//@HU-25 - cambio puntual de salón de una clase, exclusivo de docentes. La
//identidad sale siempre del token; el móvil solo envía franja y salón destino.
@RestController
@RequestMapping("/api/horarios/mios")
public class CambioPuntualAulaController {

    private final CambioPuntualAulaService servicio;
    private final FinalizarClaseService finalizarClaseService;

    public CambioPuntualAulaController(CambioPuntualAulaService servicio,
            FinalizarClaseService finalizarClaseService) {
        this.servicio = servicio;
        this.finalizarClaseService = finalizarClaseService;
    }

    //@HU-25 - próxima ocurrencia futura de cada clase del docente, con el
    //salón habitual y el que quedaría vigente si ya hay un cambio.
    @GetMapping("/proximas")
    public ResponseEntity<ProximasResponse> proximas(Authentication authentication) {
        return ResponseEntity.ok(servicio.proximas(authentication.getName()));
    }

    //@HU-25 - cambia el salón de la próxima ocurrencia de la franja indicada.
    //La fecha se resuelve en el servidor: no viaja desde el móvil.
    @PostMapping("/{franjaId}/cambio-puntual")
    public ResponseEntity<CambioResponse> cambiar(
            @PathVariable Integer franjaId,
            @RequestBody CambioRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(servicio.cambiarResponse(
                authentication.getName(), franjaId, request == null ? null : request.espacioId()));
    }

    //@HU-25 - vuelve la próxima ocurrencia de la franja a su salón habitual.
    @PostMapping("/{franjaId}/cambio-puntual/cancelacion")
    public ResponseEntity<CambioResponse> cancelar(
            @PathVariable Integer franjaId,
            Authentication authentication) {
        return ResponseEntity.ok(servicio.cancelarResponse(authentication.getName(), franjaId));
    }

    //@feat/close-space-teacher - finaliza la clase en curso y avisa a logística.
    @PostMapping("/{franjaId}/finalizar")
    public ResponseEntity<FinalizarClaseResponse> finalizar(
            @PathVariable Integer franjaId,
            Authentication authentication) {
        return ResponseEntity.ok(finalizarClaseService.finalizar(
                authentication.getName(), franjaId));
    }
}
