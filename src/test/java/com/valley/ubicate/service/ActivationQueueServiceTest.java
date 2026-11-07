package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

class ActivationQueueServiceTest {
    UsuarioRepository users = mock(UsuarioRepository.class);
    EnvioCorreoRepository mails = mock(EnvioCorreoRepository.class);
    AccountService accounts = mock(AccountService.class);
    Clock clock = Clock.fixed(Instant.parse("2026-11-06T12:00:00Z"), ZoneOffset.UTC);
    ActivationQueueService service = new ActivationQueueService(users, mails, accounts, clock);
    Usuario user;
    EnvioCorreo mail;
    @BeforeEach void fixture() {
        user = Usuario.builder().id(1).nombre("Prueba").correoInstitucional("test@correounivalle.edu.co")
                .estadoUsuario(EstadoUsuario.CREADO).requiereDefinirContrasenia(true).build();
        mail = EnvioCorreo.builder().id(2).destinatario(user).tipo("ACTIVACION").procesamientoAsync(true)
                .estado("PENDIENTE").proximoIntentoEn(LocalDateTime.now(clock)).build();
        when(mails.findDestinatario(2)).thenReturn(Optional.of(1));
        when(users.findParaCola(1)).thenReturn(Optional.of(user));
        when(users.findParaActualizar(1)).thenReturn(Optional.of(user));
        when(mails.findById(2)).thenReturn(Optional.of(mail));
        when(accounts.emitirToken(user, PropositoToken.ACTIVACION_CUENTA)).thenReturn("raw-secreto");
        when(accounts.activationLink("raw-secreto")).thenReturn("https://web/#/activar-cuenta?token=raw-secreto");
    }
    @Test void reservaEIncluyeSecretoSoloEnMemoria() {
        var dispatch = service.preparar(2).orElseThrow();
        assertThat(mail.getEstado()).isEqualTo("ENVIANDO");
        assertThat(mail.getIntentos()).isEqualTo(1);
        assertThat(mail.getBloqueadoHasta()).isEqualTo(LocalDateTime.now(clock).plusMinutes(5));
        assertThat(dispatch.intentoId()).isEqualTo(mail.getIntentoId());
        assertThat(dispatch.toString()).doesNotContain("raw-secreto", "test@", "https://");
    }
    @Test void usuarioBloqueadoNoEmiteTokenNiModificaTarea() {
        when(users.findParaCola(1)).thenReturn(Optional.empty());
        assertThat(service.preparar(2)).isEmpty();
        verifyNoInteractions(accounts); verify(mails, never()).saveAndFlush(any());
    }
    @Test void legadoNoSeProcesa() {
        mail.setProcesamientoAsync(false);
        assertThat(service.preparar(2)).isEmpty(); verifyNoInteractions(accounts);
    }
    @Test void reservaVigenteNoSeRecupera() {
        service.preparar(2);
        clearInvocations(accounts);
        assertThat(service.preparar(2)).isEmpty(); verifyNoInteractions(accounts);
    }
    @Test void fallosProgramanUnMinutoYCincoMinutos() {
        var d = service.preparar(2).orElseThrow(); service.completar(d, false);
        assertThat(mail.getProximoIntentoEn()).isEqualTo(LocalDateTime.now(clock).plusMinutes(1));
        assertThat(mail.getIntentoId()).isNull(); assertThat(mail.getEstado()).isEqualTo("PENDIENTE");
        mail.setProximoIntentoEn(LocalDateTime.now(clock));
        var segundo = service.preparar(2).orElseThrow(); service.completar(segundo, false);
        assertThat(mail.getProximoIntentoEn()).isEqualTo(LocalDateTime.now(clock).plusMinutes(5));
        mail.setProximoIntentoEn(LocalDateTime.now(clock));
        var tercero = service.preparar(2).orElseThrow(); service.completar(tercero, false);
        assertThat(mail.getEstado()).isEqualTo("FALLIDO"); assertThat(mail.getProximoIntentoEn()).isNull();
    }
    @Test void tercerIntentoAbandonadoNoEmiteCuartoToken() {
        mail.setEstado("ENVIANDO"); mail.setIntentos(3); mail.setIntentoId(UUID.randomUUID());
        mail.setBloqueadoHasta(LocalDateTime.now(clock));
        assertThat(service.preparar(2)).isEmpty();
        assertThat(mail.getEstado()).isEqualTo("FALLIDO"); assertThat(mail.getError()).isEqualTo("RESERVA_VENCIDA");
        verifyNoInteractions(accounts);
    }
    @Test void resultadoAntiguoNoSobrescribeReservaNueva() {
        var old = service.preparar(2).orElseThrow();
        var next = UUID.randomUUID(); mail.setIntentoId(next);
        service.completar(old, true);
        assertThat(mail.getEstado()).isEqualTo("ENVIANDO"); assertThat(mail.getIntentoId()).isEqualTo(next);
        assertThat(service.puedeEnviar(old)).isFalse();
    }
    @Test void activadoAntesDeEnviarCancelaSinRestaurarPorRespuestaTardia() {
        var d = service.preparar(2).orElseThrow(); user.setEstadoUsuario(EstadoUsuario.VERIFICADO);
        assertThat(service.puedeEnviar(d)).isFalse();
        assertThat(mail.getEstado()).isEqualTo("CANCELADO");
        service.completar(d, true);
        assertThat(mail.getEstado()).isEqualTo("CANCELADO"); assertThat(mail.getEnviadoEn()).isNull();
    }
}
