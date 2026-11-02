package com.valley.ubicate.exception;

public class SolicitudBloqueInvalidaException extends RuntimeException {

    private final String campo;

    public SolicitudBloqueInvalidaException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
