package com.valley.ubicate.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.fasterxml.jackson.databind.JsonMappingException;

//@esteban moreno
//manejador global de excepciones, convierte las excepciones de negocio en
//respuestas http para que los controladores no tengan que hacerlo
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(CategoriaDuplicadaException.class)
    public ResponseEntity<Map<String, Object>> handleCategoriaDuplicada(CategoriaDuplicadaException e) {
        return errorResponse(HttpStatus.CONFLICT, Map.of("nombre", e.getMessage()), e.getMessage());
    }
    @ExceptionHandler(ElementoInactivoException.class)
    public ResponseEntity<Map<String, Object>> handleElementoInactivo(ElementoInactivoException e) {
        return errorResponse(HttpStatus.CONFLICT, Map.of("elementoId", e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(ImportacionInvalidaException.class)
    public ResponseEntity<Map<String,Object>> handleImportacion(ImportacionInvalidaException e) {
        return ResponseEntity.unprocessableEntity().body(Map.of("message", e.getMessage(), "errors", e.getErrores()));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String,String>> handleUploadSize(org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(Map.of("message", "El archivo supera el tamaño permitido. Máximo 10 MB por imagen y 3 imágenes."));
    }
    @ExceptionHandler(PasswordValidationException.class)
    public ResponseEntity<Map<String,Object>> handlePassword(PasswordValidationException e) {
        return errorResponse(HttpStatus.BAD_REQUEST, Map.of("contrasenia", e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(BootstrapException.class)
    public ResponseEntity<Map<String, String>> handleBootstrap(BootstrapException e) {
        return ResponseEntity.status(e.getStatus()).body(Map.of("code", e.getCode(), "message", e.getMessage()));
    }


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
    public ResponseEntity<Map<String, Object>> handleValidationErrors(MethodArgumentNotValidException e) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : e.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }

        String message = errors.values().stream()
                .findFirst()
                .orElse("Datos de entrada invalidos");

        return errorResponse(HttpStatus.BAD_REQUEST, errors, message);
    }

    @ExceptionHandler(BloqueDuplicadoException.class)
    public ResponseEntity<Map<String, Object>> handleBloqueDuplicado(BloqueDuplicadoException e) {
        return errorResponse(HttpStatus.CONFLICT, Map.of("nombre", e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(EspacioDuplicadoException.class)
    public ResponseEntity<Map<String, Object>> handleEspacioDuplicado(EspacioDuplicadoException e) {
        return errorResponse(HttpStatus.CONFLICT, Map.of("codigo", e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(UnidadCodigoDuplicadoException.class)
    public ResponseEntity<Map<String, Object>> handleUnidadCodigoDuplicado(UnidadCodigoDuplicadoException e) {
        return errorResponse(HttpStatus.CONFLICT, Map.of("codigo", e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(SolicitudEspacioInvalidaException.class)
    public ResponseEntity<Map<String, Object>> handleSolicitudEspacioInvalida(SolicitudEspacioInvalidaException e) {
        return errorResponse(HttpStatus.BAD_REQUEST, Map.of(e.getCampo(), e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(SolicitudBloqueInvalidaException.class)
    public ResponseEntity<Map<String, Object>> handleSolicitudBloqueInvalida(SolicitudBloqueInvalidaException e) {
        return errorResponse(HttpStatus.BAD_REQUEST, Map.of(e.getCampo(), e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(EspacioEnUsoException.class)
    public ResponseEntity<Map<String, Object>> handleEspacioEnUso(EspacioEnUsoException e) {
        return errorResponse(HttpStatus.CONFLICT, Map.of("id", e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(EspacioReferenciaNoEncontradaException.class)
    public ResponseEntity<Map<String, Object>> handleEspacioReferenciaNoEncontrada(
            EspacioReferenciaNoEncontradaException e) {
        return errorResponse(HttpStatus.NOT_FOUND, Map.of(e.getCampo(), e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(AdminSinSedeException.class)
    public ResponseEntity<Map<String, Object>> handleAdminSinSede(AdminSinSedeException e) {
        return errorResponse(HttpStatus.CONFLICT, Map.of("sede", e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(SolicitudReservaInvalidaException.class)
    public ResponseEntity<Map<String, Object>> handleSolicitudReservaInvalida(SolicitudReservaInvalidaException e) {
        return errorResponse(HttpStatus.BAD_REQUEST, Map.of(e.getCampo(), e.getMessage()), e.getMessage());
    }

    @ExceptionHandler(ReservaConflictoException.class)
    public ResponseEntity<Map<String, Object>> handleReservaConflicto(ReservaConflictoException e) {
        return errorResponse(HttpStatus.CONFLICT, Map.of(e.getCampo(), e.getMessage()), e.getMessage());
    }

    //@HU-25 - contrato estable {codigo, mensaje} del cambio puntual de aula.
    //El móvil decide el flujo por `codigo`, nunca por el texto de `mensaje`.
    @ExceptionHandler(CambioPuntualAulaException.class)
    public ResponseEntity<Map<String, String>> handleCambioPuntualAula(CambioPuntualAulaException e) {
        return ResponseEntity.status(e.getCodigo().getStatus())
                .body(Map.of("codigo", e.getCodigo().name(), "mensaje", e.getCodigo().getMensaje()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleMessageNotReadable(HttpMessageNotReadableException e) {
        String field = "body";
        String message = "El cuerpo de la solicitud no es válido";

        Throwable cause = e.getMostSpecificCause();
        if (cause instanceof JsonMappingException jsonMappingException
                && !jsonMappingException.getPath().isEmpty()) {
            String fieldName = jsonMappingException.getPath().get(0).getFieldName();
            if (fieldName != null) {
                field = fieldName;
            }
        }

        if ("pisos".equals(field)) {
            message = "El número de pisos debe ser un número entero";
        } else if ("piso".equals(field)) {
            message = "El piso debe ser un número entero";
        }

        return errorResponse(HttpStatus.BAD_REQUEST, Map.of(field, message), message);
    }

    private ResponseEntity<Map<String, Object>> errorResponse(HttpStatus status,
            Map<String, String> errors, String message) {
        return ResponseEntity.status(status)
                .body(Map.of("errors", errors, "message", message));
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

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(org.springframework.dao.DataIntegrityViolationException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message", "Conflicto de datos"));
    }

    //@esteban moreno
    //errores de validacion de parametros (p.ej. rango inicio/fin invalido),
    //devuelve 400 con el mismo formato {message} para el cliente movil
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("message", e.getMessage()));
    }

}
