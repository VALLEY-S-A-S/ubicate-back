package com.valley.ubicate.service;

import com.valley.ubicate.dto.RegisterRequest;
import com.valley.ubicate.exception.BootstrapException;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BootstrapService {
    private final ConfiguracionInicialRepository configuraciones;
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final SedeRepository sedes;
    private final PasswordEncoder encoder;
    private final CorreoInstitucionalValidator correos;
    private final String clave;
    private final String sede;

    public BootstrapService(ConfiguracionInicialRepository configuraciones, UsuarioRepository usuarios,
            RolRepository roles, SedeRepository sedes, PasswordEncoder encoder,
            CorreoInstitucionalValidator correos, @Value("${app.bootstrap-key:}") String clave,
            @Value("${ubicate.sede-default:Palmira}") String sede) {
        this.configuraciones = configuraciones;
        this.usuarios = usuarios;
        this.roles = roles;
        this.sedes = sedes;
        this.encoder = encoder;
        this.correos = correos;
        this.clave = clave;
        this.sede = sede;
    }

    @Transactional(readOnly = true)
    public boolean requiresSetup() {
        var config = configuraciones.findById(ConfiguracionInicial.ID).orElseThrow(this::noDisponible);
        return !config.isCompletada() && !usuarios.existsBy();
    }

    @Transactional
    public void register(RegisterRequest request, String recibida) {
        // Primera lectura bajo bloqueo: no reutilizar un estado previo al lock.
        var config = configuraciones.findParaActualizar().orElseThrow(this::noDisponible);
        if (config.isCompletada() || usuarios.existsBy()) {
            throw new BootstrapException(HttpStatus.CONFLICT, "BOOTSTRAP_CLOSED",
                    "La configuración inicial ya fue completada.");
        }
        if (clave == null || clave.isBlank()) throw noDisponible();
        if (recibida == null || !MessageDigest.isEqual(hash(clave), hash(recibida))) {
            throw new BootstrapException(HttpStatus.FORBIDDEN, "BOOTSTRAP_INVALID_KEY",
                    "Clave de instalación inválida.");
        }
        String nombre = request.getNombre() == null ? "" : request.getNombre().trim();
        String correo = request.getCorreoInstitucional() == null ? "" : request.getCorreoInstitucional().trim().toLowerCase(Locale.ROOT);
        if (nombre.isBlank() || nombre.length() > 150 || correo.length() > 150)
            throw new IllegalArgumentException("Nombre y correo son obligatorios y deben tener máximo 150 caracteres.");
        correos.validar(correo);
        String password = request.getContrasenia();
        if (password == null || password.length() < 8
                || !password.chars().anyMatch(Character::isUpperCase)
                || !password.chars().anyMatch(Character::isDigit))
            throw new IllegalArgumentException("La contraseña debe tener mínimo 8 caracteres, una mayúscula y un número.");
        var rol = roles.findByNombre("ADMIN").orElseThrow(this::noDisponible);
        var sedeAdmin = sedes.findByNombre(sede).orElseThrow(this::noDisponible);
        usuarios.saveAndFlush(Usuario.builder().nombre(nombre).correoInstitucional(correo)
                .contraseniaHash(encoder.encode(password)).rol(rol).sede(sedeAdmin)
                .estadoUsuario(EstadoUsuario.VERIFICADO).requiereDefinirContrasenia(false)
                .tokenVersion(0).notificacionesActivas(true).build());
        // El trigger V13 cierra la configuración en esta misma transacción.
    }

    private BootstrapException noDisponible() {
        return new BootstrapException(HttpStatus.SERVICE_UNAVAILABLE, "BOOTSTRAP_NOT_CONFIGURED",
                "La configuración inicial no está disponible.");
    }
    private static byte[] hash(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
