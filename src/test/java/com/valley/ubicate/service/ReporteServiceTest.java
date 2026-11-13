package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.dto.ReporteResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Reporte;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoAnomalia;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.ElementoCatalogoRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.EvidenciaReporteRepository;
import com.valley.ubicate.repository.InventarioEspacioRepository;
import com.valley.ubicate.repository.MatriculaRepository;
import com.valley.ubicate.repository.ReporteRepository;
import com.valley.ubicate.repository.TipoAnomaliaRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class ReporteServiceTest {

    private static final String TECNICO = "tecnico@correounivalle.edu.co";
    private static final String ESTUDIANTE = "estudiante@correounivalle.edu.co";

    @Mock private ReporteRepository reporteRepository;
    @Mock private EvidenciaReporteRepository evidenciaRepository;
    @Mock private TipoAnomaliaRepository tipoAnomaliaRepository;
    @Mock private EspacioRepository espacioRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private MatriculaRepository matriculaRepository;
    @Mock private InventarioEspacioRepository inventarioRepository;
    @Mock private ElementoCatalogoRepository elementoRepository;
    @Mock private NotificacionService notificacionService;
    @Mock private ReporteEvidenciaStorage evidenciaStorage;

    @InjectMocks private ReporteService reporteService;

    @Test
    void tecnicoConsultaDetalleCompletoDeUnReporteDeSuSede() {
        Sede sede = sede(1);
        Usuario tecnico = usuario(2, "TECNICO", sede, TECNICO, "TEC-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, tecnico, sede);

        when(usuarioRepository.findByCorreoInstitucional(TECNICO)).thenReturn(Optional.of(tecnico));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(matriculaRepository.findProgramasByEstudianteId(3))
                .thenReturn(List.of("Ingenieria de Sistemas"));
        when(matriculaRepository.findProgramasByEstudianteId(2)).thenReturn(List.of());

        ReporteResponse response = reporteService.obtener(1, TECNICO);

        assertThat(response.getReportadoPorNombre()).isEqualTo("Estudiante");
        assertThat(response.getReportadoPorCorreo()).isEqualTo(ESTUDIANTE);
        assertThat(response.getReportadoPorCodigoInstitucional()).isEqualTo("2026001");
        assertThat(response.getReportadoPorRol()).isEqualTo("ESTUDIANTE");
        assertThat(response.getReportadoPorPrograma()).isEqualTo("Ingenieria de Sistemas");
        assertThat(response.getCompletadoPorNombre()).isEqualTo("Tecnico");
        assertThat(response.getCompletadoPorCorreo()).isEqualTo(TECNICO);
        assertThat(response.getCompletadoPorCodigoInstitucional()).isEqualTo("TEC-2");
        assertThat(response.getCompletadoPorRol()).isEqualTo("TECNICO");
    }

    @Test
    void estudianteConsultaSuDetalleSinDatosPersonales() {
        Sede sede = sede(1);
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Usuario tecnico = usuario(2, "TECNICO", sede, TECNICO, "TEC-2");
        Reporte reporte = reporte(estudiante, tecnico, sede);

        when(usuarioRepository.findByCorreoInstitucional(ESTUDIANTE)).thenReturn(Optional.of(estudiante));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));

        ReporteResponse response = reporteService.obtener(1, ESTUDIANTE);

        assertThat(response.getEspacioNombre()).isEqualTo("Aula 101");
        assertThat(response.getCompletadoEn()).isNotNull();
        assertThat(response.getReportadoPorNombre()).isNull();
        assertThat(response.getReportadoPorCorreo()).isNull();
        assertThat(response.getReportadoPorCodigoInstitucional()).isNull();
        assertThat(response.getReportadoPorRol()).isNull();
        assertThat(response.getReportadoPorPrograma()).isNull();
        assertThat(response.getCompletadoPorNombre()).isNull();
        assertThat(response.getCompletadoPorCorreo()).isNull();
        assertThat(response.getCompletadoPorCodigoInstitucional()).isNull();
        assertThat(response.getCompletadoPorRol()).isNull();
        verify(matriculaRepository, never()).findProgramasByEstudianteId(any());
    }

    @Test
    void tecnicoNoConsultaReportesDeOtraSede() {
        Sede sedeTecnico = sede(2);
        Sede sedeReporte = sede(1);
        Usuario tecnico = usuario(2, "TECNICO", sedeTecnico, TECNICO, "TEC-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sedeReporte, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sedeReporte);

        when(usuarioRepository.findByCorreoInstitucional(TECNICO)).thenReturn(Optional.of(tecnico));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));

        assertThatThrownBy(() -> reporteService.obtener(1, TECNICO))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("Reporte no encontrado");
    }

    @Test
    void tecnicoListaElHistorialDeSuSede() {
        Sede sede = sede(1);
        Usuario tecnico = usuario(2, "TECNICO", sede, TECNICO, "TEC-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede);

        LocalDateTime desde = LocalDateTime.of(1970, 1, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(9999, 12, 31, 23, 59, 59);
        when(usuarioRepository.findByCorreoInstitucional(TECNICO)).thenReturn(Optional.of(tecnico));
        when(reporteRepository.findAdministracion(eq(1), eq(null), eq(desde), eq(hasta),
                eq(null), eq(null), eq(null), eq(null), eq(null), eq(null), eq(null),
                eq(PageRequest.of(0, 20))))
                .thenReturn(new PageImpl<>(List.of(reporte), PageRequest.of(0, 20), 1));

        PageResponse<ReporteResponse> response = reporteService.listarAdministracion(
                TECNICO, null, null, null, null, null, null, null, null, null, null, 0, 20);

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getEspacioNombre()).isEqualTo("Aula 101");
        verify(reporteRepository).findAdministracion(eq(1), eq(null), eq(desde), eq(hasta),
                eq(null), eq(null), eq(null), eq(null), eq(null), eq(null), eq(null),
                eq(PageRequest.of(0, 20)));
    }

    @Test
    void filtraElHistorialPorUbicacionExacta() {
        Sede sede = sede(1);
        Usuario tecnico = usuario(2, "TECNICO", sede, TECNICO, "TEC-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede);

        LocalDateTime desde = LocalDateTime.of(1970, 1, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(9999, 12, 31, 23, 59, 59);
        when(usuarioRepository.findByCorreoInstitucional(TECNICO)).thenReturn(Optional.of(tecnico));
        when(reporteRepository.findAdministracion(eq(1), eq(null), eq(desde), eq(hasta),
                eq(null), eq(null), eq(null), eq(null), eq(10), eq(2), eq(3),
                eq(PageRequest.of(0, 20))))
                .thenReturn(new PageImpl<>(List.of(reporte), PageRequest.of(0, 20), 1));

        PageResponse<ReporteResponse> response = reporteService.listarAdministracion(
                TECNICO, null, null, null, null, null, null, null, 10, 2, 3, 0, 20);

        assertThat(response.getContent()).hasSize(1);
        verify(reporteRepository).findAdministracion(eq(1), eq(null), eq(desde), eq(hasta),
                eq(null), eq(null), eq(null), eq(null), eq(10), eq(2), eq(3),
                eq(PageRequest.of(0, 20)));
    }

    private Sede sede(int id) {
        return Sede.builder().id(id).nombre("Palmira").build();
    }

    private Usuario usuario(int id, String rol, Sede sede, String correo, String codigo) {
        return Usuario.builder()
                .id(id)
                .nombre(rol.equals("TECNICO") ? "Tecnico" : "Estudiante")
                .correoInstitucional(correo)
                .codigoInstitucional(codigo)
                .rol(Rol.builder().id(id).nombre(rol).build())
                .sede(sede)
                .build();
    }

    private Reporte reporte(Usuario reportadoPor, Usuario completadoPor, Sede sede) {
        Bloque bloque = Bloque.builder().id(1).nombre("Bloque A").sede(sede).build();
        Piso piso = Piso.builder().id(1).numero(1).bloque(bloque).build();
        Espacio espacio = Espacio.builder()
                .id(10)
                .sede(sede)
                .piso(piso)
                .tipoEspacio(TipoEspacio.builder().id(1).nombre("Salon").build())
                .codigo("A-101")
                .nombre("Aula 101")
                .estado(EstadoEspacio.DISPONIBLE)
                .build();

        return Reporte.builder()
                .id(1)
                .espacio(espacio)
                .tipoAnomalia(TipoAnomalia.builder().id(1).nombre("Falta de aseo").build())
                .reportadoPor(reportadoPor)
                .completadoPor(completadoPor)
                .descripcion("Falta aseo en el aula")
                .estado(completadoPor == null ? "PENDIENTE" : "COMPLETADO")
                .creadoEn(LocalDateTime.of(2026, 11, 8, 14, 35))
                .completadoEn(completadoPor == null ? null : LocalDateTime.of(2026, 11, 8, 16, 10))
                .build();
    }
}
