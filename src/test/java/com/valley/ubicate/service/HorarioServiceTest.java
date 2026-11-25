package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.dto.HorarioResponse;
import com.valley.ubicate.dto.OcupacionHorarioResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.BloqueRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.PisoRepository;
import com.valley.ubicate.repository.TipoEspacioRepository;

@ExtendWith(MockitoExtension.class)
class HorarioServiceTest {

    @Mock
    private EspacioRepository espacioRepository;

    @Mock
    private AsignacionEspacioRepository asignacionEspacioRepository;

    @Mock
    private TipoEspacioRepository tipoEspacioRepository;

    @Mock
    private PisoRepository pisoRepository;

    @Mock
    private BloqueRepository bloqueRepository;

    @Mock
    private SedeService sedeService;

    @Mock
    private DisponibilidadEspacioService disponibilidad;

    @InjectMocks
    private HorarioService horarioService;

    private static final Integer SEDE_ID = 2;
    private static final LocalDate FECHA = LocalDate.of(2026, 11, 5);
    private static final LocalDate LUNES = LocalDate.of(2026, 11, 2);
    private static final LocalDate SABADO = LocalDate.of(2026, 11, 7);
    private static final int DIA_SEMANA = 4;

    @Test
    void consultar_sedeSinEspacios_lanzaRecursoNoEncontrado() {
        when(sedeService.resolverSede(null)).thenReturn(sede());
        when(espacioRepository.existsBySedeId(SEDE_ID)).thenReturn(false);

        assertThatThrownBy(() -> horarioService.consultar(
                null, null, null, null, null, null, null, FECHA, null, null))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("No hay espacios en el sistema");
    }

    @Test
    void consultar_filtroTipoSinCoincidencias_retornaListaVaciaConMensaje() {
        when(sedeService.resolverSede(SEDE_ID)).thenReturn(sede());
        when(tipoEspacioRepository.existsById(3)).thenReturn(true);
        when(espacioRepository.existsBySedeId(SEDE_ID)).thenReturn(true);
        when(espacioRepository.filtrarEspaciosParaHorario(
                SEDE_ID, 3, null, null, null)).thenReturn(List.of());

        HorarioResponse response = horarioService.consultar(
                SEDE_ID, 3, null, null, null, null, null, FECHA, null, null);

        assertThat(response.getEspacios()).isEmpty();
        assertThat(response.getMensaje())
                .isEqualTo("No existen espacios que cumplan con los criterios seleccionados");
        assertThat(response.getFranjas()).hasSize(15);
        assertThat(response.getHoraInicio()).isEqualTo(LocalTime.of(7, 0));
        assertThat(response.getHoraFin()).isEqualTo(LocalTime.of(22, 0));
        assertThat(response.getFechaInicioSemana()).isEqualTo(LUNES);
        assertThat(response.getFechaFinSemana()).isEqualTo(SABADO);
        assertThat(response.getDias()).hasSize(6);
        assertThat(response.getDias().get(0).getNombre()).isEqualTo("Lunes");
        assertThat(response.getDias().get(5).getNombre()).isEqualTo("Sábado");
    }

    @Test
    void consultar_sinOcupaciones_mapeaEspacioYFranjasPorDefecto() {
        Espacio espacio = espacio();
        stubConsultaBase(List.of(espacio));
        stubAsignaciones(List.of(), null, null);

        HorarioResponse response = horarioService.consultar(
                SEDE_ID, null, null, null, null, null, null, FECHA, null, null);

        assertThat(response.getMensaje()).isNull();
        assertThat(response.getHoraInicio()).isEqualTo(LocalTime.of(7, 0));
        assertThat(response.getHoraFin()).isEqualTo(LocalTime.of(22, 0));
        assertThat(response.getFranjas()).hasSize(15);
        assertThat(response.getFranjas().get(0).getEtiqueta()).isEqualTo("07:00 - 08:00");
        assertThat(response.getDias()).extracting("nombre")
                .containsExactly("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado");

        assertThat(response.getEspacios()).hasSize(1);
        assertThat(response.getEspacios().get(0).getCodigo()).isEqualTo("SAL-101");
        assertThat(response.getEspacios().get(0).getBloqueNombre()).isEqualTo("Bloque A");
        assertThat(response.getEspacios().get(0).getPisoNumero()).isEqualTo(1);
        assertThat(response.getEspacios().get(0).getTipoEspacioNombre()).isEqualTo("Salón");
        assertThat(response.getEspacios().get(0).getOcupaciones()).isEmpty();
    }

    @Test
    void consultar_conAsignacion_mapeaOcupacionAcademicaConDia() {
        Espacio espacio = espacio();
        AsignacionEspacio asignacion = asignacion(espacio, DIA_SEMANA, "Docente Uno",
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        stubConsultaBase(List.of(espacio));
        stubAsignaciones(List.of(asignacion), null, null);

        HorarioResponse response = horarioService.consultar(
                SEDE_ID, null, null, null, null, null, null, FECHA, null, null);

        OcupacionHorarioResponse ocupacion =
                response.getEspacios().get(0).getOcupaciones().get(0);

        assertThat(ocupacion.getTipo()).isEqualTo("ASIGNACION");
        assertThat(ocupacion.getDiaSemana()).isEqualTo(DIA_SEMANA);
        assertThat(ocupacion.getTitulo()).isEqualTo("Introducción a la Ingeniería");
        assertThat(ocupacion.getAsignaturaCodigo()).isEqualTo("IS-101");
        assertThat(ocupacion.getGrupoCodigo()).isEqualTo("GRP-IS-2026-1");
        assertThat(ocupacion.getDocenteNombre()).isEqualTo("Docente Uno");
        assertThat(ocupacion.getHoraInicio()).isEqualTo(LocalTime.of(8, 0));
        assertThat(ocupacion.getHoraFin()).isEqualTo(LocalTime.of(10, 0));
    }

    @Test
    void consultar_asignacionQueNoRegiaElDia_noSeMuestra() {
        Espacio espacio = espacio();
        AsignacionEspacio asignacion = asignacion(espacio, 1, "Docente Uno",
                LocalDate.of(2026, 11, 4), LocalDate.of(2026, 12, 31));
        stubConsultaBase(List.of(espacio));
        stubAsignaciones(List.of(asignacion), null, null);

        HorarioResponse response = horarioService.consultar(
                SEDE_ID, null, null, null, null, null, null, FECHA, null, null);

        assertThat(response.getEspacios().get(0).getOcupaciones()).isEmpty();
    }

    @Test
    void consultar_filtroDocente_ocultaEspaciosSinAsignacionDelDocente() {
        Espacio conDocente = espacioCon(10, "A-101", "Salón A 101", "Bloque A", 1);
        Espacio sinDocente = espacioCon(11, "A-102", "Salón A 102", "Bloque A", 1);
        AsignacionEspacio asignacion = asignacion(conDocente, DIA_SEMANA, "Andrea Valle",
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        stubConsultaBase(List.of(conDocente, sinDocente));
        stubAsignaciones(List.of(asignacion), "Andrea", null);

        HorarioResponse response = horarioService.consultar(
                SEDE_ID, null, null, null, null, "Andrea", null, FECHA, null, null);

        assertThat(response.getEspacios()).extracting("codigo").containsExactly("A-101");
        assertThat(response.getEspacios().get(0).getOcupaciones()).hasSize(1);
    }

    @Test
    void consultar_filtroSinCoincidenciasDeDocente_retornaMensaje() {
        Espacio espacio = espacio();
        stubConsultaBase(List.of(espacio));
        stubAsignaciones(List.of(), "Nadie", null);

        HorarioResponse response = horarioService.consultar(
                SEDE_ID, null, null, null, null, "Nadie", null, FECHA, null, null);

        assertThat(response.getEspacios()).isEmpty();
        assertThat(response.getMensaje())
                .isEqualTo("No existen espacios que cumplan con los criterios seleccionados");
    }

    @Test
    void consultar_ordenaEspaciosPorBloquePisoYNombre() {
        Espacio segundo = espacioCon(11, "B-201", "Salón B 201", "Bloque B", 2);
        Espacio primero = espacioCon(10, "A-101", "Salón A 101", "Bloque A", 1);
        stubConsultaBase(List.of(segundo, primero));
        stubAsignaciones(List.of(), null, null);

        HorarioResponse response = horarioService.consultar(
                SEDE_ID, null, null, null, null, null, null, FECHA, null, null);

        assertThat(response.getEspacios()).extracting("codigo")
                .containsExactly("A-101", "B-201");
    }

    @Test
    void consultar_horaInicioNoAnteriorAHoraFin_lanzaIllegalArgument() {
        when(sedeService.resolverSede(null)).thenReturn(sede());

        assertThatThrownBy(() -> horarioService.consultar(
                null, null, null, null, null, null, null, FECHA,
                LocalTime.of(10, 0), LocalTime.of(8, 0)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("horaInicio debe ser anterior a horaFin");
    }

    @Test
    void consultar_pasaFiltrosCombinadosAlRepository() {
        when(sedeService.resolverSede(SEDE_ID)).thenReturn(sede());
        when(tipoEspacioRepository.existsById(5)).thenReturn(true);
        when(pisoRepository.existsById(6)).thenReturn(true);
        when(bloqueRepository.existsById(7)).thenReturn(true);
        when(espacioRepository.existsBySedeId(SEDE_ID)).thenReturn(true);
        when(espacioRepository.filtrarEspaciosParaHorario(
                SEDE_ID, 5, 6, 7, "lab")).thenReturn(List.of());

        horarioService.consultar(SEDE_ID, 5, 6, 7, "lab", null, null, FECHA, null, null);

        verify(espacioRepository).filtrarEspaciosParaHorario(SEDE_ID, 5, 6, 7, "lab");
    }

    @Test
    void consultar_tipoInexistente_lanzaRecursoNoEncontrado() {
        when(sedeService.resolverSede(SEDE_ID)).thenReturn(sede());
        when(tipoEspacioRepository.existsById(99)).thenReturn(false);

        assertThatThrownBy(() -> horarioService.consultar(
                SEDE_ID, 99, null, null, null, null, null, FECHA, null, null))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("Tipo de espacio no encontrado");
    }

    @Test
    void consultar_pisoInexistente_lanzaRecursoNoEncontrado() {
        when(sedeService.resolverSede(SEDE_ID)).thenReturn(sede());
        when(pisoRepository.existsById(99)).thenReturn(false);

        assertThatThrownBy(() -> horarioService.consultar(
                SEDE_ID, null, 99, null, null, null, null, FECHA, null, null))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("Piso no encontrado");
    }

    @Test
    void consultar_bloqueInexistente_lanzaRecursoNoEncontrado() {
        when(sedeService.resolverSede(SEDE_ID)).thenReturn(sede());
        when(bloqueRepository.existsById(99)).thenReturn(false);

        assertThatThrownBy(() -> horarioService.consultar(
                SEDE_ID, null, null, 99, null, null, null, FECHA, null, null))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessage("Bloque no encontrado");
    }

    @Test
    void consultar_rangoPersonalizadoNoMultiploDeHora_recortaUltimaFranja() {
        when(sedeService.resolverSede(SEDE_ID)).thenReturn(sede());
        when(espacioRepository.existsBySedeId(SEDE_ID)).thenReturn(true);
        when(espacioRepository.filtrarEspaciosParaHorario(
                SEDE_ID, null, null, null, null)).thenReturn(List.of());

        HorarioResponse response = horarioService.consultar(
                SEDE_ID, null, null, null, null, null, null, FECHA,
                LocalTime.of(8, 0), LocalTime.of(11, 30));

        assertThat(response.getFranjas()).hasSize(4);
        assertThat(response.getFranjas().get(3).getHoraInicio()).isEqualTo(LocalTime.of(11, 0));
        assertThat(response.getFranjas().get(3).getHoraFin()).isEqualTo(LocalTime.of(11, 30));
    }

    private void stubConsultaBase(List<Espacio> espacios) {
        when(sedeService.resolverSede(SEDE_ID)).thenReturn(sede());
        when(espacioRepository.existsBySedeId(SEDE_ID)).thenReturn(true);
        when(espacioRepository.filtrarEspaciosParaHorario(
                eq(SEDE_ID), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(espacios);
    }

    private void stubAsignaciones(List<AsignacionEspacio> asignaciones,
            String docente, String asignatura) {
        when(asignacionEspacioRepository.findAsignacionesSemana(
                anyList(), eq(LUNES), eq(SABADO), eq(LocalTime.of(7, 0)),
                eq(LocalTime.of(22, 0)), eq(docente), eq(asignatura)))
                .thenReturn(asignaciones);
    }

    private Sede sede() {
        return Sede.builder().id(SEDE_ID).nombre("Palmira").build();
    }

    private Espacio espacio() {
        Sede sede = sede();
        Bloque bloque = Bloque.builder().id(3).nombre("Bloque A").sede(sede).build();
        Piso piso = Piso.builder().id(4).numero(1).bloque(bloque).build();
        TipoEspacio tipo = TipoEspacio.builder().id(1).nombre("Salón").build();

        return Espacio.builder()
                .id(10)
                .sede(sede)
                .piso(piso)
                .tipoEspacio(tipo)
                .codigo("SAL-101")
                .nombre("Salón 101")
                .estado(EstadoEspacio.DISPONIBLE)
                .build();
    }

    private Espacio espacioCon(int id, String codigo, String nombre,
            String bloqueNombre, int pisoNumero) {
        Sede sede = sede();
        Bloque bloque = Bloque.builder()
                .id(pisoNumero + 10)
                .nombre(bloqueNombre)
                .sede(sede)
                .build();
        Piso piso = Piso.builder()
                .id(id + 100)
                .numero(pisoNumero)
                .bloque(bloque)
                .build();
        TipoEspacio tipo = TipoEspacio.builder().id(1).nombre("Salón").build();

        return Espacio.builder()
                .id(id)
                .sede(sede)
                .piso(piso)
                .tipoEspacio(tipo)
                .codigo(codigo)
                .nombre(nombre)
                .estado(EstadoEspacio.DISPONIBLE)
                .build();
    }

    private AsignacionEspacio asignacion(Espacio espacio, int diaSemana, String docenteNombre,
            LocalDate vigenteDesde, LocalDate vigenteHasta) {
        Asignatura asignatura = Asignatura.builder()
                .id(1)
                .codigo("IS-101")
                .nombre("Introducción a la Ingeniería")
                .build();
        Usuario docente = Usuario.builder().id(5).nombre(docenteNombre).build();
        Grupo grupo = Grupo.builder()
                .id(1)
                .codigo("GRP-IS-2026-1")
                .asignatura(asignatura)
                .docente(docente)
                .build();
        FranjaAcademica franja = FranjaAcademica.builder()
                .id(1)
                .grupo(grupo)
                .diaSemana(diaSemana)
                .horaInicio(LocalTime.of(8, 0))
                .horaFin(LocalTime.of(10, 0))
                .build();

        return AsignacionEspacio.builder()
                .id(100)
                .espacio(espacio)
                .franja(franja)
                .vigenteDesde(vigenteDesde)
                .vigenteHasta(vigenteHasta)
                .build();
    }

}
