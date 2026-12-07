package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.valley.ubicate.dto.FranjaImportDtos.FilaFranja;
import com.valley.ubicate.enums.TipoEventoCambioAula;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.CambioPuntualAula;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.FranjaAcademica;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Programa;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.AsignaturaRepository;
import com.valley.ubicate.repository.CambioPuntualAulaRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.GrupoRepository;
import com.valley.ubicate.repository.ProgramaRepository;
import com.valley.ubicate.repository.SedeRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class FranjaImportServiceTest {

    @Mock FranjasExcel excel;
    @Mock UsuarioRepository usuarios;
    @Mock SedeRepository sedes;
    @Mock ProgramaRepository programas;
    @Mock AsignaturaRepository asignaturas;
    @Mock GrupoRepository grupos;
    @Mock FranjaAcademicaRepository franjas;
    @Mock AsignacionEspacioRepository asignaciones;
    @Mock CambioPuntualAulaRepository cambios;
    @Mock DisponibilidadEspacioService disponibilidad;
    @Mock EspacioCatalogoService espacios;
    @Mock PeriodoAcademicoService periodoService;
    @InjectMocks FranjaImportService service;

    private final Usuario admin = Usuario.builder()
            .rol(Rol.builder().nombre("ADMIN").build())
            .estadoUsuario(EstadoUsuario.VERIFICADO)
            .requiereDefinirContrasenia(false)
            .build();

    private final Sede palmira = Sede.builder().id(1).nombre("Palmira").build();

    @Test
    void importar_docenteNoRegistrado_lanza() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(lectura(fila("PALMIRA", "DOCENTE X", false, "109")));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of());

        assertThatThrownBy(() -> service.importar("a@correounivalle.edu.co", archivo))
                .isInstanceOf(ImportacionInvalidaException.class);
        verify(programas, never()).save(any());
        verify(espacios, never()).crearSiNoExiste(any(), anyString(), any());
    }

    @Test
    void importar_salonVacio_creaProgramaYDejaSinSalon() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(lectura(fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "")));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(programas.findByCodigo("2135")).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo("102129C")).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(grupos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(franjas.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = service.importar("a@correounivalle.edu.co", archivo);

        assertThat(result.sinSalon()).isEqualTo(1);
        assertThat(result.conSalon()).isZero();
        assertThat(result.virtuales()).isZero();
        assertThat(result.filasOmitidas()).isZero();
        verify(programas).save(any(Programa.class));
        verify(espacios, never()).crearSiNoExiste(any(), anyString(), any());
        verify(asignaciones, never()).save(any());
    }

    @Test
    void importar_salonOcupado_cargaLaClaseSinSalon() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        var espacio = Espacio.builder().id(5).build();
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(lectura(fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "109")));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(programas.findByCodigo("2135")).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo("102129C")).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(grupos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(franjas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(espacios.crearSiNoExiste(eq(palmira), eq("109"), any())).thenReturn(espacio);
        when(asignaciones.existsByFranjaId(any())).thenReturn(false);
        when(disponibilidad.bloqueosNoAcademicos(any(), any(), any(), any(), any()))
                .thenReturn(Set.of(5));

        var result = service.importar("a@correounivalle.edu.co", archivo);

        assertThat(result.sinSalon()).isEqualTo(1);
        assertThat(result.conSalon()).isZero();
        assertThat(result.detalleColisiones()).containsExactly(2);
        verify(asignaciones, never()).save(any());
    }

    @Test
    void importar_clasesSolapadas_enElMismoEspacio_asignaAmbas() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        var base = fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "109");
        var solapada = new FilaFranja(base.fila() + 1, base.sede(), base.plan(), base.jornada(),
                base.semestre(), "404007C", "51", "FUNDAMENTOS DEL VOLEIBOL",
                base.virtual(), base.cupo(), base.requiereSalaSistemas(), base.docente(),
                base.diaSemana(), base.horaInicio(), base.horaFin(), base.franja(),
                base.salon(), base.lugar());
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(lectura(base, solapada));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(programas.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(grupos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(franjas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(espacios.crearSiNoExiste(any(), anyString(), any()))
                .thenReturn(Espacio.builder().id(7).build());
        when(asignaciones.existsByFranjaId(any())).thenReturn(false);

        var result = service.importar("a@correounivalle.edu.co", archivo);

        //el horario oficial permite que las dos clases compartan el espacio
        assertThat(result.conSalon()).isEqualTo(2);
        assertThat(result.sinSalon()).isZero();
        assertThat(result.detalleColisiones()).isEmpty();
        verify(asignaciones, times(2)).save(any());
        verify(disponibilidad, never()).ocupados(any(), any(), any(), any());
    }

    @Test
    void importar_gruposDistintos_noMezclaLaMismaAsignatura() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        var grupo50 = fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "109");
        var grupo51 = new FilaFranja(grupo50.fila(), grupo50.sede(), grupo50.plan(), grupo50.jornada(),
                grupo50.semestre(), grupo50.codigoAsignatura(), "51", grupo50.nombreAsignatura(),
                grupo50.virtual(), grupo50.cupo(), grupo50.requiereSalaSistemas(), grupo50.docente(),
                5, LocalTime.of(10, 0), LocalTime.of(12, 0), grupo50.franja(), grupo50.salon(),
                grupo50.lugar());
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(lectura(grupo50, grupo51));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(programas.findByCodigo("2135")).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo("102129C")).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(grupos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(franjas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(espacios.crearSiNoExiste(any(), anyString(), any()))
                .thenReturn(Espacio.builder().id(7).build());
        when(asignaciones.existsByFranjaId(any())).thenReturn(false);

        var result = service.importar("a@correounivalle.edu.co", archivo);

        assertThat(result.totalGrupos()).isEqualTo(2);
        verify(grupos, times(2)).save(any(Grupo.class));
    }

    @Test
    void importar_docenteConValorDeError_seOmiteSinFallar() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        var filaRota = new FilaFranja(3, "PALMIRA", "2135", "DIURNA", 4, "102129C", "50",
                "ASIGNATURA X", false, 30, false, "#N/D", 4, LocalTime.of(14, 0),
                LocalTime.of(16, 0), "PM", "109", "BLOQUE A - 1er Piso");
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(new FranjasExcel.Lectura(
                List.of(fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "109")),
                List.of(filaRota.fila())));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(programas.findByCodigo("2135")).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo("102129C")).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(grupos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(franjas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(espacios.crearSiNoExiste(any(), anyString(), any()))
                .thenReturn(Espacio.builder().id(7).build());
        when(asignaciones.existsByFranjaId(any())).thenReturn(false);

        var result = service.importar("a@correounivalle.edu.co", archivo);

        assertThat(result.filasOmitidas()).isEqualTo(1);
        assertThat(result.detalleFilasOmitidas()).containsExactly(3);
        assertThat(result.totalGrupos()).isEqualTo(1);
    }

    @Test
    void importar_docenteRepetidoEnDosFilas_usaUnaSolaCuenta() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        var segunda = new FilaFranja(3, "PALMIRA", "2135", "DIURNA", 4, "801003C", "50",
                "OTRA ASIGNATURA", false, 30, false, "diego maria escobar rivero", 2,
                LocalTime.of(8, 0), LocalTime.of(10, 0), "PM", "110", "");
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(lectura(
                fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "109"), segunda));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(programas.findByCodigo("2135")).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(grupos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(franjas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(espacios.crearSiNoExiste(any(), anyString(), any()))
                .thenReturn(Espacio.builder().id(7).build());
        when(asignaciones.existsByFranjaId(any())).thenReturn(false);

        var result = service.importar("a@correounivalle.edu.co", archivo);

        assertThat(result.totalGrupos()).isEqualTo(2);
        assertThat(result.conSalon()).isEqualTo(2);
    }

    @Test
    void importar_franjaRetirada_seDesactivaYReportaCambiosFuturosSinEfecto() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        var grupo = Grupo.builder().id(10).build();
        var presente = franja(88, 4, LocalTime.of(14, 0), LocalTime.of(16, 0));
        var retirada = franja(77, 2, LocalTime.of(10, 0), LocalTime.of(12, 0));
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(lectura(fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "109")));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(programas.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.of(grupo));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(
                eq(10), eq(4), eq(LocalTime.of(14, 0)), eq(LocalTime.of(16, 0))))
                .thenReturn(Optional.of(presente));
        when(franjas.findByGrupoIdAndActivaTrue(10)).thenReturn(List.of(presente, retirada));
        when(espacios.crearSiNoExiste(eq(palmira), eq("109"), any()))
                .thenReturn(Espacio.builder().id(7).build());
        when(asignaciones.existsByFranjaId(any())).thenReturn(true);
        // el último evento por fecha manda: 10/12 termina en CANCELACION, solo
        // la fecha 20/12 sigue con un CAMBIO vigente
        when(cambios.findByFranjaIdAndFechaClaseGreaterThanEqualOrderByFechaClaseAscIdAsc(eq(77), any()))
                .thenReturn(List.of(
                        evento(10, LocalDate.now().plusDays(10), TipoEventoCambioAula.CAMBIO),
                        evento(11, LocalDate.now().plusDays(10), TipoEventoCambioAula.CANCELACION),
                        evento(12, LocalDate.now().plusDays(20), TipoEventoCambioAula.CAMBIO)));

        var result = service.importar("a@correounivalle.edu.co", archivo);

        assertThat(result.cambiosPuntualesSinEfecto()).isEqualTo(1);
        assertThat(retirada.isActiva()).isFalse();
        assertThat(presente.isActiva()).isTrue();
        verify(franjas).save(retirada);
    }

    @Test
    void importar_franjaPresente_enArchivo_noSeDesactivaNiReporta() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        var grupo = Grupo.builder().id(10).build();
        var presente = franja(88, 4, LocalTime.of(14, 0), LocalTime.of(16, 0));
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(lectura(fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "109")));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(programas.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.of(grupo));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(
                eq(10), eq(4), eq(LocalTime.of(14, 0)), eq(LocalTime.of(16, 0))))
                .thenReturn(Optional.of(presente));
        when(franjas.findByGrupoIdAndActivaTrue(10)).thenReturn(List.of(presente));
        when(espacios.crearSiNoExiste(eq(palmira), eq("109"), any()))
                .thenReturn(Espacio.builder().id(7).build());
        when(asignaciones.existsByFranjaId(any())).thenReturn(true);

        var result = service.importar("a@correounivalle.edu.co", archivo);

        assertThat(result.cambiosPuntualesSinEfecto()).isZero();
        assertThat(presente.isActiva()).isTrue();
        verify(franjas, never()).save(any(FranjaAcademica.class));
        verifyNoInteractions(cambios);
    }

    @Test
    void importar_cambioDeDia_noBloqueaLaImportacion() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        var grupo = Grupo.builder().id(10).build();
        var base = fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "109");
        var cambioDeDia = new FilaFranja(base.fila(), base.sede(), base.plan(), base.jornada(),
                base.semestre(), base.codigoAsignatura(), base.numeroGrupo(), base.nombreAsignatura(),
                base.virtual(), base.cupo(), base.requiereSalaSistemas(), base.docente(),
                2, LocalTime.of(14, 0), LocalTime.of(16, 0), base.franja(), base.salon(), base.lugar());
        var vieja = franja(77, 4, LocalTime.of(14, 0), LocalTime.of(16, 0));
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(lectura(cambioDeDia));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(palmira));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(programas.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.of(grupo));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(
                eq(10), eq(2), eq(LocalTime.of(14, 0)), eq(LocalTime.of(16, 0))))
                .thenReturn(Optional.empty());
        when(franjas.save(any(FranjaAcademica.class))).thenAnswer(inv -> {
            FranjaAcademica creada = inv.getArgument(0);
            if (creada.getId() == null) creada.setId(90);
            return creada;
        });
        when(franjas.findByGrupoIdAndActivaTrue(10)).thenReturn(List.of(vieja));
        when(espacios.crearSiNoExiste(eq(palmira), eq("109"), any()))
                .thenReturn(Espacio.builder().id(7).build());
        when(asignaciones.existsByFranjaId(any())).thenReturn(true);
        when(cambios.findByFranjaIdAndFechaClaseGreaterThanEqualOrderByFechaClaseAscIdAsc(eq(77), any()))
                .thenReturn(List.of(evento(12, LocalDate.now().plusDays(20), TipoEventoCambioAula.CAMBIO)));

        var result = service.importar("a@correounivalle.edu.co", archivo);

        assertThat(result.totalFranjas()).isEqualTo(1);
        assertThat(result.cambiosPuntualesSinEfecto()).isEqualTo(1);
        assertThat(vieja.isActiva()).isFalse();
        verify(franjas, times(2)).save(any(FranjaAcademica.class));
    }

    private PeriodoAcademico periodo() {
        return PeriodoAcademico.builder().nombre("2026-2")
                .fechaInicio(LocalDate.of(2026, 8, 1)).fechaFin(LocalDate.of(2026, 12, 15)).build();
    }

    private FranjaAcademica franja(int id, int diaSemana, LocalTime horaInicio, LocalTime horaFin) {
        return FranjaAcademica.builder().id(id).diaSemana(diaSemana)
                .horaInicio(horaInicio).horaFin(horaFin).activa(true).build();
    }

    private CambioPuntualAula evento(int id, LocalDate fechaClase, TipoEventoCambioAula tipo) {
        return CambioPuntualAula.builder().id(id).fechaClase(fechaClase).tipoEvento(tipo).build();
    }

    private FranjasExcel.Lectura lectura(FilaFranja... filas) {
        return new FranjasExcel.Lectura(List.of(filas), List.of());
    }

    private FilaFranja fila(String sede, String docente, boolean virtual, String salon) {
        return new FilaFranja(2, sede, "2135", "DIURNA", 4, "102129C", "50", "ASIGNATURA X",
                virtual, 30, false, docente, 4, LocalTime.of(14, 0), LocalTime.of(16, 0), "PM",
                salon, "BLOQUE A - 1er Piso");
    }
}
