package com.valley.ubicate.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.valley.ubicate.model.Reserva;
import com.valley.ubicate.repository.ReservaRepository;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ReservaRecordatorioWorker {

    private final ReservaRepository reservaRepository;
    private final ReservaCorreoService reservaCorreoService;

    public ReservaRecordatorioWorker(ReservaRepository reservaRepository,
            ReservaCorreoService reservaCorreoService) {
        this.reservaRepository = reservaRepository;
        this.reservaCorreoService = reservaCorreoService;
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void procesar() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("El recordatorio debe ejecutarse fuera de una transacción");
        }
        LocalDateTime ahora = LocalDateTime.now();
        List<Reserva> pendientes = reservaRepository.findRecordatoriosPendientes(ahora, ahora.plusMinutes(10));
        for (Reserva reserva : pendientes) {
            try {
                ReservaCorreoService.ReservaCorreo datos = reservaCorreoService.datosDe(reserva);
                reserva.setRecordatorioEnviadoEn(ahora);
                reservaRepository.saveAndFlush(reserva);
                reservaCorreoService.enviarRecordatorio(datos);
            } catch (Exception e) {
                log.warn("Fallo al procesar recordatorio de reserva {}: {}", reserva.getId(),
                        e.getClass().getSimpleName());
            }
        }
    }
}
