package com.valley.ubicate.exception;

public class AdminSinSedeException extends RuntimeException {

    public AdminSinSedeException() {
        super("El administrador no tiene una sede asignada");
    }
}
