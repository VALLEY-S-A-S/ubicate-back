package com.valley.ubicate.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import com.valley.ubicate.model.EvidenciaReporte;
import com.valley.ubicate.repository.EvidenciaReporteRepository;

@Service
// HU-33: borra de Cloudinary las imagenes de evidencia con mas de 24 horas.
// Los reportes y los registros de evidencia se conservan; solo se marca la fila
// como expirada despues de que Cloudinary confirma el borrado.
public class EvidenciaExpiracionService {

    private static final Logger log = LoggerFactory.getLogger(EvidenciaExpiracionService.class);

    static final Duration RETENCION = Duration.ofHours(24);
    static final int LOTE = 100;

    private final EvidenciaReporteRepository evidenciaRepository;
    private final CloudinaryEvidenciaStorage evidenciaStorage;

    public EvidenciaExpiracionService(EvidenciaReporteRepository evidenciaRepository,
            CloudinaryEvidenciaStorage evidenciaStorage) {
        this.evidenciaRepository = evidenciaRepository;
        this.evidenciaStorage = evidenciaStorage;
    }

    // Recorre todas las imagenes vencidas en lotes de 100. Un fallo puntual no
    // detiene el lote: se reintenta en la siguiente ejecucion nocturna.
    public Resumen limpiar() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("La limpieza de evidencias debe ejecutarse fuera de una transaccion");
        }

        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime limite = ahora.minus(RETENCION);
        int revisadas = 0;
        int expiradas = 0;
        int fallidas = 0;
        int cursor = 0;

        while (true) {
            List<EvidenciaReporte> lote = evidenciaRepository
                    .findTop100ByCreadoEnLessThanEqualAndExpiradaEnIsNullAndPublicIdIsNotNullAndIdGreaterThanOrderByIdAsc(
                            limite, cursor);
            if (lote.isEmpty()) {
                break;
            }

            for (EvidenciaReporte evidencia : lote) {
                cursor = Math.max(cursor, evidencia.getId());
                revisadas++;

                if (!StringUtils.hasText(evidencia.getPublicId())) {
                    fallidas++;
                    continue;
                }

                boolean borrada;
                try {
                    borrada = evidenciaStorage.eliminar(evidencia.getPublicId());
                } catch (RuntimeException e) {
                    borrada = false;
                    log.warn("Fallo al borrar la evidencia {} de Cloudinary: {}",
                            evidencia.getId(), e.getClass().getSimpleName());
                }
                if (!borrada) {
                    fallidas++;
                    continue;
                }

                try {
                    expiradas += evidenciaRepository.marcarExpirada(evidencia.getId(), ahora);
                } catch (RuntimeException e) {
                    // Cloudinary ya borro la imagen; el proximo cron la marcara.
                    fallidas++;
                    log.warn("Fallo al marcar la evidencia {} como expirada: {}",
                            evidencia.getId(), e.getClass().getSimpleName());
                }
            }

            if (lote.size() < LOTE) {
                break;
            }
        }

        Resumen resumen = new Resumen(revisadas, expiradas, fallidas);
        if (resumen.revisadas() > 0) {
            log.info("Limpieza de evidencias: {} revisadas, {} expiradas, {} pendientes.",
                    resumen.revisadas(), resumen.expiradas(), resumen.fallidas());
        }
        return resumen;
    }

    public record Resumen(int revisadas, int expiradas, int fallidas) {}
}
