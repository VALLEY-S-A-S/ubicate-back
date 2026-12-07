package com.valley.ubicate.enums;

/**
 * Tipo de evento histórico de un cambio puntual de aula.
 * CAMBIO asigna un salón distinto al habitual; CANCELACION vuelve al habitual.
 * El evento vigente de una (franja, fecha) es el de mayor id, nunca el timestamp.
 */
public enum TipoEventoCambioAula {
    CAMBIO,
    CANCELACION
}
