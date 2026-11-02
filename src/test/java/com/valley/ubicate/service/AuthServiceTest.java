package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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

import com.valley.ubicate.dto.AuthResponse;
import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.exception.InvalidCredentialsException;
import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.JwtService;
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

    private Usuario usuarioDePrueba() {
        Rol rol = Rol.builder().id(1).nombre("ESTUDIANTE").build();
        return Usuario.builder()
                .id(1)
                .rol(rol)
                .sede(com.valley.ubicate.model.Sede.builder().id(2).nombre("Palmira").build())
                .correoInstitucional("test@correounivalle.edu.co")
                .nombre("Usuario Prueba")
                .contraseniaHash("hash")
                .estadoUsuario(EstadoUsuario.VERIFICADO)
                .notificacionesActivas(true)
                .build();
    }
}
