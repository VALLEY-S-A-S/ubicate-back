package com.valley.ubicate.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
// Dispara la limpieza de imagenes una sola vez al dia, de madrugada, para no
// competir con el uso diurno del aplicativo. Usa la zona horaria predeterminada
// de la aplicacion (America/Bogota) sin configurar una zona adicional.
public class EvidenciaExpiracionWorker {

    private final EvidenciaExpiracionService servicio;

    public EvidenciaExpiracionWorker(EvidenciaExpiracionService servicio) {
        this.servicio = servicio;
    }

    @Scheduled(cron = "0 0 0 * * *")
    public void procesar() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("El trabajador debe ejecutarse fuera de una transaccion");
        }
        try {
            servicio.limpiar();
        } catch (RuntimeException e) {
            log.warn("Fallo la limpieza nocturna de evidencias: {}", e.getClass().getSimpleName(), e);
        }
    }
}
