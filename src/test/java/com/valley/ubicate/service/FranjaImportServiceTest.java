package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.valley.ubicate.dto.FranjaImportDtos.FilaFranja;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import com.valley.ubicate.model.Asignatura;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.Grupo;
import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.model.Programa;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.AsignacionEspacioRepository;
import com.valley.ubicate.repository.AsignaturaRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.FranjaAcademicaRepository;
import com.valley.ubicate.repository.GrupoRepository;
import com.valley.ubicate.repository.ProgramaRepository;
import com.valley.ubicate.repository.SedeRepository;
import com.valley.ubicate.repository.TipoEspacioRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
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
    @Mock EspacioRepository espacios;
    @Mock TipoEspacioRepository tipos;
    @Mock AsignacionEspacioRepository asignaciones;
    @Mock PeriodoAcademicoService periodoService;
    @InjectMocks FranjaImportService service;

    private final Usuario admin = Usuario.builder()
            .rol(Rol.builder().nombre("ADMIN").build())
            .estadoUsuario(EstadoUsuario.VERIFICADO)
            .requiereDefinirContrasenia(false)
            .build();

    @Test
    void importar_docenteNoRegistrado_lanza() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(List.of(fila("PALMIRA", "DOCENTE X", false, "109")));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(Sede.builder().nombre("Palmira").build()));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of());
        when(tipos.findAll()).thenReturn(List.of(TipoEspacio.builder().nombre("Salón").build()));

        assertThatThrownBy(() -> service.importar("a@correounivalle.edu.co", archivo))
                .isInstanceOf(ImportacionInvalidaException.class);
        verify(programas, never()).save(any());
    }

    @Test
    void importar_salonVacio_creaProgramaYDejaSinSalon() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(List.of(fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "")));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(Sede.builder().nombre("Palmira").build()));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(tipos.findAll()).thenReturn(List.of(TipoEspacio.builder().nombre("Salón").build()));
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
        verify(programas).save(any(Programa.class));
        verify(espacios, never()).save(any());
        verify(asignaciones, never()).save(any());
    }

    @Test
    void importar_salonOcupado_lanza() {
        var archivo = new MockMultipartFile("archivo", "f.xlsx", null, new byte[] {1});
        var docente = Usuario.builder().nombre("DIEGO MARIA ESCOBAR RIVERO").build();
        var espacio = Espacio.builder().id(5).build();
        when(usuarios.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(admin));
        when(excel.leer(archivo)).thenReturn(List.of(fila("PALMIRA", "DIEGO MARIA ESCOBAR RIVERO", false, "109")));
        when(periodoService.obtenerActual()).thenReturn(periodo());
        when(sedes.findAll()).thenReturn(List.of(Sede.builder().nombre("Palmira").build()));
        when(usuarios.findByRolNombre("DOCENTE")).thenReturn(List.of(docente));
        when(tipos.findAll()).thenReturn(List.of(TipoEspacio.builder().nombre("Salón").build()));
        when(programas.findByCodigo("2135")).thenReturn(Optional.empty());
        when(programas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(asignaturas.findByCodigo("102129C")).thenReturn(Optional.empty());
        when(asignaturas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupos.findByCodigo(anyString())).thenReturn(Optional.empty());
        when(grupos.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(franjas.findByGrupoIdAndDiaSemanaAndHoraInicioAndHoraFin(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(franjas.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(espacios.findBySedeIdAndCodigo(null, "109")).thenReturn(Optional.of(espacio));
        when(asignaciones.existsByFranjaId(any())).thenReturn(false);
        when(asignaciones.findEspaciosOcupadosPorAsignacion(eq(List.of(5)), any(), any(), any(), any()))
                .thenReturn(List.of(5));

        assertThatThrownBy(() -> service.importar("a@correounivalle.edu.co", archivo))
                .isInstanceOf(ImportacionInvalidaException.class);
        verify(asignaciones, never()).save(any());
    }

    private PeriodoAcademico periodo() {
        return PeriodoAcademico.builder().nombre("2026-2")
                .fechaInicio(LocalDate.of(2026, 8, 1)).fechaFin(LocalDate.of(2026, 12, 15)).build();
    }

    private FilaFranja fila(String sede, String docente, boolean virtual, String salon) {
        return new FilaFranja(2, sede, "2135", "DIURNA", 4, "102129C", "ASIGNATURA X",
                virtual, 30, false, docente, 4, LocalTime.of(14, 0), LocalTime.of(16, 0), "PM", salon);
    }
}
