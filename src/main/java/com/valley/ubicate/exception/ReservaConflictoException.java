package com.valley.ubicate.exception;

public class ReservaConflictoException extends RuntimeException {

    private final String campo;

    public ReservaConflictoException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
