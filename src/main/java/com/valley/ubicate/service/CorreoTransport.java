package com.valley.ubicate.service;

public interface CorreoTransport {

    void enviar(CorreoMensaje mensaje) throws Exception;
}
