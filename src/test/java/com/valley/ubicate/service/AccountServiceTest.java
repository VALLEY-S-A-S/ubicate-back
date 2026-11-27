package com.valley.ubicate.service;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.valley.ubicate.dto.ActivateRequest;
import com.valley.ubicate.exception.BootstrapException;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
class AccountServiceTest {
    UsuarioRepository users=mock(UsuarioRepository.class);
    TokenVerificacionRepository tokens=mock(TokenVerificacionRepository.class);
    EnvioCorreoRepository mails=mock(EnvioCorreoRepository.class);
    ImportacionUsuarioFilaRepository filas=mock(ImportacionUsuarioFilaRepository.class);
    Clock clock=Clock.fixed(Instant.parse("2026-11-06T12:00:00Z"),ZoneOffset.UTC);
    AccountService service=new AccountService(users,tokens,mails,filas,new BCryptPasswordEncoder(),new CorreoInstitucionalValidator(),clock,"http://localhost:5173/");
    String raw="ab".repeat(32);
    Usuario user;
    TokenVerificacion token;
    @BeforeEach void preparar() {
        user=Usuario.builder().id(1).estadoUsuario(EstadoUsuario.CREADO).requiereDefinirContrasenia(true).tokenVersion(0).rol(Rol.builder().nombre("ESTUDIANTE").build()).build();
        token=TokenVerificacion.builder().usuario(user).proposito(PropositoToken.ACTIVACION_CUENTA).tokenHash(AccountService.hash(raw)).expiraEn(LocalDateTime.now(clock).plusHours(24)).build();
        when(tokens.findPropietario(AccountService.hash(raw))).thenReturn(Optional.of(1));
        when(users.findParaActualizar(1)).thenReturn(Optional.of(user));
        when(tokens.findByTokenHash(AccountService.hash(raw))).thenReturn(Optional.of(token));
        when(tokens.findByUsuarioIdAndUsadoEnIsNull(1)).thenReturn(List.of(token));
    }
    ActivateRequest request(){return ActivateRequest.builder().token(raw).contrasenia("Password1").build();}
    void error(String code) {
        assertThatThrownBy(()->service.activate(request())).isInstanceOfSatisfying(BootstrapException.class,e->assertThat(e.getCode()).isEqualTo(code));
        verify(users,never()).save(any());
    }
    @Test void activaConsumeYCancelaSoloTareasAsyncDeAutenticacion() {
        var job=EnvioCorreo.builder().estado("ENVIANDO").procesamientoAsync(true).intentoId(UUID.randomUUID()).bloqueadoHasta(LocalDateTime.now(clock)).build();
        var historic=EnvioCorreo.builder().estado("PENDIENTE").procesamientoAsync(false).build();
        when(mails.findByDestinatarioIdAndTipoIn(eq(1),any())).thenReturn(List.of(job,historic));
        assertThat(service.activate(request()).get("rol")).isEqualTo("ESTUDIANTE");
        assertThat(token.getUsadoEn()).isEqualTo(LocalDateTime.now(clock));
        assertThat(user.getTokenVersion()).isEqualTo(1);
        assertThat(job.getEstado()).isEqualTo("CANCELADO");assertThat(job.getIntentoId()).isNull();
        assertThat(historic.getEstado()).isEqualTo("PENDIENTE");
    }
    @Test void vencimientoExactoEsExpirado(){token.setExpiraEn(LocalDateTime.now(clock));error("ACTIVATION_EXPIRED");}
    @Test void usado(){token.setUsadoEn(LocalDateTime.now(clock));error("ACTIVATION_USED");}
    @Test void propositoIncorrecto(){token.setProposito(PropositoToken.VERIFICACION_CORREO);error("ACTIVATION_INVALID");}
    @Test void suspendido(){user.setEstadoUsuario(EstadoUsuario.SUSPENDIDO);error("ACTIVATION_INVALID");}
    @Test void contraseniaDebilNoConsume(){var r=request();r.setContrasenia("debil");assertThatIllegalArgumentException().isThrownBy(()->service.activate(r));assertThat(token.getUsadoEn()).isNull();}
    @Test void tokenMalformado(){var r=request();r.setToken("invalido");assertThatThrownBy(()->service.activate(r)).isInstanceOf(BootstrapException.class);verify(users,never()).save(any());}
    @Test void cooldownNoConsumeNiEncola(){when(users.findIdPorCorreo(any())).thenReturn(Optional.of(1));when(mails.findByDestinatarioIdAndTipoIn(eq(1),any())).thenReturn(List.of(EnvioCorreo.builder().creadoEn(LocalDateTime.now(clock).minusSeconds(29)).estado("ENVIADO").build()));assertThat(service.prepareResend(" a@correounivalle.edu.co ")).isNull();verify(mails,never()).saveAndFlush(any());assertThat(token.getUsadoEn()).isNull();}
    @Test void logoutAjenoNoConsultaNiModifica(){assertThatThrownBy(()->service.logout("a@correounivalle.edu.co","b@correounivalle.edu.co")).isInstanceOf(BootstrapException.class);verify(users,never()).save(any());}

    @Test void cambioDeContraseniaActualizaHashEInvalidaTokens() {
        var encoder = new BCryptPasswordEncoder();
        var usuario = Usuario.builder().id(2).nombre("Ana")
                .correoInstitucional("ana@correounivalle.edu.co")
                .contraseniaHash(encoder.encode("Actual1"))
                .tokenVersion(3).build();
        when(users.findIdPorCorreo("ana@correounivalle.edu.co")).thenReturn(Optional.of(2));
        when(users.findParaActualizar(2)).thenReturn(Optional.of(usuario));

        var cambio = service.changePassword("ana@correounivalle.edu.co", "Actual1", "NuevaPassword1");

        assertThat(cambio.correo()).isEqualTo("ana@correounivalle.edu.co");
        assertThat(encoder.matches("NuevaPassword1", usuario.getContraseniaHash())).isTrue();
        assertThat(usuario.getTokenVersion()).isEqualTo(4);
        verify(users).save(usuario);
    }

    @Test void cambioDeContraseniaConActualIncorrectaNoGuarda() {
        var encoder = new BCryptPasswordEncoder();
        var usuario = Usuario.builder().id(2).nombre("Ana")
                .correoInstitucional("ana@correounivalle.edu.co")
                .contraseniaHash(encoder.encode("Actual1"))
                .tokenVersion(3).build();
        when(users.findIdPorCorreo("ana@correounivalle.edu.co")).thenReturn(Optional.of(2));
        when(users.findParaActualizar(2)).thenReturn(Optional.of(usuario));

        assertThatThrownBy(() -> service.changePassword(
                "ana@correounivalle.edu.co", "Incorrecta1", "NuevaPassword1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("actual no es correcta");
        verify(users, never()).save(any());
    }

    @Test void cambioDeContraseniaRechazaLaMismaContrasenia() {
        var encoder = new BCryptPasswordEncoder();
        var usuario = Usuario.builder().id(2).nombre("Ana")
                .correoInstitucional("ana@correounivalle.edu.co")
                .contraseniaHash(encoder.encode("Actual12"))
                .tokenVersion(3).build();
        when(users.findIdPorCorreo("ana@correounivalle.edu.co")).thenReturn(Optional.of(2));
        when(users.findParaActualizar(2)).thenReturn(Optional.of(usuario));

        assertThatThrownBy(() -> service.changePassword(
                "ana@correounivalle.edu.co", "Actual12", "Actual12"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("diferente");
        verify(users, never()).save(any());
    }

    @Test void cambioDeContraseniaDebilNoGuarda() {
        var encoder = new BCryptPasswordEncoder();
        var usuario = Usuario.builder().id(2).nombre("Ana")
                .correoInstitucional("ana@correounivalle.edu.co")
                .contraseniaHash(encoder.encode("Actual1"))
                .tokenVersion(3).build();
        when(users.findIdPorCorreo("ana@correounivalle.edu.co")).thenReturn(Optional.of(2));
        when(users.findParaActualizar(2)).thenReturn(Optional.of(usuario));

        assertThatThrownBy(() -> service.changePassword(
                "ana@correounivalle.edu.co", "Actual1", "debil"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(users, never()).save(any());
    }
}
