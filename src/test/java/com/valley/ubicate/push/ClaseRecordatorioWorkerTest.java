package com.valley.ubicate.push;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.service.ClaseRecordatorioCorreoService;
import com.valley.ubicate.service.DisponibilidadEspacioService;
import com.valley.ubicate.service.PeriodoAcademicoService;

class ClaseRecordatorioWorkerTest {
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 9); // miércoles
    private final FranjaAcademicaRepository franjas = mock(FranjaAcademicaRepository.class);
    private final AsignacionEspacioRepository asignaciones = mock(AsignacionEspacioRepository.class);
    private final DisponibilidadEspacioService disponibilidad = mock(DisponibilidadEspacioService.class);
    private final PeriodoAcademicoService periodos = mock(PeriodoAcademicoService.class);
    private final PushQueue queue = mock(PushQueue.class);
    private final ClaseRecordatorioCorreoService correos = mock(ClaseRecordatorioCorreoService.class);
    private final ClaseRecordatorioWorker worker = new ClaseRecordatorioWorker(franjas, asignaciones, disponibilidad,
            periodos, queue, correos, mock(PlatformTransactionManager.class),
            Clock.fixed(HOY.atTime(9, 50).atZone(BOGOTA).toInstant(), BOGOTA), 15);

    @Test
    void encolaLasSesionesQueEmpiezanEnLaVentanaConSuAula() {
        FranjaAcademica conAula = franja(7, LocalTime.of(10, 0));
        FranjaAcademica sinAula = franja(8, LocalTime.of(10, 5));
        Espacio aula = Espacio.builder().id(3).codigo("AULA-102").build();
        AsignacionEspacio asignacion = AsignacionEspacio.builder().franja(conAula).espacio(aula).build();
        when(periodos.vigente(HOY)).thenReturn(Optional.of(PeriodoAcademico.builder().id(2).build()));
        when(franjas.findQueEmpiezanEntre(2, 3, LocalTime.of(9, 50), LocalTime.of(10, 5)))
                .thenReturn(List.of(conAula, sinAula));
        when(asignaciones.findVigentesDelDia(HOY, 3)).thenReturn(List.of(asignacion));
        when(disponibilidad.espacioEfectivo(conAula, HOY, asignacion)).thenReturn(aula);

        worker.procesar();

        verify(correos).enviarRecordatorio(eq(7), eq(4), anyString(), isNull(), eq(HOY),
                eq(LocalTime.of(10, 0)), eq(LocalTime.of(11, 0)), eq("AULA-102"));
        verify(correos).enviarRecordatorio(eq(8), eq(4), anyString(), isNull(), eq(HOY),
                eq(LocalTime.of(10, 5)), eq(LocalTime.of(11, 5)), isNull());
        verify(queue).clase(7, HOY, 4, 9, "Cálculo · 10:00 · AULA-102", HOY.atTime(10, 0));
        verify(queue).clase(8, HOY, 4, 9, "Cálculo · 10:05 · Salón por confirmar", HOY.atTime(10, 5));
    }

    @Test
    void sinPeriodoVigenteNoConsultaNiEncola() {
        when(periodos.vigente(any())).thenReturn(Optional.empty());

        worker.procesar();

        verifyNoInteractions(franjas, queue);
    }

    private static FranjaAcademica franja(int id, LocalTime inicio) {
        Grupo grupo = Grupo.builder().id(4).asignatura(Asignatura.builder().nombre("Cálculo").build())
                .docente(Usuario.builder().id(9).build()).build();
        return FranjaAcademica.builder().id(id).grupo(grupo).diaSemana(3)
                .horaInicio(inicio).horaFin(inicio.plusHours(1)).activa(true).build();
    }
}
