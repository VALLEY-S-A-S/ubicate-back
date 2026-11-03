package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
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
import com.valley.ubicate.repository.MatriculaRepository;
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
    @Mock RolRepository rolRepository;
    @Mock SedeRepository sedeRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock TokenVerificacionRepository tokenVerificacionRepository;
    @Mock MatriculaRepository matriculaRepository;
    @Mock EmailService emailService;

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
        when(matriculaRepository.findProgramasByEstudianteId(1))
                .thenReturn(List.of("Ingeniería de Sistemas"));

        AuthResponse response = authService.login(request);

        assertThat(response.getToken()).isEqualTo("token-falso");
        assertThat(response.getCorreoInstitucional()).isEqualTo(usuario.getCorreoInstitucional());
        assertThat(response.getRol()).isEqualTo("ESTUDIANTE");
        assertThat(response.getSedeId()).isEqualTo(2);
        assertThat(response.getCodigoInstitucional()).isEqualTo("202312345");
        assertThat(response.getPrograma()).isEqualTo("Ingeniería de Sistemas");

        verify(authenticationManager).authenticate(any());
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
    void logout_ShouldIncrementTokenVersion_WhenUserExists() {
        Usuario usuario = Usuario.builder()
                .id(1)
                .correoInstitucional("test@correounivalle.edu.co")
                .tokenVersion(0)
                .build();

        when(usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional()))
                .thenReturn(Optional.of(usuario));

        authService.logout(request.getCorreoInstitucional());

        verify(usuarioRepository).save(usuario);
        assertThat(usuario.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void registroExitoso_creaUsuarioPendienteVerificacion() {
        RegisterRequest req = RegisterRequest.builder()
                .nombre("Test")
                .correoInstitucional("test@correounivalle.edu.co")
                .contrasenia("Password1")
                .build();
        when(usuarioRepository.findByCorreoInstitucional(anyString())).thenReturn(Optional.empty());
        when(rolRepository.findByNombre("ESTUDIANTE")).thenReturn(Optional.of(Rol.builder().id(1).nombre("ESTUDIANTE").build()));
        when(sedeRepository.findByNombre("Cali")).thenReturn(Optional.of(Sede.builder().id(1).nombre("Cali").build()));
        when(passwordEncoder.encode("Password1")).thenReturn("hash");
        Usuario saved = Usuario.builder().id(10).correoInstitucional(req.getCorreoInstitucional()).build();
        when(usuarioRepository.save(any(Usuario.class))).thenReturn(saved);

        authService.register(req);

        verify(usuarioRepository).save(any(Usuario.class));
        verify(tokenVerificacionRepository).deleteAllByUsuario(any(Usuario.class));
        verify(tokenVerificacionRepository).save(any(com.valley.ubicate.model.TokenVerificacion.class));
        verify(emailService).sendVerificationEmail(any(Usuario.class), anyString());
    }

    @Test
    void registroConCorreoDuplicado_lanza409() {
        RegisterRequest req = RegisterRequest.builder()
                .nombre("Test")
                .correoInstitucional("test@correounivalle.edu.co")
                .contrasenia("Password1")
                .build();
        when(usuarioRepository.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(new Usuario()));
        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void registroConDominioInvalido_lanzaExcepcion() {
        RegisterRequest req = RegisterRequest.builder()
                .nombre("Test")
                .correoInstitucional("test@gmail.com")
                .contrasenia("Password1")
                .build();
        org.mockito.Mockito.doThrow(new com.valley.ubicate.exception.CorreoInstitucionalInvalidoException())
                .when(correoInstitucionalValidator).validar(anyString());
        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(com.valley.ubicate.exception.CorreoInstitucionalInvalidoException.class);
    }

    @Test
    void registroConContraseniaDebil_lanzaExcepcionUnSoloMensaje() {
        RegisterRequest req = RegisterRequest.builder()
                .nombre("Test")
                .correoInstitucional("test@correounivalle.edu.co")
                .contrasenia("pass")
                .build();
        when(usuarioRepository.findByCorreoInstitucional(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mayúscula")
                .hasMessageContaining("número");
    }

    @Test
    void loginConCuentaPendienteYContraseniaCorrecta_lanzaCuentaNoVerificada() {
        Usuario usuario = usuarioDePrueba();
        usuario.setEstadoUsuario(EstadoUsuario.PENDIENTE_VERIFICACION);
        when(usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional()))
                .thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches(request.getContrasenia(), usuario.getContraseniaHash())).thenReturn(true);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(CuentaNoVerificadaException.class);
    }

    @Test
    void loginConCuentaPendienteYContraseniaIncorrecta_lanzaInvalidCredentials() {
        Usuario usuario = usuarioDePrueba();
        usuario.setEstadoUsuario(EstadoUsuario.PENDIENTE_VERIFICACION);
        when(usuarioRepository.findByCorreoInstitucional(request.getCorreoInstitucional()))
                .thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches(request.getContrasenia(), usuario.getContraseniaHash())).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(InvalidCredentialsException.class);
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
