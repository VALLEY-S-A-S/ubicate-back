package com.valley.ubicate.service;

import java.util.UUID;

/** Contenido efímero de un intento. No registrar ni serializar el enlace. */
public final class ActivationDispatch {
    private final Integer envioId;
    private final Integer usuarioId;
    private final UUID intentoId;
    private final String correo;
    private final String nombre;
    private final String enlace;

    ActivationDispatch(Integer envioId, Integer usuarioId, UUID intentoId, String correo, String nombre, String enlace) {
        this.envioId = envioId; this.usuarioId = usuarioId; this.intentoId = intentoId;
        this.correo = correo; this.nombre = nombre; this.enlace = enlace;
    }
    public Integer envioId() { return envioId; }
    public Integer usuarioId() { return usuarioId; }
    public UUID intentoId() { return intentoId; }
    public String correo() { return correo; }
    public String nombre() { return nombre; }
    public String enlace() { return enlace; }
    @Override public String toString() { return "ActivationDispatch[envioId=" + envioId + "]"; }
}
