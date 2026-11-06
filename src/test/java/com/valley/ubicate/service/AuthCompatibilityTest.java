package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.exception.InvalidCredentialsException;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuthCompatibilityTest {
    @Mock UsuarioRepository usuarios;
    @Mock TokenVerificacionRepository tokens;
    @Mock CorreoInstitucionalValidator correoValidator;
    @InjectMocks AuthService auth;

    private Usuario usuario;
    private TokenVerificacion token;
    private String hash;

    @BeforeEach
    void preparar() throws Exception {
        hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest("enlace-anterior".getBytes(StandardCharsets.UTF_8)));
        usuario = Usuario.builder().estadoUsuario(EstadoUsuario.CREADO)
                .correoInstitucional("Test@correounivalle.edu.co")
                .rol(Rol.builder().nombre("ESTUDIANTE").build())
                .contraseniaHash("hash-existente").build();
        token = TokenVerificacion.builder().usuario(usuario).tokenHash(hash)
                .expiraEn(LocalDateTime.now().plusHours(1)).build();
    }

    @Test
    void enlaceAnterior_verificaCuentaConservandoSuContrasenia() {
        when(tokens.findByTokenHash(hash)).thenReturn(Optional.of(token));

        assertThat(auth.verify("enlace-anterior")).isEqualTo("OK");
        assertThat(usuario.getEstadoUsuario()).isEqualTo(EstadoUsuario.VERIFICADO);
        assertThat(usuario.getContraseniaHash()).isEqualTo("hash-existente");
        assertThat(token.getUsadoEn()).isNotNull();
        verify(usuarios).save(usuario);
        verify(tokens).save(token);
    }

    @Test
    void enlaceDeActivacion_noPuedeUsarVerificacionAntigua() {
        token.setProposito(PropositoToken.ACTIVACION_CUENTA);
        assertRechazadoSinCambios();
    }

    @Test
    void cuentaSinContrasenia_noPuedeUsarVerificacionAntigua() {
        usuario.setRequiereDefinirContrasenia(true);
        assertRechazadoSinCambios();
    }

    @ParameterizedTest
    @EnumSource(value = EstadoUsuario.class, names = {"SUSPENDIDO", "VERIFICADO"})
    void enlaceAnterior_noCambiaCuentasFueraDeCreado(EstadoUsuario estado) {
        usuario.setEstadoUsuario(estado);
        assertRechazadoSinCambios();
        assertThat(usuario.getEstadoUsuario()).isEqualTo(estado);
    }

    @Test
    void enlaceVencido_noVerificaCuenta() {
        token.setExpiraEn(LocalDateTime.now().minusSeconds(1));
        when(tokens.findByTokenHash(hash)).thenReturn(Optional.of(token));
        assertThat(auth.verify("enlace-anterior")).isEqualTo("EXPIRED");
        verify(usuarios, never()).save(any());
        verify(tokens, never()).save(any());
    }

    @Test
    void enlaceUsado_noVerificaCuenta() {
        token.setUsadoEn(LocalDateTime.now());
        when(tokens.findByTokenHash(hash)).thenReturn(Optional.of(token));
        assertThat(auth.verify("enlace-anterior")).isEqualTo("USED");
        verify(usuarios, never()).save(any());
    }

    @Test
    void loginImportado_rechazaCuentaSinContraseniaDefinida() {
        usuario.setRequiereDefinirContrasenia(true);
        when(usuarios.findByCorreoInstitucional(usuario.getCorreoInstitucional()))
                .thenReturn(Optional.of(usuario));

        assertThatThrownBy(() -> auth.login(LoginRequest.builder()
                .correoInstitucional(usuario.getCorreoInstitucional()).contrasenia("Password1").build()))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void seguridad_soloHabilitaVerificadosConContraseniaDefinida() {
        when(usuarios.findByCorreoInstitucional(usuario.getCorreoInstitucional()))
                .thenReturn(Optional.of(usuario));
        var servicio = new CustomUserDetailsService(usuarios);
        for (EstadoUsuario estado : EstadoUsuario.values()) {
            usuario.setEstadoUsuario(estado);
            usuario.setRequiereDefinirContrasenia(false);
            assertThat(servicio.loadUserByUsername(usuario.getCorreoInstitucional()).isEnabled())
                    .isEqualTo(estado == EstadoUsuario.VERIFICADO);
            usuario.setRequiereDefinirContrasenia(true);
            assertThat(servicio.loadUserByUsername(usuario.getCorreoInstitucional()).isEnabled()).isFalse();
        }
    }

    private void assertRechazadoSinCambios() {
        when(tokens.findByTokenHash(hash)).thenReturn(Optional.of(token));
        assertThat(auth.verify("enlace-anterior")).isEqualTo("INVALID");
        assertThat(token.getUsadoEn()).isNull();
        verify(usuarios, never()).save(any());
        verify(tokens, never()).save(any());
    }
}
