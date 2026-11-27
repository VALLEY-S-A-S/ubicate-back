package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.AuthResponse;
import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.dto.RegisterRequest;
import com.valley.ubicate.exception.CuentaNoVerificadaException;
import com.valley.ubicate.exception.InvalidCredentialsException;
import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.RolRepository;
import com.valley.ubicate.repository.SedeRepository;
import com.valley.ubicate.repository.TokenVerificacionRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.service.EmailService;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;

//@esteban moreno
//pruebas unitarias del servicio de autenticacion, se mockean las dependencias
//para validar la logica de negocio del login de forma aislada
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock AuthenticationManager authenticationManager;
    @Mock UsuarioRepository usuarioRepository;
    @Mock JwtService jwtService;
    @Mock CorreoInstitucionalValidator correoInstitucionalValidator;
    @Mock PasswordEncoder passwordEncoder;
    @Mock TokenVerificacionRepository tokenVerificacionRepository;
    @Mock EmailService emailService;
    @Mock AccountService accounts;

    @InjectMocks AuthService authService;

    private LoginRequest request;

    @BeforeEach
    void setUp() {
        request = LoginRequest.builder()
                .correoInstitucional("test@correounivalle.edu.co")
                .contrasenia("password123")
                .build();
    }

    @Test
    void loginExitoso_devuelveAuthResponse() {
        Usuario usuario = usuarioDePrueba();

        when(usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional()))
                .thenReturn(Optional.of(usuario));
        when(jwtService.generateToken(usuario)).thenReturn("token-falso");

        AuthResponse response = authService.login(request);

        assertThat(response.getToken()).isEqualTo("token-falso");
        assertThat(response.getCorreoInstitucional()).isEqualTo(usuario.getCorreoInstitucional());
        assertThat(response.getRol()).isEqualTo("ESTUDIANTE");
        assertThat(response.getSedeId()).isEqualTo(2);
        assertThat(response.getCodigoInstitucional()).isEqualTo("202312345");
        //@esteban moreno
        //el programa ya no se calcula desde las matriculas: queda nulo y el
        //login no depende de un dato academico que casi siempre esta vacio.
        assertThat(response.getPrograma()).isNull();

        verify(authenticationManager).authenticate(any());
    }

    //@esteban moreno
    //el perfil tampoco resuelve el programa; con la tabla de programas casi
    //vacia el campo llega nulo y la sesion sigue funcionando.
    @Test
    void meDevuelvePerfilSinPrograma() {
        Usuario usuario = usuarioDePrueba();

        when(usuarioRepository.findByCorreoInstitucional("test@correounivalle.edu.co"))
                .thenReturn(Optional.of(usuario));

        var perfil = authService.me("test@correounivalle.edu.co");

        assertThat(perfil.correoInstitucional()).isEqualTo(usuario.getCorreoInstitucional());
        assertThat(perfil.rol()).isEqualTo("ESTUDIANTE");
        assertThat(perfil.programa()).isNull();
    }

    @Test
    void loginConCorreoInexistente_lanzaInvalidCredentials() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new UsernameNotFoundException("no existe"));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginConContraseniaIncorrecta_lanzaInvalidCredentials() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void loginConUsuarioSuspendido_lanzaInvalidCredentials() {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new DisabledException("disabled"));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void logout_delegaIdentidadAutenticada() {
        authService.logout("actor@correounivalle.edu.co", "test@correounivalle.edu.co");
        verify(accounts).logout("actor@correounivalle.edu.co", "test@correounivalle.edu.co");
    }

    @Test
    void loginConCuentaPendienteYContraseniaCorrecta_lanzaCuentaNoVerificada() {
        Usuario usuario = usuarioDePrueba();
        usuario.setEstadoUsuario(EstadoUsuario.CREADO);
        when(usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional()))
                .thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches(request.getContrasenia(), usuario.getContraseniaHash())).thenReturn(true);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(CuentaNoVerificadaException.class);
    }

    @Test
    void loginConCuentaPendienteYContraseniaIncorrecta_lanzaInvalidCredentials() {
        Usuario usuario = usuarioDePrueba();
        usuario.setEstadoUsuario(EstadoUsuario.CREADO);
        when(usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional()))
                .thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches(request.getContrasenia(), usuario.getContraseniaHash())).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void cambioDeContraseniaDelegaYEnviaCorreoDeConfirmacion() {
        var request = com.valley.ubicate.dto.ChangePasswordRequest.builder()
                .contraseniaActual("Actual1")
                .contraseniaNueva("NuevaPassword1")
                .build();
        var cambio = new AccountService.CambioContrasenia(
                "Usuario Prueba", "test@correounivalle.edu.co", LocalDateTime.of(2026, 11, 26, 14, 30));
        when(accounts.changePassword("test@correounivalle.edu.co", "Actual1", "NuevaPassword1"))
                .thenReturn(cambio);

        authService.changePassword("test@correounivalle.edu.co", request);

        verify(emailService).sendPasswordChangedEmail(
                "Usuario Prueba", "test@correounivalle.edu.co", cambio.fecha());
    }

    @Test
    void cambioDeContraseniaFallidoNoEnviaCorreo() {
        var request = com.valley.ubicate.dto.ChangePasswordRequest.builder()
                .contraseniaActual("Incorrecta1")
                .contraseniaNueva("NuevaPassword1")
                .build();
        when(accounts.changePassword("test@correounivalle.edu.co", "Incorrecta1", "NuevaPassword1"))
                .thenThrow(new IllegalArgumentException("La contraseña actual no es correcta."));

        assertThatThrownBy(() -> authService.changePassword("test@correounivalle.edu.co", request))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(emailService);
    }

    private Usuario usuarioDePrueba() {
        Rol rol = Rol.builder().id(1).nombre("ESTUDIANTE").build();
        return Usuario.builder()
                .id(1)
                .rol(rol)
                .sede(com.valley.ubicate.model.Sede.builder().id(2).nombre("Palmira").build())
                .correoInstitucional("test@correounivalle.edu.co")
                .nombre("Usuario Prueba")
                .codigoInstitucional("202312345")
                .contraseniaHash("hash")
                .estadoUsuario(EstadoUsuario.VERIFICADO)
                .notificacionesActivas(true)
                .tokenVersion(0)
                .build();
    }
}
