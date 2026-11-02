package com.valley.ubicate.exception;

public class EspacioDuplicadoException extends RuntimeException {

    public EspacioDuplicadoException() {
        super("Ya existe un espacio con ese código en esta sede");
    }
}
