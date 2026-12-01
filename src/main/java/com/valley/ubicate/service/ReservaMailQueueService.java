package com.valley.ubicate.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.valley.ubicate.model.EnvioCorreo;
import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EnvioCorreoRepository;
import com.valley.ubicate.repository.ReservaRepository;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ReservaMailQueueService {

    public static final String TIPO = "RESERVA_OPERATIVA";
    public static final String TIPO_CANCELACION = "RESERVA_CANCELACION";
    public static final Duration ESPERA_INICIAL = Duration.ofSeconds(7);
    private static final int MAX_INTENTOS = 3;

    private final EnvioCorreoRepository mails;
    private final ReservaRepository reservas;

    public ReservaMailQueueService(EnvioCorreoRepository mails, ReservaRepository reservas) {
        this.mails = mails;
        this.reservas = reservas;
    }

    public record ReservaMailDispatch(
            Integer envioId,
            Integer reservaId,
            Integer destinatarioId,
            String destinatarioCorreo,
            UUID intentoId,
            String tipo) {
    }

    // Se crea ya vencida tras una espera corta: el worker la toma en su
    // siguiente ciclo y, si el proveedor SMTP rechaza por velocidad, los
    // reintentos (1 min y 5 min) la vuelven a intentar.
    @Transactional
    public void encolarOperativa(Reserva reserva, Usuario destinatario) {
        var tarea = EnvioCorreo.builder()
                .destinatario(destinatario)
                .reserva(reserva)
                .tipo(TIPO)
                .estado("PENDIENTE")
                .procesamientoAsync(true)
                .intentos(0)
                .creadoEn(LocalDateTime.now())
                .proximoIntentoEn(LocalDateTime.now().plus(ESPERA_INICIAL))
                .build();
        mails.save(tarea);
    }

    @Transactional
    public void encolarCancelacion(Reserva reserva, Usuario destinatario) {
        var tarea = EnvioCorreo.builder()
                .destinatario(destinatario)
                .reserva(reserva)
                .tipo(TIPO_CANCELACION)
                .estado("PENDIENTE")
                .procesamientoAsync(true)
                .intentos(0)
                .creadoEn(LocalDateTime.now())
                .proximoIntentoEn(LocalDateTime.now().plus(ESPERA_INICIAL))
                .build();
        mails.save(tarea);
    }

    @Transactional(readOnly = true)
    public List<Integer> candidatos() {
        return mails.findCandidatosReserva(LocalDateTime.now());
    }

    @Transactional
    public Optional<ReservaMailDispatch> preparar(Integer id) {
        var mail = mails.findById(id).orElse(null);
        var now = LocalDateTime.now();
        if (!elegible(mail, now)) {
            return Optional.empty();
        }
        if (mail.getIntentos() >= MAX_INTENTOS) {
            mail.setEstado("FALLIDO");
            mail.setError("RESERVA_VENCIDA");
            limpiarReserva(mail);
            mails.saveAndFlush(mail);
            return Optional.empty();
        }
        var reserva = mails.findReservaId(id).flatMap(reservas::findById).orElse(null);
        boolean cancelacion = TIPO_CANCELACION.equals(mail.getTipo());
        String estadoEsperado = cancelacion ? "CANCELADA" : "CONFIRMADA";
        if (reserva == null || !estadoEsperado.equalsIgnoreCase(reserva.getEstado())) {
            cancelar(mail);
            return Optional.empty();
        }
        var destinatario = mail.getDestinatario();
        var intento = UUID.randomUUID();
        mail.setEstado("ENVIANDO");
        mail.setIntentos(mail.getIntentos() + 1);
        mail.setIntentoId(intento);
        mail.setBloqueadoHasta(now.plusMinutes(5));
        mail.setProximoIntentoEn(null);
        mail.setError(null);
        mails.saveAndFlush(mail);
        return Optional.of(new ReservaMailDispatch(id, reserva.getId(), destinatario.getId(),
                destinatario.getCorreoInstitucional(), intento, mail.getTipo()));
    }

    private boolean elegible(EnvioCorreo mail, LocalDateTime now) {
        if (mail == null || !mail.isProcesamientoAsync()
                || (!TIPO.equals(mail.getTipo()) && !TIPO_CANCELACION.equals(mail.getTipo()))) {
            return false;
        }
        return ("PENDIENTE".equals(mail.getEstado()) && mail.getProximoIntentoEn() != null
                && !mail.getProximoIntentoEn().isAfter(now))
                || ("ENVIANDO".equals(mail.getEstado()) && mail.getBloqueadoHasta() != null
                        && !mail.getBloqueadoHasta().isAfter(now));
    }

    private boolean vigente(EnvioCorreo mail, ReservaMailDispatch dispatch) {
        return mail != null && mail.isProcesamientoAsync()
                && (TIPO.equals(mail.getTipo()) || TIPO_CANCELACION.equals(mail.getTipo()))
                && "ENVIANDO".equals(mail.getEstado())
                && Objects.equals(mail.getIntentoId(), dispatch.intentoId())
                && mail.getReserva() != null && Objects.equals(mail.getReserva().getId(), dispatch.reservaId())
                && mail.getDestinatario() != null
                && Objects.equals(mail.getDestinatario().getId(), dispatch.destinatarioId());
    }

    @Transactional
    public boolean puedeEnviar(ReservaMailDispatch dispatch) {
        var mail = mails.findById(dispatch.envioId()).orElse(null);
        if (!vigente(mail, dispatch)) {
            return false;
        }
        return mail.getBloqueadoHasta() != null && mail.getBloqueadoHasta().isAfter(LocalDateTime.now());
    }

    @Transactional
    public void completar(ReservaMailDispatch dispatch, boolean enviado) {
        var mail = mails.findById(dispatch.envioId()).orElse(null);
        if (!vigente(mail, dispatch)) {
            return;
        }
        var now = LocalDateTime.now();
        limpiarReserva(mail);
        if (enviado) {
            mail.setEstado("ENVIADO");
            mail.setEnviadoEn(now);
            mail.setError(null);
        } else {
            mail.setError("SMTP_ERROR");
            mail.setEstado(mail.getIntentos() >= MAX_INTENTOS ? "FALLIDO" : "PENDIENTE");
            if (mail.getIntentos() < MAX_INTENTOS) {
                mail.setProximoIntentoEn(now.plusMinutes(mail.getIntentos() == 1 ? 1 : 5));
            }
        }
        mails.saveAndFlush(mail);
    }

    @Transactional
    public void cancelarPendientesPorReserva(Integer reservaId) {
        for (EnvioCorreo tarea : mails.findByReservaIdAndTipoAndEstado(reservaId, TIPO, "PENDIENTE")) {
            tarea.setEstado("CANCELADO");
            tarea.setError(null);
            tarea.setProximoIntentoEn(null);
            mails.save(tarea);
        }
    }

    private void limpiarReserva(EnvioCorreo mail) {
        mail.setIntentoId(null);
        mail.setBloqueadoHasta(null);
        mail.setProximoIntentoEn(null);
    }

    private void cancelar(EnvioCorreo mail) {
        mail.setEstado("CANCELADO");
        mail.setError(null);
        limpiarReserva(mail);
        mails.saveAndFlush(mail);
    }
}
