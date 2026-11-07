package com.valley.ubicate.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
public class ActivationMailWorker {
    private final ActivationQueueService queue;
    private final ActivationMailSender sender;
    public ActivationMailWorker(ActivationQueueService queue, ActivationMailSender sender) {
        this.queue = queue; this.sender = sender;
    }
    @Scheduled(fixedDelay = 10000, initialDelay = 10000)
    public void procesar() {
        if (TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("El trabajador debe ejecutarse fuera de una transacción");
        for (var id : queue.candidatos()) {
            try {
                var prepared = queue.preparar(id);
                if (prepared.isEmpty()) continue;
                var dispatch = prepared.get();
                if (!queue.puedeEnviar(dispatch)) continue;
                boolean enviado;
                try { sender.enviar(dispatch); enviado = true; }
                catch (Exception e) {
                    enviado = false;
                    log.warn("Fallo SMTP de activación en tarea {}: {}", id, e.getClass().getSimpleName());
                }
                queue.completar(dispatch, enviado);
            } catch (Exception e) {
                // Una caída después de SMTP conserva la reserva; se recupera tras su vencimiento.
                log.warn("Fallo de procesamiento de activación en tarea {}: {}", id, e.getClass().getSimpleName());
            }
        }
    }
}
