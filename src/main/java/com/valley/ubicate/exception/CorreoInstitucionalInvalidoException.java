package com.valley.ubicate.exception;

//@esteban
//excepcion propia que se lanza cuando el correo no pertenece al dominio
//institucional de la universidad, el handler global la convierte en un 400
public class CorreoInstitucionalInvalidoException extends RuntimeException {

    public CorreoInstitucionalInvalidoException() {
        super("El correo debe pertenecer al dominio @correounivalle.edu.co");
    }

}
