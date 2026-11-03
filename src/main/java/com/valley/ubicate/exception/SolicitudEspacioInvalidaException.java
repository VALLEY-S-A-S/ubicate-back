package com.valley.ubicate.exception;

public class SolicitudEspacioInvalidaException extends RuntimeException {

    private final String campo;

    public SolicitudEspacioInvalidaException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
