package com.valley.ubicate.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

//@esteban moreno
//manejador global de excepciones, convierte las excepciones de negocio en
//respuestas http para que los controladores no tengan que hacerlo
@RestControllerAdvice
public class GlobalExceptionHandler {

    //@esteban moreno
    //credenciales incorrectas o cuenta deshabilitada, devuelve 401 con un
    //mensaje generico para no revelar si el correo existe o el estado
    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(InvalidCredentialsException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", e.getMessage()));
    }

}
