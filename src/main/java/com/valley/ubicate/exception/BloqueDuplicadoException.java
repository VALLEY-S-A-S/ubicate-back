package com.valley.ubicate.exception;

public class BloqueDuplicadoException extends RuntimeException {

    public BloqueDuplicadoException() {
        super("Ya existe un bloque con ese nombre en esta sede");
    }
}
