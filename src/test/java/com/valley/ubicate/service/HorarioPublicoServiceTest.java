package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.valley.ubicate.dto.HorarioPublicoDtos.Respuesta;
import com.valley.ubicate.model.AsignacionEspacio;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class HorarioPublicoServiceTest {

    @Mock FranjaAcademicaRepository franjas;
    @Mock AsignacionEspacioRepository asignaciones;
    @Mock PeriodoAcademicoService periodos;
    @InjectMocks HorarioPublicoService servicio;

    private final PeriodoAcademico periodo = PeriodoAcademico.builder()
            .id(9).nombre("2026-2")
            .fechaInicio(java.time.LocalDate.of(2026, 8, 1))
            .fechaFin(java.time.LocalDate.of(2026, 12, 15))
            .build();

    @Test
    void consultar_sinPeriodo_retornaVacioConMensaje() {
        when(periodos.vigente()).thenReturn(Optional.empty());

        var respuesta = servicio.consultar(null, null, null, null, null, null);

        assertThat(respuesta.total()).isZero();
        assertThat(respuesta.contenido()).isEmpty();
        assertThat(respuesta.mensaje()).isEqualTo("No hay un periodo académico activo.");
    }

    @Test
    void consultar_filtraPorDocenteSinSensibilidadAcentos() {
        preparar(periodo, List.of(franja(1, "EDWIN LOAIZA ACUÑA", "MATEMÁTICAS BÁSICAS", "50"),
                franja(2, "EDUAR VALENCIA MORALES", "CÁLCULO", "51")));

        var respuesta = servicio.consultar("loaiza", null, null, null, null, null);

        assertThat(respuesta.total()).isEqualTo(1);
        assertThat(respuesta.contenido().get(0).docente()).isEqualTo("EDWIN LOAIZA ACUÑA");
    }

    @Test
    void consultar_filtraPorAsignaturaYCodigo() {
        preparar(periodo, List.of(
                franja(1, "EDWIN LOAIZA ACUÑA", "MATEMÁTICAS BÁSICAS", "111023C", "50"),
                franja(2, "EDUAR VALENCIA MORALES", "CÁLCULO", "801003C", "51")));

        assertThat(servicio.consultar(null, "matematicas", null, null, null, null).total())
                .isEqualTo(1);
        assertThat(servicio.consultar(null, "111023", null, null, null, null).total())
                .isEqualTo(1);
        assertThat(servicio.consultar(null, "quimica", null, null, null, null).total())
                .isZero();
    }

    @Test
    void consultar_filtraPorDia() {
        preparar(periodo, List.of(franja(1, "A", "X", "50"), franja(4, "A", "X", "50")));

        var respuesta = servicio.consultar(null, null, 4, null, null, null);

        assertThat(respuesta.total()).isEqualTo(1);
        assertThat(respuesta.contenido().get(0).diaSemana()).isEqualTo(4);
        assertThat(respuesta.contenido().get(0).diaNombre()).isEqualTo("Jueves");
    }

    @Test
    void consultar_diaInvalido_lanza() {
        assertThatThrownBy(() -> servicio.consultar(null, null, 8, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.consultar(null, null, null, null, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void consultar_ubicacionDeLaClaseVieneDeLaAsignacion() {
        preparar(periodo, List.of(franja(1, "EDWIN LOAIZA ACUÑA", "MATEMÁTICAS BÁSICAS", "50")));

        var respuesta = servicio.consultar(null, null, null, null, null, null);

        var clase = respuesta.contenido().get(0);
        assertThat(clase.salon()).isEqualTo("109");
        assertThat(clase.bloque()).isEqualTo("Bloque A");
        assertThat(clase.piso()).isEqualTo(2);
        assertThat(clase.sede()).isEqualTo("Palmira");
        assertThat(clase.grupo()).isEqualTo("50");
        assertThat(clase.periodo()).isEqualTo("2026-2");
    }

    @Test
    void consultar_claseSinSalon_noInventaUbicacion() {
        when(periodos.vigente()).thenReturn(Optional.of(periodo));
        when(franjas.buscarPorPeriodo(9)).thenReturn(List.of(franja(1, "A", "X", "50")));
        when(asignaciones.buscarPorPeriodo(9)).thenReturn(List.of());

        var clase = servicio.consultar(null, null, null, null, null, null).contenido().get(0);

        assertThat(clase.salon()).isNull();
        assertThat(clase.bloque()).isNull();
        assertThat(clase.piso()).isNull();
    }

    private void preparar(PeriodoAcademico periodo, List<FranjaAcademica> lista) {
        when(periodos.vigente()).thenReturn(Optional.of(periodo));
        when(franjas.buscarPorPeriodo(periodo.getId())).thenReturn(lista);
        when(asignaciones.buscarPorPeriodo(periodo.getId())).thenReturn(List.of(conAsignacion(lista.get(0))));
    }

    private AsignacionEspacio conAsignacion(FranjaAcademica franja) {
        Bloque bloque = Bloque.builder().id(1).nombre("Bloque A").nombreNormalizado("bloque a").pisos(3).build();
        Piso piso = Piso.builder().id(2).bloque(bloque).numero(2).build();
        Sede sede = Sede.builder().id(1).nombre("Palmira").build();
        Espacio espacio = Espacio.builder().id(7).sede(sede).piso(piso)
                .codigo("109").nombre("109").build();
        return AsignacionEspacio.builder().id(4).franja(franja).espacio(espacio).build();
    }

    private FranjaAcademica franja(int dia, String docente, String asignatura, String grupo) {
        return franja(dia, docente, asignatura, "111023C", grupo);
    }

    private FranjaAcademica franja(int dia, String docente, String asignatura, String codigo, String grupo) {
        Usuario docenteEntidad = Usuario.builder().id(1).nombre(docente)
                .rol(Rol.builder().nombre("DOCENTE").build()).build();
        Asignatura asignaturaEntidad = Asignatura.builder().id(2).codigo(codigo)
                .nombre(asignatura).build();
        Grupo grupoEntidad = Grupo.builder().id(3).codigo("2135-111023C-" + grupo)
                .numeroGrupo(grupo).asignatura(asignaturaEntidad).docente(docenteEntidad)
                .periodo(periodo).modalidad("PRESENCIAL").build();
        return FranjaAcademica.builder().id(dia).diaSemana(dia)
                .horaInicio(LocalTime.of(7, 0)).horaFin(LocalTime.of(9, 0))
                .franja("AM").grupo(grupoEntidad).build();
    }
}
