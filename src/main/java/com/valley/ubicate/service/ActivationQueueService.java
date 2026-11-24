package com.valley.ubicate.service;

import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActivationQueueService {
    private final UsuarioRepository users;
    private final EnvioCorreoRepository mails;
    private final AccountService accounts;
    private final Clock clock;

    public ActivationQueueService(UsuarioRepository users, EnvioCorreoRepository mails, AccountService accounts, Clock clock) {
        this.users = users; this.mails = mails; this.accounts = accounts; this.clock = clock;
    }
    @Transactional(readOnly = true)
    public List<Integer> candidatos() { return mails.findCandidatos(LocalDateTime.now(clock)); }

    @Transactional
    public Optional<ActivationDispatch> preparar(Integer id) {
        // Leer solo el propietario antes del lock evita entidades con estado previo a la espera.
        var user = mails.findDestinatario(id).flatMap(users::findParaCola).orElse(null);
        if (user == null) return Optional.empty();
        var mail = mails.findById(id).orElse(null);
        var now = LocalDateTime.now(clock);
        if (!elegible(mail, now)) return Optional.empty();
        if (!compatible(user)) {
            cancelar(mail); return Optional.empty();
        }
        if (mail.getIntentos() >= 3) {
            mail.setEstado("FALLIDO"); mail.setError("RESERVA_VENCIDA"); limpiarReserva(mail);
            mails.saveAndFlush(mail); return Optional.empty();
        }
        // Todos los escritores de tareas activas toman primero este mismo lock de usuario.
        // Emitir/consumir tokens antes de mutar correo mantiene el orden de B3.
        String raw = accounts.emitirToken(user, PropositoToken.ACTIVACION_CUENTA);
        var intento = UUID.randomUUID();
        mail.setEstado("ENVIANDO"); mail.setIntentos(mail.getIntentos() + 1);
        mail.setIntentoId(intento); mail.setBloqueadoHasta(now.plusMinutes(5));
        mail.setProximoIntentoEn(null); mail.setError(null);
        mails.saveAndFlush(mail);
        return Optional.of(new ActivationDispatch(id, user.getId(), intento, user.getCorreoInstitucional(),
                user.getNombre(), accounts.activationLink(raw)));
    }
    private boolean elegible(EnvioCorreo mail, LocalDateTime now) {
        if (mail == null || !mail.isProcesamientoAsync() || !"ACTIVACION".equals(mail.getTipo())) return false;
        return ("PENDIENTE".equals(mail.getEstado()) && mail.getProximoIntentoEn() != null && !mail.getProximoIntentoEn().isAfter(now))
                || ("ENVIANDO".equals(mail.getEstado()) && mail.getBloqueadoHasta() != null && !mail.getBloqueadoHasta().isAfter(now));
    }
    private boolean compatible(Usuario user) {
        return user.getEstadoUsuario() == EstadoUsuario.CREADO && user.isRequiereDefinirContrasenia();
    }
    private boolean vigente(EnvioCorreo mail, ActivationDispatch dispatch) {
        return mail != null && mail.isProcesamientoAsync() && "ACTIVACION".equals(mail.getTipo())
                && "ENVIANDO".equals(mail.getEstado()) && Objects.equals(mail.getIntentoId(), dispatch.intentoId())
                && Objects.equals(mail.getDestinatario().getId(), dispatch.usuarioId());
    }
    @Transactional
    public boolean puedeEnviar(ActivationDispatch dispatch) {
        var user = users.findParaActualizar(dispatch.usuarioId()).orElse(null);
        var mail = user == null ? null : mails.findById(dispatch.envioId()).orElse(null);
        if (!vigente(mail, dispatch)) return false;
        if (!compatible(user)) { cancelar(mail); return false; }
        return mail.getBloqueadoHasta() != null && mail.getBloqueadoHasta().isAfter(LocalDateTime.now(clock));
    }
    @Transactional
    public void completar(ActivationDispatch dispatch, boolean enviado) {
        var user = users.findParaActualizar(dispatch.usuarioId()).orElse(null);
        var mail = user == null ? null : mails.findById(dispatch.envioId()).orElse(null);
        // Fencing: ni un intento recuperado ni una cancelación aceptan respuestas antiguas.
        if (!vigente(mail, dispatch)) return;
        if (!compatible(user)) { cancelar(mail); return; }
        var now = LocalDateTime.now(clock);
        limpiarReserva(mail);
        if (enviado) {
            mail.setEstado("ENVIADO"); mail.setEnviadoEn(now); mail.setError(null);
        } else {
            mail.setError("SMTP_ERROR");
            mail.setEstado(mail.getIntentos() >= 3 ? "FALLIDO" : "PENDIENTE");
            if (mail.getIntentos() < 3) mail.setProximoIntentoEn(now.plusMinutes(mail.getIntentos() == 1 ? 1 : 5));
        }
        mails.saveAndFlush(mail);
    }
    private void limpiarReserva(EnvioCorreo mail) {
        mail.setIntentoId(null); mail.setBloqueadoHasta(null); mail.setProximoIntentoEn(null);
    }
    private void cancelar(EnvioCorreo mail) {
        mail.setEstado("CANCELADO"); mail.setError(null); limpiarReserva(mail); mails.saveAndFlush(mail);
    }
}
