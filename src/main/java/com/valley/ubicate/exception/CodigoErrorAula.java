package com.valley.ubicate.exception;

import org.springframework.http.HttpStatus;

/**
 * Códigos estables de la funcionalidad de cambio puntual de aula.
 * El móvil decide el flujo por el campo `codigo`, nunca por el texto de
 * `mensaje`, de modo que el mensaje puede cambiar sin romper al cliente.
 */
public enum CodigoErrorAula {
    REQUIERE_FORMULARIO_SALA_SISTEMAS(HttpStatus.CONFLICT,
            "Las salas de sistemas no se reservan directamente"),
    SALON_NO_DISPONIBLE(HttpStatus.CONFLICT, "Salón no disponible"),
    CLASE_YA_INICIADA(HttpStatus.CONFLICT, "La clase ya inició"),
    //@feat/close-space-teacher - la clase debe estar en curso para poder finalizarla.
    CLASE_NO_INICIADA(HttpStatus.CONFLICT, "La clase aún no ha iniciado"),
    CLASE_YA_FINALIZADA(HttpStatus.CONFLICT, "La clase ya finalizó"),
    CLASE_NO_PERTENECE_AL_DOCENTE(HttpStatus.FORBIDDEN,
            "La clase no pertenece al docente autenticado"),
    SALON_NO_HABILITADO(HttpStatus.UNPROCESSABLE_ENTITY, "El salón no está habilitado"),
    SEDE_INCORRECTA(HttpStatus.UNPROCESSABLE_ENTITY,
            "El salón debe pertenecer a la sede de la clase"),
    FRANJA_NO_VIGENTE(HttpStatus.CONFLICT, "La clase ya no está vigente"),
    CAMBIO_PUNTUAL_NO_VIGENTE(HttpStatus.CONFLICT,
            "No hay un cambio vigente para cancelar"),
    CLASE_SIN_SALON(HttpStatus.CONFLICT, "La clase no tiene un salón habitual asignado"),
    SOLICITUD_INVALIDA(HttpStatus.BAD_REQUEST, "Los datos de la solicitud no son válidos"),
    LIMITE_SOLICITUDES(HttpStatus.TOO_MANY_REQUESTS,
            "Has enviado demasiadas solicitudes. Intenta más tarde"),
    CONFIGURACION_SALA_SISTEMAS(HttpStatus.SERVICE_UNAVAILABLE,
            "El destinatario de solicitudes no está configurado"),
    CORREO_NO_ENVIADO(HttpStatus.BAD_GATEWAY, "No se pudo enviar la solicitud");

    private final HttpStatus status;
    private final String mensaje;

    CodigoErrorAula(HttpStatus status, String mensaje) {
        this.status = status;
        this.mensaje = mensaje;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getMensaje() {
        return mensaje;
    }
}
