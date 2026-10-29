package com.valley.ubicate.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.AuthResponse;
import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.dto.LogoutRequest;
import com.valley.ubicate.service.AuthService;

import jakarta.validation.Valid;
import java.util.Map;

//@esteban moreno
//controlador de autenticacion, solo expone el endpoint de login y delega
//toda la logica al servicio, aqui se trata unicamente la capa http
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    //@esteban moreno
    //inyeccion de dependencias por constructor
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    //@esteban moreno
    //endpoint de login, recibe las credenciales y devuelve el token con los
    //datos del usuario, la logica vive en el servicio
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    //@santiago montenegro
    //endpoint de logout, recibe el correo institucional y cierra la sesión
    //incrementando el tokenVersion, invalidando tokens JWT anteriores
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request.getCorreoInstitucional());
        return ResponseEntity.ok(Map.of("message", "Sesión Cerrada"));
    }

}
