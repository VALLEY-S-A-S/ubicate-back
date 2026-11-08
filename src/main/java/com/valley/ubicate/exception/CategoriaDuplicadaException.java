package com.valley.ubicate.exception;

public class CategoriaDuplicadaException extends RuntimeException {
    public CategoriaDuplicadaException() {
        super("Ya existe una categoría con ese nombre.");
    }
}
