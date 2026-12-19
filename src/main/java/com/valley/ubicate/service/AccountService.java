package com.valley.ubicate.service;

import com.valley.ubicate.dto.ActivateRequest;
import com.valley.ubicate.exception.BootstrapException;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {
    private final UsuarioRepository users;
    private final TokenVerificacionRepository tokens;
    private final EnvioCorreoRepository mails;
    private final ImportacionUsuarioFilaRepository filas;
    private final PasswordEncoder encoder;
    private final CorreoInstitucionalValidator validator;
    private final Clock clock;
    private final String frontend;
    private static final List<String> TIPOS = List.of("ACTIVACION", "VERIFICACION");
    public AccountService(UsuarioRepository users, TokenVerificacionRepository tokens,
            EnvioCorreoRepository mails, ImportacionUsuarioFilaRepository filas,
            PasswordEncoder encoder, CorreoInstitucionalValidator validator, Clock clock,
            @Value("${app.frontend-url:http://localhost:5173}") String frontend) {
        this.users=users; this.tokens=tokens; this.mails=mails; this.filas=filas;
        this.encoder=encoder; this.validator=validator; this.clock=clock; this.frontend=frontend;
    }
    public static String normalizar(String correo) {
        return correo == null ? "" : correo.trim().toLowerCase(Locale.ROOT);
    }
    static String hash(String token) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 no disponible", e); }
    }
    private Usuario owner(String token) {
        if (token == null || !token.matches("[0-9a-f]{64}")) return null;
        return tokens.findPropietario(hash(token)).flatMap(users::findParaActualizar).orElse(null);
    }
    private String validar(TokenVerificacion t, Usuario u, PropositoToken purpose) {
        if (t == null || !Objects.equals(t.getUsuario().getId(), u.getId())) return "INVALID";
        if (t.getUsadoEn()!=null) return "USED";
        if (!t.getExpiraEn().isAfter(LocalDateTime.now(clock))) return "EXPIRED";
        if (t.getProposito()!=purpose || u.getEstadoUsuario()!=EstadoUsuario.CREADO || !u.isActivo()
                || u.isRequiereDefinirContrasenia() != (purpose==PropositoToken.ACTIVACION_CUENTA)) return "INVALID";
        return "OK";
    }
    private void consumir(Usuario u) {
        for (var t: tokens.findByUsuarioIdAndUsadoEnIsNull(u.getId())) {
            t.setUsadoEn(LocalDateTime.now(clock)); tokens.save(t);
        }
    }
    private void habilitar(Usuario u) {
        u.setEstadoUsuario(EstadoUsuario.VERIFICADO); u.setRequiereDefinirContrasenia(false);
        u.setTokenVersion(u.getTokenVersion()+1); users.save(u); consumir(u);
        for (var m: mails.findByDestinatarioIdAndTipoIn(u.getId(), TIPOS)) {
            if (m.isProcesamientoAsync() && Set.of("PENDIENTE","ENVIANDO").contains(m.getEstado())) {
                m.setEstado("CANCELADO"); m.setBloqueadoHasta(null); m.setIntentoId(null);
                m.setProximoIntentoEn(null); mails.save(m);
            }
        }
    }
    @Transactional
    public Map<String,String> activate(ActivateRequest request) {
        PasswordPolicy.validar(request.getContrasenia());
        var u=cuentaParaActivar(request.getToken());
        u.setContraseniaHash(encoder.encode(request.getContrasenia())); habilitar(u);
        return Map.of("message","Cuenta activada correctamente. Ya puedes iniciar sesión.","rol",u.getRol().getNombre());
    }
    private Usuario cuentaParaActivar(String raw) {
        var u=owner(raw);
        var t=u==null ? null : tokens.findByTokenHash(hash(raw)).orElse(null);
        String result=u==null ? "INVALID" : validar(t,u,PropositoToken.ACTIVACION_CUENTA);
        if (!result.equals("OK")) throw new BootstrapException(HttpStatus.BAD_REQUEST,"ACTIVATION_"+result,"Enlace de activación inválido, vencido o utilizado.");
        return u;
    }
    @Transactional
    public com.valley.ubicate.dto.ActivationInfoResponse activationInfo(String raw) {
        // Comparte la validación y bloqueo de activación, sin consumir ni modificar la cuenta.
        var user=cuentaParaActivar(raw);
        return new com.valley.ubicate.dto.ActivationInfoResponse(user.getCorreoInstitucional());
    }
    @Transactional
    public String verify(String raw) {
        var u=owner(raw);
        if (u==null) return "INVALID";
        var t=tokens.findByTokenHash(hash(raw)).orElse(null);
        String result=validar(t,u,PropositoToken.VERIFICACION_CORREO);
        if (result.equals("OK")) habilitar(u);
        return result;
    }
    // El token en claro solo vive en memoria; nunca representarlo en logs.
    public static final class LegacyDispatch {
        private final Usuario usuario; private final String token; private final Integer envioId;
        LegacyDispatch(Usuario usuario,String token,Integer envioId) { this.usuario=usuario; this.token=token; this.envioId=envioId; }
        public Usuario usuario(){return usuario;} public String token(){return token;} public Integer envioId(){return envioId;}
    }
    @Transactional
    public LegacyDispatch prepareResend(String correo) {
        correo=normalizar(correo); validator.validar(correo);
        var u=users.findIdPorCorreo(correo).flatMap(users::findParaActualizar).orElse(null);
        if (u==null || u.getEstadoUsuario()!=EstadoUsuario.CREADO || !u.isActivo()) return null;
        var now=LocalDateTime.now(clock);
        var anteriores=mails.findByDestinatarioIdAndTipoIn(u.getId(),TIPOS);
        if (anteriores.stream().anyMatch(m -> m.getCreadoEn().plusSeconds(30).isAfter(now)
                || (m.isProcesamientoAsync() && Set.of("PENDIENTE","ENVIANDO").contains(m.getEstado())))) return null;
        consumir(u);
        boolean nuevo=u.isRequiereDefinirContrasenia();
        var m=EnvioCorreo.builder().destinatario(u).tipo(nuevo?"ACTIVACION":"VERIFICACION")
                .estado("PENDIENTE").procesamientoAsync(nuevo).creadoEn(now)
                .proximoIntentoEn(nuevo?now:null).importacionFila(filas.findFirstByUsuarioIdOrderByIdDesc(u.getId()).orElse(null)).build();
        mails.saveAndFlush(m);
        if (nuevo) return null;
        return new LegacyDispatch(u, emitirToken(u,PropositoToken.VERIFICACION_CORREO),m.getId());
    }
    // Contrato para B5: el llamador debe mantener el bloqueo de usuario.
    String emitirToken(Usuario u, PropositoToken purpose) {
        if (u.getEstadoUsuario()!=EstadoUsuario.CREADO || u.isRequiereDefinirContrasenia()!=(purpose==PropositoToken.ACTIVACION_CUENTA))
            throw new IllegalArgumentException("Cuenta incompatible con el propósito del enlace");
        consumir(u);
        byte[] bytes=new byte[32]; new SecureRandom().nextBytes(bytes);
        String raw=HexFormat.of().formatHex(bytes);
        tokens.save(TokenVerificacion.builder().usuario(u).tokenHash(hash(raw)).proposito(purpose)
                .creadoEn(LocalDateTime.now(clock)).expiraEn(LocalDateTime.now(clock).plusHours(24)).build());
        return raw;
    }
    public String activationLink(String raw) { return frontend.replaceAll("/+$", "")+"/#/activar-cuenta?token="+java.net.URLEncoder.encode(raw,StandardCharsets.UTF_8); }

    public record PasswordResetDispatch(Usuario usuario, String token) {}

    //@juan david - prepara un enlace de recuperacion sin revelar si la cuenta existe.
    @Transactional
    public PasswordResetDispatch preparePasswordReset(String correo) {
        correo = normalizar(correo);
        if (correo.isBlank()) return null;
        try {
            validator.validar(correo);
        } catch (RuntimeException e) {
            return null;
        }
        var u = users.findIdPorCorreo(correo).flatMap(users::findParaActualizar).orElse(null);
        if (u == null || u.getEstadoUsuario() != EstadoUsuario.VERIFICADO || !u.isActivo()) return null;

        var now = LocalDateTime.now(clock);
        var anterior = tokens.findFirstByUsuarioIdAndPropositoAndUsadoEnIsNullOrderByCreadoEnDesc(
                u.getId(), PropositoToken.RECUPERACION_CONTRASENA);
        if (anterior.isPresent() && anterior.get().getCreadoEn().plusSeconds(60).isAfter(now)) {
            return null;
        }

        consumirProposito(u, PropositoToken.RECUPERACION_CONTRASENA);
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String raw = HexFormat.of().formatHex(bytes);
        tokens.save(TokenVerificacion.builder()
                .usuario(u)
                .tokenHash(hash(raw))
                .proposito(PropositoToken.RECUPERACION_CONTRASENA)
                .creadoEn(now)
                .expiraEn(now.plusMinutes(30))
                .build());
        return new PasswordResetDispatch(u, raw);
    }

    //@juan david - consume el token de recuperacion y cierra las sesiones anteriores.
    @Transactional
    public CambioContrasenia resetPassword(String raw, String nueva) {
        var u = owner(raw);
        var t = u == null ? null : tokens.findByTokenHash(hash(raw)).orElse(null);
        var now = LocalDateTime.now(clock);
        if (t == null || t.getProposito() != PropositoToken.RECUPERACION_CONTRASENA
                || t.getUsadoEn() != null || !t.getExpiraEn().isAfter(now)
                || u.getEstadoUsuario() != EstadoUsuario.VERIFICADO) {
            throw new BootstrapException(HttpStatus.BAD_REQUEST, "RESET_INVALID",
                    "El enlace de recuperacion es invalido, vencio o ya fue utilizado.");
        }
        PasswordPolicy.validar(nueva);
        if (encoder.matches(nueva, u.getContraseniaHash())) {
            throw new IllegalArgumentException("La nueva contraseña debe ser diferente a la actual.");
        }
        u.setContraseniaHash(encoder.encode(nueva));
        u.setTokenVersion(u.getTokenVersion() + 1);
        users.save(u);
        t.setUsadoEn(now);
        tokens.save(t);
        consumirProposito(u, PropositoToken.RECUPERACION_CONTRASENA);
        return new CambioContrasenia(u.getNombre(), u.getCorreoInstitucional(), now);
    }

    private void consumirProposito(Usuario u, PropositoToken proposito) {
        var now = LocalDateTime.now(clock);
        for (var t : tokens.findByUsuarioIdAndUsadoEnIsNull(u.getId())) {
            if (t.getProposito() == proposito) {
                t.setUsadoEn(now);
                tokens.save(t);
            }
        }
    }

    @Transactional
    public void logout(String actor,String correo) {
        if (!normalizar(actor).equals(normalizar(correo)))
            throw new BootstrapException(HttpStatus.FORBIDDEN,"LOGOUT_ACCOUNT_MISMATCH","No puedes cerrar la sesión de otra cuenta.");
        var u=users.findIdPorCorreo(normalizar(actor)).flatMap(users::findParaActualizar).orElseThrow();
        u.setTokenVersion(u.getTokenVersion()+1); users.save(u);
    }

    @Transactional
    public CambioContrasenia changePassword(String actor, String actual, String nueva) {
        if (actual == null || actual.isBlank()) {
            throw new IllegalArgumentException("La contraseña actual es obligatoria.");
        }
        var u = users.findIdPorCorreo(normalizar(actor))
                .flatMap(users::findParaActualizar)
                .orElseThrow(com.valley.ubicate.exception.InvalidCredentialsException::new);
        if (!encoder.matches(actual, u.getContraseniaHash())) {
            throw new IllegalArgumentException("La contraseña actual no es correcta.");
        }
        PasswordPolicy.validar(nueva);
        if (encoder.matches(nueva, u.getContraseniaHash())) {
            throw new IllegalArgumentException("La nueva contraseña debe ser diferente a la actual.");
        }
        u.setContraseniaHash(encoder.encode(nueva));
        u.setTokenVersion(u.getTokenVersion() + 1);
        users.save(u);
        return new CambioContrasenia(u.getNombre(), u.getCorreoInstitucional(), LocalDateTime.now(clock));
    }

    // lady vidal - actualiza la preferencia del usuario para recibir notificaciones por correo no transaccionales
    @Transactional
    public com.valley.ubicate.dto.PreferenciaNotificacionResponse actualizarPreferenciaNotificaciones(
            String actor, Boolean notificacionesActivas) {
        if (notificacionesActivas == null) {
            throw new IllegalArgumentException("La preferencia de notificaciones es obligatoria.");
        }
        var usuario = users.findIdPorCorreo(normalizar(actor))
                .flatMap(users::findParaActualizar)
                .orElseThrow(com.valley.ubicate.exception.InvalidCredentialsException::new);
        usuario.setNotificacionesActivas(notificacionesActivas);
        users.save(usuario);
        return new com.valley.ubicate.dto.PreferenciaNotificacionResponse(usuario.getNotificacionesActivas());
    }

    public record CambioContrasenia(String nombre, String correo, LocalDateTime fecha) {}
}
