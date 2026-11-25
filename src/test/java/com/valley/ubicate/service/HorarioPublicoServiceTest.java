package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

//@esteban moreno
//el filtro y la paginación del horario público los resuelve el repositorio;
//aquí se verifica que el servicio normalice los filtros, pida la página
//correcta y arme las clases con la ubicación de esa página.
@ExtendWith(MockitoExtension.class)
class HorarioPublicoServiceTest {

    @Mock FranjaAcademicaRepository franjas;
    @Mock AsignacionEspacioRepository asignaciones;
    @Mock PeriodoAcademicoService periodos;
    @Mock DisponibilidadEspacioService disponibilidad;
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

    //@esteban moreno
    //los filtros viajan sin acentos y en minusculas, igual que los normalizaba
    //el filtro que antes se hacía en memoria con FranjasExcel.normalizar()
    @Test
    void consultar_normalizaLosFiltrosAntesDeEnviarlos() {
        preparar(periodo, List.of(franja(1, "EDWIN LOAIZA ACUÑA", "MATEMÁTICAS BÁSICAS", "50")));

        servicio.consultar("  LóAiZa ", " Matemáticas ", 4, null, null, null);

        verify(franjas).buscarPublicas(eq(9), eq(4), eq("loaiza"), eq("matematicas"),
                any(Pageable.class));
    }

    //@esteban moreno
    //sin filtro el texto viaja como null y el dia ausente viaja como cero,
    //que es como la consulta del repositorio los ignora
    @Test
    void consultar_sinFiltrosEnviaNullYDiaCero() {
        preparar(periodo, List.of());

        servicio.consultar(null, "", null, null, null, null);

        verify(franjas).buscarPublicas(eq(9), eq(0), isNull(), isNull(), any(Pageable.class));
    }

    //@esteban moreno
    //la primera pagina pide 20 clases, que es lo que ahora muestra el móvil
    @Test
    void consultar_pideVeinteClasesEnLaPrimeraPagina() {
        preparar(periodo, List.of());

        servicio.consultar(null, null, null, null, null, null);

        verify(franjas).buscarPublicas(eq(9), eq(0), isNull(), isNull(),
                eq(PageRequest.of(0, 20)));
    }

    @Test
    void consultar_pasaLaPaginaYElTamanoAlRepositorio() {
        preparar(periodo, List.of());

        servicio.consultar(null, null, null, null, 2, 20);

        verify(franjas).buscarPublicas(eq(9), eq(0), isNull(), isNull(),
                eq(PageRequest.of(2, 20)));
    }

    //@esteban moreno
    //el total y las páginas vienen de la consulta paginada, no de contar en
    //memoria todas las clases del periodo
    @Test
    void consultar_tomaElTotalDelRepositorio() {
        when(periodos.vigente()).thenReturn(Optional.of(periodo));
        when(franjas.buscarPublicas(eq(9), anyInt(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 45));

        var respuesta = servicio.consultar(null, null, null, null, null, null);

        assertThat(respuesta.total()).isEqualTo(45);
        assertThat(respuesta.totalPaginas()).isEqualTo(3);
        assertThat(respuesta.contenido()).isEmpty();
        assertThat(respuesta.mensaje()).isNull();
    }

    @Test
    void consultar_diaInvalido_lanza() {
        assertThatThrownBy(() -> servicio.consultar(null, null, 8, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.consultar(null, null, null, null, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> servicio.consultar(null, null, null, null, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void consultar_ubicacionDeLaClaseVieneDeLaAsignacion() {
        var franja = franja(1, "EDWIN LOAIZA ACUÑA", "MATEMÁTICAS BÁSICAS", "50");
        preparar(periodo, List.of(franja), List.of(conAsignacion(franja)));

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
        preparar(periodo, List.of(franja(1, "A", "X", "50")), List.of());

        var clase = servicio.consultar(null, null, null, null, null, null).contenido().get(0);

        assertThat(clase.salon()).isNull();
        assertThat(clase.bloque()).isNull();
        assertThat(clase.piso()).isNull();
    }

    //@esteban moreno
    //el repositorio solo recibe los ids de la pagina devuelta; con lista vacia
    //no se pide ninguna ubicación
    @Test
    void consultar_sinResultado_noPideUbicaciones() {
        preparar(periodo, List.of());

        var respuesta = servicio.consultar(null, null, null, null, null, null);

        assertThat(respuesta.contenido()).isEmpty();
        org.mockito.Mockito.verifyNoInteractions(asignaciones);
    }

    private void preparar(PeriodoAcademico periodo, List<FranjaAcademica> lista) {
        preparar(periodo, lista, List.of());
    }

    private void preparar(PeriodoAcademico periodo, List<FranjaAcademica> lista,
            List<AsignacionEspacio> ubicaciones) {
        when(periodos.vigente()).thenReturn(Optional.of(periodo));
        when(franjas.buscarPublicas(eq(periodo.getId()), anyInt(), any(), any(),
                any(Pageable.class))).thenReturn(new PageImpl<>(lista));
        if (!lista.isEmpty())
            when(asignaciones.buscarPorFranjas(any())).thenReturn(ubicaciones);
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
