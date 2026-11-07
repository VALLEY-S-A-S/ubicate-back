package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.valley.ubicate.dto.ActivationInfoRequest;
import com.valley.ubicate.exception.BootstrapException;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.crypto.password.PasswordEncoder;

class ActivationInfoTest {
    UsuarioRepository users=mock(UsuarioRepository.class);
    TokenVerificacionRepository tokens=mock(TokenVerificacionRepository.class);
    EnvioCorreoRepository mails=mock(EnvioCorreoRepository.class);
    PasswordEncoder encoder=mock(PasswordEncoder.class);
    Clock clock=Clock.fixed(Instant.parse("2026-11-06T12:00:00Z"),ZoneOffset.UTC);
    AccountService service=new AccountService(users,tokens,mails,mock(ImportacionUsuarioFilaRepository.class),encoder,new CorreoInstitucionalValidator(),clock,"http://localhost:5173");
    String raw="ab".repeat(32);
    Usuario user;
    TokenVerificacion token;
    @BeforeEach void fixture() {
        user=Usuario.builder().id(1).correoInstitucional("cuenta@correounivalle.edu.co").estadoUsuario(EstadoUsuario.CREADO)
                .contraseniaHash("hash-anterior").requiereDefinirContrasenia(true).tokenVersion(0).build();
        token=TokenVerificacion.builder().usuario(user).tokenHash(AccountService.hash(raw)).proposito(PropositoToken.ACTIVACION_CUENTA).expiraEn(LocalDateTime.now(clock).plusHours(24)).build();
        lenient().when(tokens.findPropietario(AccountService.hash(raw))).thenReturn(Optional.of(1));
        lenient().when(users.findParaActualizar(1)).thenReturn(Optional.of(user));
        lenient().when(tokens.findByTokenHash(AccountService.hash(raw))).thenReturn(Optional.of(token));
    }
    @Test void consultaRepetidaSoloDevuelveCorreoSinConsumirEnlace() {
        for(int i=0;i<2;i++) assertThat(service.activationInfo(raw).correoInstitucional()).isEqualTo(user.getCorreoInstitucional());
        assertThat(token.getUsadoEn()).isNull(); assertThat(user.getEstadoUsuario()).isEqualTo(EstadoUsuario.CREADO);
        assertThat(user.getContraseniaHash()).isEqualTo("hash-anterior"); assertThat(user.getTokenVersion()).isZero();
        verify(users,never()).save(any()); verify(tokens,never()).save(any()); verifyNoInteractions(mails,encoder);
    }
    @ParameterizedTest @ValueSource(strings={"EXPIRED","USED","PURPOSE","STATE","PASSWORD"})
    void noRevelaCorreoParaEnlacesNoHabilitados(String caso) {
        String expected="INVALID";
        switch(caso) {
            case "EXPIRED" -> {token.setExpiraEn(LocalDateTime.now(clock));expected="EXPIRED";}
            case "USED" -> {token.setUsadoEn(LocalDateTime.now(clock));expected="USED";}
            case "PURPOSE" -> token.setProposito(PropositoToken.VERIFICACION_CORREO);
            case "STATE" -> user.setEstadoUsuario(EstadoUsuario.SUSPENDIDO);
            default -> user.setRequiereDefinirContrasenia(false);
        }
        String code="ACTIVATION_"+expected;
        assertThatThrownBy(()->service.activationInfo(raw)).isInstanceOfSatisfying(BootstrapException.class,e->assertThat(e.getCode()).isEqualTo(code));
        verify(users,never()).save(any());verify(tokens,never()).save(any());
    }
    @Test void malformadoNoConsultaCuentaYDtoNoImprimeToken() {
        assertThatThrownBy(()->service.activationInfo("invalido")).isInstanceOf(BootstrapException.class);
        verifyNoInteractions(users,tokens);
        assertThat(new ActivationInfoRequest(raw).toString()).doesNotContain(raw);
    }
}
