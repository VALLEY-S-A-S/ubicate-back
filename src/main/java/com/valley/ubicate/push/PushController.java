package com.valley.ubicate.push;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.valley.ubicate.security.JwtService;

@RestController
@RequestMapping("/api/dispositivos-push")
public class PushController {
    private final JdbcTemplate jdbc;
    private final JwtService jwt;
    @org.springframework.beans.factory.annotation.Value("${app.push.enabled:false}") private boolean enabled;
    public PushController(JdbcTemplate jdbc, JwtService jwt) { this.jdbc=jdbc; this.jwt=jwt; }
    public record Registro(@NotBlank @Size(max=4096) String token) { @Override public String toString() { return "Registro[redacted]"; } }
    @PutMapping("/{instalacionId}")
    @Transactional
    public Map<String,Object> registrar(@PathVariable UUID instalacionId, @Valid @RequestBody Registro registro,
            @RequestHeader("Authorization") String authorization, java.security.Principal principal) {
        if(!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Push deshabilitado");
        jdbc.execute("SELECT pg_advisory_xact_lock(823741902)");
        String token=authorization.substring(7);
        var usuario=jdbc.queryForMap("SELECT id, token_version FROM usuario WHERE correo_institucional=? FOR UPDATE", principal.getName());
        int version=((Number)usuario.get("token_version")).intValue();
        if (!Integer.valueOf(version).equals(jwt.extractTokenVersion(token))) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        // Serialize installation updates, including first registration and concurrent token rotation.
        jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", Object.class, instalacionId.toString());
        jdbc.update("DELETE FROM dispositivo_push WHERE token=? AND instalacion_id<>?", registro.token(), instalacionId);
        UUID vinculo=jdbc.queryForObject("""
            INSERT INTO dispositivo_push(instalacion_id,usuario_id,token,token_version,expira_en,vinculo_id)
            VALUES (?,?,?,?,?,?) ON CONFLICT(instalacion_id) DO UPDATE SET
            vinculo_id=CASE WHEN dispositivo_push.usuario_id=excluded.usuario_id AND dispositivo_push.token_version=excluded.token_version
            AND dispositivo_push.token=excluded.token AND dispositivo_push.activo THEN dispositivo_push.vinculo_id ELSE excluded.vinculo_id END,
            usuario_id=excluded.usuario_id,token=excluded.token,token_version=excluded.token_version,
            expira_en=excluded.expira_en,actualizado_en=now(),activo=true RETURNING vinculo_id
            """, UUID.class, instalacionId,usuario.get("id"),registro.token(),version,
            OffsetDateTime.ofInstant(jwt.extractExpiration(token),ZoneOffset.UTC),UUID.randomUUID());
        return Map.of("vinculoId",vinculo.toString());
    }
    @DeleteMapping("/{instalacionId}") @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void eliminar(@PathVariable UUID instalacionId, java.security.Principal principal) {
        jdbc.execute("SELECT pg_advisory_xact_lock(823741902)");
        jdbc.update("DELETE FROM dispositivo_push WHERE instalacion_id=? AND usuario_id=(SELECT id FROM usuario WHERE correo_institucional=?)",instalacionId,principal.getName());
    }
}
