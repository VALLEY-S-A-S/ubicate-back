package com.valley.ubicate.service;

import java.time.LocalDateTime;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class AseoNotificacionWorker {

    private final AseoNotificacionService aseoNotificacionService;

    public AseoNotificacionWorker(AseoNotificacionService aseoNotificacionService) {
        this.aseoNotificacionService = aseoNotificacionService;
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void procesar() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("El aviso de aseo debe ejecutarse fuera de una transacción");
        }
        LocalDateTime ahora = LocalDateTime.now();
        try {
            aseoNotificacionService.notificarClasesFinalizadas(ahora);
            aseoNotificacionService.notificarReservasFinalizadas(ahora);
        } catch (Exception e) {
            log.warn("Fallo al procesar avisos de aseo: {}", e.getClass().getSimpleName());
        }
    }
}
