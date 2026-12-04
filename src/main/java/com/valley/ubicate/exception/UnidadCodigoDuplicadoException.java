package com.valley.ubicate.exception;

public class UnidadCodigoDuplicadoException extends RuntimeException {

    public UnidadCodigoDuplicadoException() {
        super("Ya existe una unidad con ese código");
    }
}
