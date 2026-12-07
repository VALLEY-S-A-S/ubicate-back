package com.valley.ubicate.service;

import java.util.Optional;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.valley.ubicate.dto.AuthResponse;
import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.dto.RegisterRequest;
import com.valley.ubicate.exception.CuentaNoVerificadaException;
import com.valley.ubicate.exception.InvalidCredentialsException;
import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.RolesUsuario;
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
    private final BootstrapService bootstrapService;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;

    private final AccountService accounts;

    //@esteban moreno
    //inyeccion de dependencias por constructor
    //@esteban se agrega el validador del dominio institucional para reutilizar
    //la misma regla en login, logout y el futuro registro
    //@esteban moreno: ya no se consulta el programa academico; la tabla
    //programa casi no tiene nombres y el campo del perfil se mantiene vacio.
    public AuthService(AuthenticationManager authenticationManager,
                       UsuarioRepository usuarioRepository,
                       JwtService jwtService,
                       CorreoInstitucionalValidator correoInstitucionalValidator,
                       BootstrapService bootstrapService,
                       PasswordEncoder passwordEncoder,
                       EmailService emailService, AccountService accounts) {
        this.authenticationManager = authenticationManager;
        this.usuarioRepository = usuarioRepository;
        this.jwtService = jwtService;
        this.correoInstitucionalValidator = correoInstitucionalValidator;
        this.bootstrapService = bootstrapService;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.accounts = accounts;
    }

    //@esteban moreno
    //autentica las credenciales, si fallan lanza la excepcion propia que el
    //handler global convierte en 401, si todo es correcto genera el token
    public AuthResponse login(LoginRequest request) {
        //@esteban valida que el correo sea del dominio de la universidad antes
        //de intentar autenticar, la excepcion la responde el handler global
        request.setCorreoInstitucional(AccountService.normalizar(request.getCorreoInstitucional()));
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

        if (!RolesUsuario.habilitado(usuario)) throw new InvalidCredentialsException();

        String token = jwtService.generateToken(usuario);

        //@esteban moreno
        //log info para registrar un login exitoso en el servidor
        log.info("Login exitoso: {}", usuario.getCorreoInstitucional());

        return AuthResponse.builder()
                .token(token)
                .id(usuario.getId())
                .correoInstitucional(usuario.getCorreoInstitucional())
                .nombre(usuario.getNombre()).nombres(usuario.getNombres()).apellidos(usuario.getApellidos()).cedulaOCodigo(usuario.getCedulaOCodigo()).cargo(usuario.getCargo()).documentoIdentidad(usuario.getDocumentoIdentidad())
                .rol(usuario.getRol().getNombre())
                .sedeId(usuario.getSede() != null ? usuario.getSede().getId() : null)
                .codigoInstitucional(usuario.getCodigoInstitucional())
                //@esteban moreno
                //el programa no se calcula: la tabla programa casi no tiene
                //nombres y el campo queda nulo hasta que existan esos datos.
                .programa(null)
                .build();
    }

    //@esteban moreno
    //el programa academico ya no se resuelve desde las matriculas: se quito
    //para no consultar datos que casi siempre vienen vacios y para que un
    //nombre nulo no pueda tumbar el login ni /api/auth/me.
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public com.valley.ubicate.dto.PerfilResponse me(String actor) {
        var usuario = usuarioRepository.findByCorreoInstitucional(AccountService.normalizar(actor))
                .orElseThrow(InvalidCredentialsException::new);
        if (!RolesUsuario.habilitado(usuario)) throw new InvalidCredentialsException();
        // lady vidal - expone la preferencia de notificaciones por correo en el perfil
        Boolean notificacionesActivas = usuario.getNotificacionesActivas() == null
                ? Boolean.TRUE
                : usuario.getNotificacionesActivas();
        return new com.valley.ubicate.dto.PerfilResponse(usuario.getId(), usuario.getNombre(),
                usuario.getCorreoInstitucional(), usuario.getRol().getNombre(),
                usuario.getSede() == null ? null : usuario.getSede().getId(),
                usuario.getSede() == null ? null : usuario.getSede().getNombre(),
                usuario.getCodigoInstitucional(), null, usuario.getNombres(), usuario.getApellidos(),
                usuario.getCedulaOCodigo(), usuario.getCargo(), usuario.getDocumentoIdentidad(),
                notificacionesActivas);
    }

    public void logout(String actor, String correo) { accounts.logout(actor, correo); }

    public void changePassword(String actor, com.valley.ubicate.dto.ChangePasswordRequest request) {
        var cambio = accounts.changePassword(actor, request.getContraseniaActual(), request.getContraseniaNueva());
        emailService.sendPasswordChangedEmail(cambio.nombre(), cambio.correo(), cambio.fecha());
    }

    //@juan david - respuesta generica para no revelar si el correo existe.
    public void requestPasswordReset(String correoInstitucional) {
        var dispatch = accounts.preparePasswordReset(correoInstitucional);
        if (dispatch != null) {
            emailService.sendPasswordResetEmail(
                    dispatch.usuario().getNombre(),
                    dispatch.usuario().getCorreoInstitucional(),
                    dispatch.token());
        }
    }

    public void resetPassword(String token, String nuevaContrasenia) {
        var cambio = accounts.resetPassword(token, nuevaContrasenia);
        emailService.sendPasswordChangedEmail(cambio.nombre(), cambio.correo(), cambio.fecha());
    }

    // lady vidal - delega la actualizacion de la preferencia de notificaciones por correo
    public com.valley.ubicate.dto.PreferenciaNotificacionResponse actualizarPreferenciaNotificaciones(
            String actor, com.valley.ubicate.dto.PreferenciaNotificacionRequest request) {
        return accounts.actualizarPreferenciaNotificaciones(actor, request.getNotificacionesActivas());
    }

    public void register(RegisterRequest request, String bootstrapKey) {
        bootstrapService.register(request, bootstrapKey);
    }

    public boolean requiresSetup() {
        return bootstrapService.requiresSetup();
    }

    public void resendVerification(String correo) {
        var envio = accounts.prepareResend(correo);
        if (envio != null) emailService.sendPreparedVerificationEmail(envio);
    }
    public String verify(String token) { return accounts.verify(token); }
    public java.util.Map<String,String> activate(com.valley.ubicate.dto.ActivateRequest request) {
        return accounts.activate(request);
    }
    public com.valley.ubicate.dto.ActivationInfoResponse activationInfo(String token) {
        return accounts.activationInfo(token);
    }
}
