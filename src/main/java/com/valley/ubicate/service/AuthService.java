package com.valley.ubicate.service;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.valley.ubicate.dto.AuthResponse;
import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.exception.InvalidCredentialsException;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;

import lombok.extern.slf4j.Slf4j;

//@esteban moreno
    //servicio de autenticacion, contiene la logica de negocio del login: valida
    //las credenciales, busca el usuario, genera el token y arma la respuesta
@Slf4j
@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository usuarioRepository;
    private final JwtService jwtService;
    private final CorreoInstitucionalValidator correoInstitucionalValidator;

    //@esteban moreno
    //inyeccion de dependencias por constructor
    //@esteban se agrega el validador del dominio institucional para reutilizar
    //la misma regla en login, logout y el futuro registro
    public AuthService(AuthenticationManager authenticationManager,
                       UsuarioRepository usuarioRepository,
                       JwtService jwtService,
                       CorreoInstitucionalValidator correoInstitucionalValidator) {
        this.authenticationManager = authenticationManager;
        this.usuarioRepository = usuarioRepository;
        this.jwtService = jwtService;
        this.correoInstitucionalValidator = correoInstitucionalValidator;
    }

    //@esteban moreno
    //autentica las credenciales, si fallan lanza la excepcion propia que el
    //handler global convierte en 401, si todo es correcto genera el token
    public AuthResponse login(LoginRequest request) {
        //@esteban valida que el correo sea del dominio de la universidad antes
        //de intentar autenticar, la excepcion la responde el handler global
        correoInstitucionalValidator.validar(request.getCorreoInstitucional());

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getCorreoInstitucional(),
                            request.getContrasenia()
                    )
            );
        } catch (UsernameNotFoundException e) {
            //@esteban moreno
            //log warn para saber que el correo no existe, solo se ve en el
            //servidor, el usuario recibe el mismo mensaje generico
            log.warn("Intento de login fallido - correo no encontrado: {}", request.getCorreoInstitucional());
            throw new InvalidCredentialsException();
        } catch (BadCredentialsException e) {
            //@esteban moreno
            //log warn para saber que la contrasenia es incorrecta
            log.warn("Intento de login fallido - contrasenia incorrecta: {}", request.getCorreoInstitucional());
            throw new InvalidCredentialsException();
        } catch (DisabledException e) {
            //@esteban moreno
            //log warn para saber que el usuario no esta verificado o suspendido
            log.warn("Intento de login fallido - usuario no verificado o suspendido: {}", request.getCorreoInstitucional());
            throw new InvalidCredentialsException();
        }

        Usuario usuario = usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional())
                .orElseThrow(() -> new IllegalStateException("Usuario autenticado no encontrado"));

        String token = jwtService.generateToken(usuario);

        //@esteban moreno
        //log info para registrar un login exitoso en el servidor
        log.info("Login exitoso: {}", usuario.getCorreoInstitucional());

        return AuthResponse.builder()
                .token(token)
                .id(usuario.getId())
                .correoInstitucional(usuario.getCorreoInstitucional())
                .nombre(usuario.getNombre())
                .rol(usuario.getRol().getNombre())
                .sedeId(usuario.getSede() != null ? usuario.getSede().getId() : null)
                .build();
    }

    //@santiago montenegro
    //cierra la sesión del usuario incrementando el tokenVersion
    //haciendo inválido todos los tokens JWT anteriores
    public void logout(String correoInstitucional) {
        //@esteban valida el dominio institucional antes de buscar el usuario
        correoInstitucionalValidator.validar(correoInstitucional);

        Usuario usuario = usuarioRepository.findByCorreoInstitucional(correoInstitucional)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));

        usuario.setTokenVersion(usuario.getTokenVersion() + 1);
        usuarioRepository.save(usuario);

        log.info("Sesión cerrada para usuario: {}", correoInstitucional);
    }

}
