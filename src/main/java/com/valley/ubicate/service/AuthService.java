package com.valley.ubicate.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.AuthResponse;
import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.dto.RegisterRequest;
import com.valley.ubicate.exception.CuentaNoVerificadaException;
import com.valley.ubicate.exception.InvalidCredentialsException;
import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.PropositoToken;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TokenVerificacion;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.MatriculaRepository;
import com.valley.ubicate.repository.RolRepository;
import com.valley.ubicate.repository.SedeRepository;
import com.valley.ubicate.repository.TokenVerificacionRepository;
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
    private final RolRepository rolRepository;
    private final SedeRepository sedeRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenVerificacionRepository tokenVerificacionRepository;
    private final MatriculaRepository matriculaRepository;
    private final EmailService emailService;

    private final SecureRandom secureRandom = new SecureRandom();

    //@esteban moreno
    //inyeccion de dependencias por constructor
    //@esteban se agrega el validador del dominio institucional para reutilizar
    //la misma regla en login, logout y el futuro registro
    public AuthService(AuthenticationManager authenticationManager,
                       UsuarioRepository usuarioRepository,
                       JwtService jwtService,
                       CorreoInstitucionalValidator correoInstitucionalValidator,
                       RolRepository rolRepository,
                       SedeRepository sedeRepository,
                       PasswordEncoder passwordEncoder,
                       TokenVerificacionRepository tokenVerificacionRepository,
                       MatriculaRepository matriculaRepository,
                       EmailService emailService) {
        this.authenticationManager = authenticationManager;
        this.usuarioRepository = usuarioRepository;
        this.jwtService = jwtService;
        this.correoInstitucionalValidator = correoInstitucionalValidator;
        this.rolRepository = rolRepository;
        this.sedeRepository = sedeRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenVerificacionRepository = tokenVerificacionRepository;
        this.matriculaRepository = matriculaRepository;
        this.emailService = emailService;
    }

    //@esteban moreno
    //autentica las credenciales, si fallan lanza la excepcion propia que el
    //handler global convierte en 401, si todo es correcto genera el token
    public AuthResponse login(LoginRequest request) {
        //@esteban valida que el correo sea del dominio de la universidad antes
        //de intentar autenticar, la excepcion la responde el handler global
        correoInstitucionalValidator.validar(request.getCorreoInstitucional());

        Optional<Usuario> usuarioOpt = usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional());
        if (usuarioOpt.isPresent()) {
            Usuario usuario = usuarioOpt.get();
            if (usuario.isRequiereDefinirContrasenia()) {
                throw new InvalidCredentialsException();
            }
            if (usuario.getEstadoUsuario() == EstadoUsuario.CREADO) {
                if (passwordEncoder.matches(request.getContrasenia(), usuario.getContraseniaHash())) {
                    throw new CuentaNoVerificadaException();
                } else {
                    log.warn("Intento de login fallido - contrasenia incorrecta: {}", request.getCorreoInstitucional());
                    throw new InvalidCredentialsException();
                }
            }
            if (usuario.getEstadoUsuario() == EstadoUsuario.SUSPENDIDO) {
                log.warn("Intento de login fallido - usuario suspendido: {}", request.getCorreoInstitucional());
                throw new InvalidCredentialsException();
            }
        }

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
            // si es cuenta no verificada y contraseña correcta ya lo manejamos arriba; aqui generico
            throw new InvalidCredentialsException();
        }

        Usuario usuario = usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional())
                .orElseThrow(() -> new IllegalStateException("Usuario autenticado no encontrado"));

        if (usuario.isRequiereDefinirContrasenia()) {
            throw new InvalidCredentialsException();
        }

        if (usuario.getEstadoUsuario() == EstadoUsuario.CREADO) {
            throw new CuentaNoVerificadaException();
        }
        if (usuario.getEstadoUsuario() == EstadoUsuario.SUSPENDIDO) {
            throw new InvalidCredentialsException();
        }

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
                .codigoInstitucional(usuario.getCodigoInstitucional())
                .programa(obtenerPrograma(usuario.getId()))
                .build();
    }

    // @juan david - obtiene el programa academico del usuario usando matricula -> grupo -> programa
    private String obtenerPrograma(Integer usuarioId) {
        return matriculaRepository.findProgramasByEstudianteId(usuarioId)
                .stream()
                .findFirst()
                .orElse(null);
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

    @Transactional
    public void register(RegisterRequest request) {
        String correo = request.getCorreoInstitucional() != null ? request.getCorreoInstitucional().trim().toLowerCase() : null;
        correoInstitucionalValidator.validar(correo);

        if (usuarioRepository.findByCorreoInstitucional(correo).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Correo ya registrado");
        }

        String contrasenia = request.getContrasenia() != null ? request.getContrasenia() : "";
        StringBuilder faltantes = new StringBuilder();
        if (contrasenia.length() < 8) {
            faltantes.append("mínimo 8 caracteres");
        }
        boolean tieneMayuscula = contrasenia.chars().anyMatch(Character::isUpperCase);
        boolean tieneNumero = contrasenia.chars().anyMatch(Character::isDigit);
        if (!tieneMayuscula) {
            if (faltantes.length() > 0) {
                faltantes.append(", ");
            }
            faltantes.append("mayúscula");
        }
        if (!tieneNumero) {
            if (faltantes.length() > 0) {
                faltantes.append(", ");
            }
            faltantes.append("número");
        }
        if (faltantes.length() > 0) {
            throw new IllegalArgumentException("La contraseña debe tener: " + faltantes.toString());
        }

        Rol rol = rolRepository.findByNombre("ESTUDIANTE")
                .orElseThrow(() -> new IllegalStateException("Rol no encontrado"));
        Sede sede = sedeRepository.findByNombre("Cali")
                .orElseThrow(() -> new IllegalStateException("Sede no encontrada"));

        Usuario usuario = Usuario.builder()
                .nombre(request.getNombre())
                .correoInstitucional(correo)
                .contraseniaHash(passwordEncoder.encode(contrasenia))
                .rol(rol)
                .sede(sede)
                .estadoUsuario(EstadoUsuario.CREADO)
                .tokenVersion(0)
                .notificacionesActivas(true)
                .build();
        usuario.setTokenVersion(0);
        usuario.setNotificacionesActivas(true);
        usuario = usuarioRepository.save(usuario);

        enviarTokenVerificacion(usuario);
    }

    @Transactional
    public void resendVerification(String correoInstitucional) {
        String correo = correoInstitucional != null ? correoInstitucional.trim().toLowerCase() : null;
        correoInstitucionalValidator.validar(correo);
        Optional<Usuario> usuarioOpt = usuarioRepository.findByCorreoInstitucional(correo);
        if (usuarioOpt.isEmpty()) {
            return;
        }
        Usuario usuario = usuarioOpt.get();
        if (usuario.getEstadoUsuario() != EstadoUsuario.CREADO) {
            return;
        }
        enviarTokenVerificacion(usuario);
    }

    @Transactional
    public String verify(String token) {
        if (token == null || token.isBlank()) {
            return "INVALID";
        }
        String tokenHash = hashToken(token);
        Optional<TokenVerificacion> tokenOpt = tokenVerificacionRepository.findByTokenHash(tokenHash);
        if (tokenOpt.isEmpty()) {
            return "INVALID";
        }
        TokenVerificacion tv = tokenOpt.get();
        if (tv.getUsadoEn() != null) {
            return "USED";
        }
        if (!tv.getExpiraEn().isAfter(LocalDateTime.now())) {
            return "EXPIRED";
        }
        Usuario usuario = tv.getUsuario();
        // Los enlaces anteriores solo verifican cuentas que ya tienen contraseña.
        if (tv.getProposito() != PropositoToken.VERIFICACION_CORREO
                || usuario.getEstadoUsuario() != EstadoUsuario.CREADO
                || usuario.isRequiereDefinirContrasenia()) {
            return "INVALID";
        }
        usuario.setEstadoUsuario(EstadoUsuario.VERIFICADO);
        usuarioRepository.save(usuario);
        tv.setUsadoEn(LocalDateTime.now());
        tokenVerificacionRepository.save(tv);
        return "OK";
    }

    private void enviarTokenVerificacion(Usuario usuario) {
        tokenVerificacionRepository.deleteAllByUsuario(usuario);
        String token = generarToken();
        String tokenHash = hashToken(token);
        TokenVerificacion tv = TokenVerificacion.builder()
                .usuario(usuario)
                .tokenHash(tokenHash)
                .expiraEn(LocalDateTime.now().plusHours(24))
                .creadoEn(LocalDateTime.now())
                .build();
        tokenVerificacionRepository.save(tv);
        try {
            emailService.sendVerificationEmail(usuario, token);
        } catch (Exception e) {
            log.warn("error enviando correo de verificacion", e);
        }
    }

    private String generarToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private String hashToken(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("error al hashear token", e);
        }
    }

}
