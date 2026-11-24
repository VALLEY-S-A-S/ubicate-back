package com.valley.ubicate.service;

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
        String html = CorreoPlantilla.documento("Activa tu cuenta",
                CorreoPlantilla.parrafo("Hola " + nombre + ",")
                        + CorreoPlantilla.parrafo("Tu cuenta de Ubícate Univalle está lista. Define tu contraseña para activarla.")
                        + CorreoPlantilla.boton(dispatch.enlace(), "Activar cuenta y definir contraseña")
                        + CorreoPlantilla.parrafo("El enlace vence en 24 horas y solo puede utilizarse una vez.")
                        + CorreoPlantilla.parrafo("Si no reconoces esta cuenta, puedes ignorar este mensaje."));
        transport.enviar(new CorreoMensaje(
                dispatch.correo(),
                "Activa tu cuenta en Ubícate Univalle",
                texto,
                html,
                true));
    }
}
