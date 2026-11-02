package com.valley.ubicate.exception;

//@esteban moreno
//excepcion de negocio para recursos inexistentes o listados sin datos,
//el handler global la convierte en 404 con el mensaje recibido
public class RecursoNoEncontradoException extends RuntimeException {

    public RecursoNoEncontradoException(String mensaje) {
        super(mensaje);
    }
}
