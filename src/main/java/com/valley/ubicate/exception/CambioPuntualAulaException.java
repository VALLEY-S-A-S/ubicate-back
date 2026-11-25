package com.valley.ubicate.exception;

/**
 * Fallo de negocio de cambio puntual de aula. El manejador global responde
 * {codigo, mensaje} con el status asociado al código.
 */
public class CambioPuntualAulaException extends RuntimeException {

    private final CodigoErrorAula codigo;

    public CambioPuntualAulaException(CodigoErrorAula codigo) {
        super(codigo.getMensaje());
        this.codigo = codigo;
    }

    public CodigoErrorAula getCodigo() {
        return codigo;
    }
}
