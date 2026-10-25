package com.valley.ubicate.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.AuthResponse;
import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.JwtService;

import jakarta.validation.Valid;

//@esteban moreno
//controlador de autenticacion, expone el endpoint de login que valida las
//credenciales y devuelve el token jwt junto con los datos del usuario
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepository;

    //@esteban moreno
    //inyeccion de dependencias por constructor
    public AuthController(AuthenticationManager authenticationManager,
                          JwtService jwtService,
                          UsuarioRepository usuarioRepository) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.usuarioRepository = usuarioRepository;
    }

    //@esteban moreno
    //metodo de login, recibe correo y contrasenia, autentica con spring
    //security y si todo es correcto genera el token jwt para el cliente
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getCorreoInstitucional(),
                            request.getContrasenia()
                    )
            );
        } catch (BadCredentialsException | DisabledException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Correo y/o contraseña incorrectos"));
        }

        Usuario usuario = usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional())
                .orElseThrow(() -> new IllegalStateException("Usuario autenticado no encontrado"));

        String token = jwtService.generateToken(usuario);

        AuthResponse response = AuthResponse.builder()
                .token(token)
                .id(usuario.getId())
                .correoInstitucional(usuario.getCorreoInstitucional())
                .nombre(usuario.getNombre())
                .rol(usuario.getRol().getNombre())
                .build();

        return ResponseEntity.ok(response);
    }

}
