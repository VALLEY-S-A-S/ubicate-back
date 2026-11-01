package com.valley.ubicate.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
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

    //@esteban
    //el correo tiene formato valido pero es de otro dominio, devuelve 400 con
    //el mensaje de la regla institucional
    @ExceptionHandler(CorreoInstitucionalInvalidoException.class)
    public ResponseEntity<Map<String, String>> handleCorreoInstitucionalInvalido(CorreoInstitucionalInvalidoException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", e.getMessage()));
    }

    //@esteban moreno
    //recurso inexistente o listado sin datos, devuelve 404 con el mensaje
    //que envia el service para informar al cliente movil
    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<Map<String, String>> handleRecursoNoEncontrado(RecursoNoEncontradoException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("message", e.getMessage()));
    }

    //@esteban
    //errores de las anotaciones @Email/@NotBlank de los dto, responde con el
    //mismo formato {message} para que el cliente reciba un mensaje claro
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationErrors(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("Datos de entrada invalidos");

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", message));
    }

    @ExceptionHandler(CuentaNoVerificadaException.class)
    public ResponseEntity<Map<String, Object>> handleCuentaNoVerificada(CuentaNoVerificadaException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(e.getBody());
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleResponseStatus(org.springframework.web.server.ResponseStatusException e) {
        String message = e.getReason() != null ? e.getReason() : "Error";
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", message));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(org.springframework.dao.DataIntegrityViolationException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", "Conflicto de datos"));
    }

}
