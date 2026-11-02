package com.valley.ubicate.exception;

public class EspacioEnUsoException extends RuntimeException {

    public EspacioEnUsoException() {
        super("No se puede borrar el espacio porque tiene reservas, asignaciones o reportes asociados");
    }
}
