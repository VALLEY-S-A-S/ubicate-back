package com.valley.ubicate.exception;

import com.valley.ubicate.dto.ImportacionDtos.ErrorFila;
import java.util.List;

public class ImportacionInvalidaException extends RuntimeException {
    private final List<ErrorFila> errores;
    public ImportacionInvalidaException(List<ErrorFila> errores) {
        super("La importación contiene errores. No se realizaron cambios.");
        this.errores = List.copyOf(errores);
    }
    public List<ErrorFila> getErrores() { return errores; }
}
