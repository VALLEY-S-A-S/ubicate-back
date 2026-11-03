package com.valley.ubicate.exception;

public class SolicitudReservaInvalidaException extends RuntimeException {

    private final String campo;

    public SolicitudReservaInvalidaException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
