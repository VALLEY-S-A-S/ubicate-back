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
    private final NotificacionReservaService notificacionReservaService;

    public ReservaRecordatorioWorker(ReservaRepository reservaRepository,
            ReservaCorreoService reservaCorreoService,
            NotificacionReservaService notificacionReservaService) {
        this.reservaRepository = reservaRepository;
        this.reservaCorreoService = reservaCorreoService;
        this.notificacionReservaService = notificacionReservaService;
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void procesar() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("El recordatorio debe ejecutarse fuera de una transacción");
        }
        LocalDateTime ahora = LocalDateTime.now();
        List<Reserva> pendientes = reservaRepository.findRecordatoriosPendientes(ahora, ahora.plusMinutes(10));
        for (Reserva reserva : pendientes) {
            ReservaCorreoService.ReservaCorreo datos;
            try {
                datos = reservaCorreoService.datosDe(reserva);
                reserva.setRecordatorioEnviadoEn(ahora);
                reservaRepository.saveAndFlush(reserva);
            } catch (Exception e) {
                log.warn("Fallo al preparar recordatorio de reserva {}: {}", reserva.getId(),
                        e.getClass().getSimpleName());
                continue;
            }
            try {
                notificacionReservaService.crearParaSolicitante(
                        reserva.getId(), NotificacionReservaService.RECORDATORIO);
            } catch (RuntimeException e) {
                log.warn("No se pudo crear notificacion de recordatorio para reserva {}: {}",
                        reserva.getId(), e.getClass().getSimpleName());
            }
            try {
                reservaCorreoService.enviarRecordatorio(datos);
            } catch (Exception e) {
                log.warn("Fallo al enviar correo de recordatorio de reserva {}: {}", reserva.getId(),
                        e.getClass().getSimpleName());
            }
        }
    }
}
