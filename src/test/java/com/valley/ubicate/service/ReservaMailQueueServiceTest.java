package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.valley.ubicate.model.EnvioCorreo;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EnvioCorreoRepository;
import com.valley.ubicate.repository.ReservaRepository;

class ReservaMailQueueServiceTest {

    private EnvioCorreoRepository mails;
    private ReservaRepository reservas;
    private ReservaMailQueueService service;

    private Usuario usuario;
    private Reserva reserva;
    private EnvioCorreo mail;

    @BeforeEach
    void setUp() {
        mails = mock(EnvioCorreoRepository.class);
        reservas = mock(ReservaRepository.class);
        service = new ReservaMailQueueService(mails, reservas);

        usuario = Usuario.builder().id(7).nombre("Admin")
                .correoInstitucional("admin@correounivalle.edu.co").build();
        reserva = Reserva.builder().id(9).estado("CONFIRMADA").build();
        mail = EnvioCorreo.builder()
                .id(2)
                .destinatario(usuario)
                .reserva(reserva)
                .tipo("RESERVA_OPERATIVA")
                .estado("PENDIENTE")
                .procesamientoAsync(true)
                .intentos(0)
                .proximoIntentoEn(LocalDateTime.now().minusMinutes(1))
                .build();

        when(mails.findById(2)).thenReturn(Optional.of(mail));
        when(mails.findReservaId(2)).thenReturn(Optional.of(9));
        when(reservas.findById(9)).thenReturn(Optional.of(reserva));
    }

    @Test
    void encolar_creaTareaPendienteVinculadaAReservaYDestinatario() {
        var antes = LocalDateTime.now();
        service.encolarOperativa(reserva, usuario);

        ArgumentCaptor<EnvioCorreo> captor = ArgumentCaptor.forClass(EnvioCorreo.class);
        verify(mails).save(captor.capture());
        var tarea = captor.getValue();
        assertThat(tarea.getTipo()).isEqualTo("RESERVA_OPERATIVA");
        assertThat(tarea.getEstado()).isEqualTo("PENDIENTE");
        assertThat(tarea.isProcesamientoAsync()).isTrue();
        assertThat(tarea.getIntentos()).isZero();
        assertThat(tarea.getDestinatario()).isSameAs(usuario);
        assertThat(tarea.getReserva()).isSameAs(reserva);
        assertThat(tarea.getProximoIntentoEn())
                .isAfterOrEqualTo(antes.plusSeconds(7))
                .isBeforeOrEqualTo(LocalDateTime.now().plusSeconds(7));
    }

    @Test
    void preparar_tareaSinActivarNoSeToma() {
        mail.setProximoIntentoEn(null);

        assertThat(service.preparar(2)).isEmpty();
        assertThat(mail.getEstado()).isEqualTo("PENDIENTE");
    }

    @Test
    void preparar_marcaEnviandoYDevuelveDispatch() {
        var dispatch = service.preparar(2).orElseThrow();

        assertThat(mail.getEstado()).isEqualTo("ENVIANDO");
        assertThat(mail.getIntentos()).isEqualTo(1);
        assertThat(mail.getIntentoId()).isEqualTo(dispatch.intentoId());
        assertThat(mail.getBloqueadoHasta()).isNotNull();
        assertThat(mail.getProximoIntentoEn()).isNull();
        assertThat(dispatch.envioId()).isEqualTo(2);
        assertThat(dispatch.reservaId()).isEqualTo(9);
        assertThat(dispatch.destinatarioId()).isEqualTo(7);
        assertThat(dispatch.destinatarioCorreo()).isEqualTo("admin@correounivalle.edu.co");
    }

    @Test
    void preparar_tareaNoVencidaNoSeToma() {
        mail.setProximoIntentoEn(LocalDateTime.now().plusMinutes(1));

        assertThat(service.preparar(2)).isEmpty();
        assertThat(mail.getEstado()).isEqualTo("PENDIENTE");
        assertThat(mail.getIntentos()).isZero();
    }

    @Test
    void preparar_tareaDeCancelacionSeAceptaConReservaCancelada() {
        mail.setTipo(ReservaMailQueueService.TIPO_CANCELACION);
        reserva.setEstado("CANCELADA");

        var dispatch = service.preparar(2).orElseThrow();

        assertThat(dispatch.tipo()).isEqualTo(ReservaMailQueueService.TIPO_CANCELACION);
        assertThat(mail.getEstado()).isEqualTo("ENVIANDO");
    }

    @Test
    void preparar_reservaCanceladaCancelaTarea() {
        reserva.setEstado("CANCELADA");

        assertThat(service.preparar(2)).isEmpty();
        assertThat(mail.getEstado()).isEqualTo("CANCELADO");
    }

    @Test
    void preparar_reservaInexistenteCancelaTarea() {
        when(reservas.findById(9)).thenReturn(Optional.empty());

        assertThat(service.preparar(2)).isEmpty();
        assertThat(mail.getEstado()).isEqualTo("CANCELADO");
    }

    @Test
    void preparar_tresIntentosTerminaFallido() {
        mail.setIntentos(3);

        assertThat(service.preparar(2)).isEmpty();
        assertThat(mail.getEstado()).isEqualTo("FALLIDO");
        assertThat(mail.getError()).isEqualTo("RESERVA_VENCIDA");
        assertThat(mail.getIntentoId()).isNull();
    }

    @Test
    void puedeEnviar_requiereTareaVigente() {
        var dispatch = service.preparar(2).orElseThrow();

        assertThat(service.puedeEnviar(dispatch)).isTrue();
    }

    @Test
    void puedeEnviar_resultadoAntiguoNoAplica() {
        var antiguo = service.preparar(2).orElseThrow();
        mail.setIntentoId(UUID.randomUUID());

        assertThat(service.puedeEnviar(antiguo)).isFalse();
    }

    @Test
    void completar_enviadoMarcaEstadoYFecha() {
        var dispatch = service.preparar(2).orElseThrow();

        service.completar(dispatch, true);

        assertThat(mail.getEstado()).isEqualTo("ENVIADO");
        assertThat(mail.getEnviadoEn()).isNotNull();
        assertThat(mail.getError()).isNull();
        assertThat(mail.getIntentoId()).isNull();
        assertThat(mail.getBloqueadoHasta()).isNull();
    }

    @Test
    void completar_falloProgramaReintentoYAgotaIntentos() {
        var primero = service.preparar(2).orElseThrow();
        service.completar(primero, false);
        assertThat(mail.getEstado()).isEqualTo("PENDIENTE");
        assertThat(mail.getProximoIntentoEn()).isAfter(LocalDateTime.now());

        mail.setProximoIntentoEn(LocalDateTime.now().minusMinutes(1));
        var segundo = service.preparar(2).orElseThrow();
        service.completar(segundo, false);
        assertThat(mail.getProximoIntentoEn()).isAfter(LocalDateTime.now());

        mail.setProximoIntentoEn(LocalDateTime.now().minusMinutes(1));
        var tercero = service.preparar(2).orElseThrow();
        service.completar(tercero, false);
        assertThat(mail.getEstado()).isEqualTo("FALLIDO");
        assertThat(mail.getProximoIntentoEn()).isNull();
    }

    @Test
    void completar_resultadoAntiguoNoSobrescribe() {
        var antiguo = service.preparar(2).orElseThrow();
        mail.setIntentoId(UUID.randomUUID());

        service.completar(antiguo, true);

        assertThat(mail.getEstado()).isEqualTo("ENVIANDO");
    }

    @Test
    void cancelarPendientesPorReserva_marcaCancelado() {
        when(mails.findByReservaIdAndTipoAndEstado(9, "RESERVA_OPERATIVA", "PENDIENTE"))
                .thenReturn(List.of(mail));

        service.cancelarPendientesPorReserva(9);

        assertThat(mail.getEstado()).isEqualTo("CANCELADO");
        assertThat(mail.getProximoIntentoEn()).isNull();
        verify(mails).save(mail);
    }
}
