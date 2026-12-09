package com.valley.ubicate.push;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.service.ClaseRecordatorioCorreoService;
import com.valley.ubicate.service.DisponibilidadEspacioService;
import com.valley.ubicate.service.PeriodoAcademicoService;

import lombok.extern.slf4j.Slf4j;

// Encola el push "Clase próxima" para las sesiones que empiezan en los próximos minutos.
@Slf4j
@Service
@ConditionalOnProperty(name = "app.push.enabled", havingValue = "true")
public class ClaseRecordatorioWorker {
    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final FranjaAcademicaRepository franjas;
    private final AsignacionEspacioRepository asignaciones;
    private final DisponibilidadEspacioService disponibilidad;
    private final PeriodoAcademicoService periodos;
    private final PushQueue queue;
    private final ClaseRecordatorioCorreoService correos;
    private final TransactionTemplate transaccion;
    private final Clock clock;
    private final int minutosAntes;

    public ClaseRecordatorioWorker(FranjaAcademicaRepository franjas, AsignacionEspacioRepository asignaciones,
            DisponibilidadEspacioService disponibilidad,
            PeriodoAcademicoService periodos, PushQueue queue, ClaseRecordatorioCorreoService correos,
            PlatformTransactionManager transactions, Clock clock,
            @Value("${app.push.clase-minutos-antes:15}") int minutosAntes) {
        this.franjas = franjas;
        this.asignaciones = asignaciones;
        this.disponibilidad = disponibilidad;
        this.periodos = periodos;
        this.queue = queue;
        this.correos = correos;
        this.transaccion = new TransactionTemplate(transactions);
        this.clock = clock;
        this.minutosAntes = minutosAntes;
    }

    // Cada 30 s el primer barrido de una clase cae dentro de los 15 min previos.
    // La marca en recordatorio_clase_correo evita reenviar el correo en los siguientes barridos.
    @Scheduled(fixedDelay = 30000, initialDelay = 30000)
    public void procesar() {
        LocalDateTime ahora = LocalDateTime.now(clock.withZone(ZONA));
        LocalDate hoy = ahora.toLocalDate();
        LocalTime desde = ahora.toLocalTime();
        LocalTime hasta = desde.plusMinutes(minutosAntes);
        if (hasta.isBefore(desde)) return; // la ventana cruza la medianoche: no hay clases
        var periodo = periodos.vigente(hoy);
        if (periodo.isEmpty()) return;
        int dia = hoy.getDayOfWeek().getValue();
        var proximas = franjas.findQueEmpiezanEntre(periodo.get().getId(), dia, desde, hasta);
        if (proximas.isEmpty()) return;
        Map<Integer, AsignacionEspacio> porFranja = new HashMap<>();
        for (AsignacionEspacio a : asignaciones.findVigentesDelDia(hoy, dia)) porFranja.putIfAbsent(a.getFranja().getId(), a);
        for (FranjaAcademica franja : proximas) {
            try {
                transaccion.executeWithoutResult(status -> encolar(franja, hoy, porFranja.get(franja.getId())));
            } catch (Exception e) {
                log.warn("Fallo al encolar recordatorio de la franja {}: {}", franja.getId(), e.getClass().getSimpleName());
            }
        }
    }

    private void encolar(FranjaAcademica franja, LocalDate hoy, AsignacionEspacio asignacion) {
        // Aula del día con su cambio puntual; va en transacción por las relaciones perezosas.
        Espacio aula = disponibilidad.espacioEfectivo(franja, hoy, asignacion);
        var grupo = franja.getGrupo();
        String cuerpo = grupo.getAsignatura().getNombre() + " · " + franja.getHoraInicio().format(HORA) + " · "
                + (aula == null ? "Salón por confirmar" : aula.getCodigo());
        queue.clase(franja.getId(), hoy, grupo.getId(), grupo.getDocente().getId(), cuerpo,
                LocalDateTime.of(hoy, franja.getHoraInicio()));
        correos.enviarRecordatorio(franja.getId(), grupo.getId(), grupo.getAsignatura().getNombre(),
                grupo.getCodigo(), hoy, franja.getHoraInicio(), franja.getHoraFin(),
                aula == null ? null : aula.getCodigo());
    }
}
