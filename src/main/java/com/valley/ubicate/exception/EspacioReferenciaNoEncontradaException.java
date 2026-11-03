package com.valley.ubicate.exception;

public class EspacioReferenciaNoEncontradaException extends RuntimeException {

    private final String campo;

    public EspacioReferenciaNoEncontradaException(String campo, String mensaje) {
        super(mensaje);
        this.campo = campo;
    }

    public String getCampo() {
        return campo;
    }
}
