package com.valley.ubicate.service;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;

import com.valley.ubicate.dto.AuthResponse;
import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.exception.InvalidCredentialsException;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.JwtService;

//@esteban moreno
//servicio de autenticacion, contiene la logica de negocio del login: valida
//las credenciales, busca el usuario, genera el token y arma la respuesta
@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final JwtService jwtService;

    //@esteban moreno
    //inyeccion de dependencias por constructor
    public AuthService(AuthenticationManager authenticationManager,
                       UsuarioRepository usuarioRepository,
                       JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.usuarioRepository = usuarioRepository;
        this.jwtService = jwtService;
    }

    //@esteban moreno
    //autentica las credenciales, si fallan lanza la excepcion propia que el
    //handler global convierte en 401, si todo es correcto genera el token
    public AuthResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getCorreoInstitucional(),
                            request.getContrasenia()
                    )
            );
        } catch (BadCredentialsException | DisabledException e) {
            throw new InvalidCredentialsException();
        }

        Usuario usuario = usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional())
                .orElseThrow(() -> new IllegalStateException("Usuario autenticado no encontrado"));

        String token = jwtService.generateToken(usuario);

        return AuthResponse.builder()
                .token(token)
                .id(usuario.getId())
                .correoInstitucional(usuario.getCorreoInstitucional())
                .nombre(usuario.getNombre())
                .rol(usuario.getRol().getNombre())
                .build();
    }

}
