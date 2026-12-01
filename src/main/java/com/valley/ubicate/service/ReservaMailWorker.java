package com.valley.ubicate.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ReservaMailWorker {

    private final ReservaMailQueueService queue;
    private final ReservaCorreoService correos;
    private final long intervaloMs;

    public ReservaMailWorker(ReservaMailQueueService queue,
            ReservaCorreoService correos,
            @Value("${app.reservas.mail-queue-interval-ms:15000}") long intervaloMs) {
        this.queue = queue;
        this.correos = correos;
        this.intervaloMs = Math.max(0, intervaloMs);
    }

    @Scheduled(fixedDelay = 10000, initialDelay = 10000)
    public void procesar() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("El trabajador de avisos de reserva debe ejecutarse fuera de una transacción");
        }
        boolean primero = true;
        for (var id : queue.candidatos()) {
            try {
                var preparado = queue.preparar(id);
                if (preparado.isEmpty()) {
                    continue;
                }
                var dispatch = preparado.get();
                if (!queue.puedeEnviar(dispatch)) {
                    continue;
                }
                ReservaCorreoService.ReservaCorreo datos;
                try {
                    datos = correos.datosDeReserva(dispatch.reservaId());
                } catch (Exception e) {
                    log.warn("Fallo al preparar datos del aviso de reserva {} en tarea {}: {}",
                            dispatch.reservaId(), dispatch.envioId(), e.getClass().getSimpleName());
                    queue.completar(dispatch, false);
                    continue;
                }
                if (!primero && intervaloMs > 0) {
                    try {
                        Thread.sleep(intervaloMs);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                primero = false;
                boolean enviado;
                try {
                    if (ReservaMailQueueService.TIPO_CANCELACION.equals(dispatch.tipo())) {
                        correos.enviarCancelacionEncolada(datos, dispatch.destinatarioCorreo());
                    } else {
                        correos.enviarOperativoEncolado(datos, dispatch.destinatarioCorreo());
                    }
                    enviado = true;
                } catch (Exception e) {
                    enviado = false;
                    log.warn("Fallo SMTP de aviso de reserva {} en tarea {}: {}", dispatch.reservaId(),
                            dispatch.envioId(), e.getClass().getSimpleName());
                }
                queue.completar(dispatch, enviado);
            } catch (Exception e) {
                log.warn("Fallo de procesamiento de aviso de reserva en tarea {}: {}", id,
                        e.getClass().getSimpleName());
            }
        }
    }
}
