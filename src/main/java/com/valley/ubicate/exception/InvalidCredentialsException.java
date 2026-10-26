package com.valley.ubicate.exception;

//@esteban moreno
//excepcion propia que se lanza cuando las credenciales son incorrectas o la
//cuenta esta deshabilitada, el handler global la convierte en un 401
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Correo y/o contraseña incorrectos");
    }

}
