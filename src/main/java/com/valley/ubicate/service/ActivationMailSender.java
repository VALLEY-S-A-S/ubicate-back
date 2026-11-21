package com.valley.ubicate.service;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class ActivationMailSender {
    private final CorreoTransport transport;

    public ActivationMailSender(CorreoTransport transport) {
        this.transport = transport;
    }

    public void enviar(ActivationDispatch dispatch) throws Exception {
        if (TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("El correo debe ejecutarse fuera de una transacción");
        String nombre = dispatch.nombre() == null ? "" : dispatch.nombre();
        String texto = "Hola " + nombre + ",\n\nTu cuenta de Ubícate Univalle está lista. "
                + "Define tu contraseña para activarla:\n" + dispatch.enlace()
                + "\n\nEl enlace vence en 24 horas y solo puede utilizarse una vez. "
                + "Si no reconoces esta cuenta, puedes ignorar este mensaje.";
        Map<String, String> detalle = new LinkedHashMap<>();
        detalle.put("Correo", dispatch.correo());
        detalle.put("Vigencia del enlace", "24 horas");
        String html = CorreoUbicatePlantilla.builder("Activa tu cuenta")
                .saludo("Hola " + nombre + ",")
                .introduccion("Tu cuenta de Ubícate Univalle está lista. Define tu contraseña para activarla.")
                .detalle("Estos son los datos de tu cuenta:", "Información de la cuenta", "Activación", detalle)
                .nota("Importante", "El enlace vence en 24 horas y solo puede utilizarse una vez. "
                        + "Si no reconoces esta cuenta, puedes ignorar este mensaje.")
                .boton("Activar cuenta y definir contraseña", dispatch.enlace())
                .render();
        transport.enviar(CorreoUbicatePlantilla.mensaje(
                dispatch.correo(),
                "Activa tu cuenta en Ubícate Univalle",
                texto,
                html));
    }
}
