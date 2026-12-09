package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
import org.springframework.web.server.ResponseStatusException;

import com.valley.ubicate.dto.EvidenciaReporteResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.dto.ReporteResponse;
import com.valley.ubicate.enums.EstadoEspacio;
import com.valley.ubicate.exception.RecursoNoEncontradoException;
import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.EvidenciaReporte;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Reporte;
import com.valley.ubicate.model.Rol;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoAnomalia;
import com.valley.ubicate.model.TipoEspacio;
import com.valley.ubicate.model.UnidadElemento;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.ElementoCatalogoRepository;
import com.valley.ubicate.repository.EspacioRepository;
import com.valley.ubicate.repository.EvidenciaReporteRepository;
import com.valley.ubicate.repository.MatriculaRepository;
import com.valley.ubicate.repository.ReporteRepository;
import com.valley.ubicate.repository.TipoAnomaliaRepository;
import com.valley.ubicate.repository.UnidadElementoRepository;
import com.valley.ubicate.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class ReporteServiceTest {

    private static final String ADMIN = "admin@correounivalle.edu.co";
    private static final String LOGISTICA = "logistica@correounivalle.edu.co";
    private static final String ESTUDIANTE = "estudiante@correounivalle.edu.co";
    private static final String ASEO = "Falta de aseo";
    private static final String DANO = "Daño de insumos";

    @Mock private ReporteRepository reporteRepository;
    @Mock private EvidenciaReporteRepository evidenciaRepository;
    @Mock private TipoAnomaliaRepository tipoAnomaliaRepository;
    @Mock private EspacioRepository espacioRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private MatriculaRepository matriculaRepository;
    @Mock private UnidadElementoRepository unidadRepository;
    @Mock private ElementoCatalogoRepository elementoRepository;
    @Mock private NotificacionService notificacionService;
    @Mock private CloudinaryEvidenciaStorage evidenciaStorage;

    @InjectMocks private ReporteService reporteService;

    @Test
    void adminConsultaDetalleCompletoDeUnReporteCompletadoDeSuSede() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Usuario logistica = usuario(2, "LOGISTICA", sede, LOGISTICA, "LOG-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, logistica, sede, ASEO);

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(matriculaRepository.findProgramasByEstudianteId(3))
                .thenReturn(List.of("Ingenieria de Sistemas"));
        when(matriculaRepository.findProgramasByEstudianteId(2)).thenReturn(List.of());

        ReporteResponse response = reporteService.obtener(1, ADMIN);

        assertThat(response.getReportadoPorNombre()).isEqualTo("Estudiante");
        assertThat(response.getReportadoPorCorreo()).isEqualTo(ESTUDIANTE);
        assertThat(response.getReportadoPorCodigoInstitucional()).isEqualTo("2026001");
        assertThat(response.getReportadoPorRol()).isEqualTo("ESTUDIANTE");
        assertThat(response.getReportadoPorPrograma()).isEqualTo("Ingenieria de Sistemas");
        assertThat(response.getCompletadoPorNombre()).isEqualTo("Logistica");
        assertThat(response.getCompletadoPorCorreo()).isEqualTo(LOGISTICA);
        assertThat(response.getCompletadoPorCodigoInstitucional()).isEqualTo("LOG-2");
        assertThat(response.getCompletadoPorRol()).isEqualTo("LOGISTICA");
    }

    @Test
    void logisticaConsultaDetalleDeUnReportePendienteDeSuSede() {
        Sede sede = sede(1);
        Usuario logistica = usuario(2, "LOGISTICA", sede, LOGISTICA, "LOG-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede, ASEO);

        when(usuarioRepository.findByCorreoInstitucional(LOGISTICA)).thenReturn(Optional.of(logistica));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(matriculaRepository.findProgramasByEstudianteId(3))
                .thenReturn(List.of("Ingenieria de Sistemas"));

        ReporteResponse response = reporteService.obtener(1, LOGISTICA);

        assertThat(response.getReportadoPorNombre()).isEqualTo("Estudiante");
        assertThat(response.getReportadoPorCorreo()).isEqualTo(ESTUDIANTE);
        assertThat(response.getCompletadoPorNombre()).isNull();
        assertThat(response.getCompletadoEn()).isNull();
    }

    @Test
    void estudianteConsultaSuDetalleSinDatosPersonales() {
        Sede sede = sede(1);
        Usuario logistica = usuario(2, "LOGISTICA", sede, LOGISTICA, "LOG-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, logistica, sede, ASEO);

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
    void logisticaNoConsultaReportesDeOtraSede() {
        Sede sedeLogistica = sede(2);
        Sede sedeReporte = sede(1);
        Usuario logistica = usuario(2, "LOGISTICA", sedeLogistica, LOGISTICA, "LOG-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sedeReporte, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sedeReporte, ASEO);

        when(usuarioRepository.findByCorreoInstitucional(LOGISTICA)).thenReturn(Optional.of(logistica));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));

        assertThatThrownBy(() -> reporteService.obtener(1, LOGISTICA))
                .isInstanceOf(RecursoNoEncontradoException.class)
                .hasMessageContaining("Reporte no encontrado");
    }

    @Test
    void logisticaListaSoloReportesPendientesDeSuSede() {
        Sede sede = sede(1);
        Usuario logistica = usuario(2, "LOGISTICA", sede, LOGISTICA, "LOG-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede, ASEO);

        LocalDateTime desde = LocalDateTime.of(1970, 1, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(9999, 12, 31, 23, 59, 59);
        when(usuarioRepository.findByCorreoInstitucional(LOGISTICA)).thenReturn(Optional.of(logistica));
        when(reporteRepository.findAdministracion(eq(1), eq("PENDIENTE"), eq(desde), eq(hasta),
                eq(null), eq(null), eq(null), eq(null), eq(null), eq(null), eq(null),
                eq(PageRequest.of(0, 20))))
                .thenReturn(new PageImpl<>(List.of(reporte), PageRequest.of(0, 20), 1));

        PageResponse<ReporteResponse> response = reporteService.listarAdministracion(
                LOGISTICA, null, null, null, null, null, null, null, null, null, null, 0, 20);

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getEspacioNombre()).isEqualTo("Aula 101");
        verify(reporteRepository).findAdministracion(eq(1), eq("PENDIENTE"), eq(desde), eq(hasta),
                eq(null), eq(null), eq(null), eq(null), eq(null), eq(null), eq(null),
                eq(PageRequest.of(0, 20)));
    }

    @Test
    void logisticaNoPuedeConsultarHistorialCompletado() {
        Sede sede = sede(1);
        Usuario logistica = usuario(2, "LOGISTICA", sede, LOGISTICA, "LOG-2");

        when(usuarioRepository.findByCorreoInstitucional(LOGISTICA)).thenReturn(Optional.of(logistica));

        assertThatThrownBy(() -> reporteService.listarAdministracion(
                LOGISTICA, "COMPLETADO", null, null, null, null, null, null, null, null, null, 0, 20))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(403));
        verify(reporteRepository, never()).findAdministracion(any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void logisticaCompletaReporteDeAseo() {
        Sede sede = sede(1);
        Usuario logistica = usuario(2, "LOGISTICA", sede, LOGISTICA, "LOG-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede, ASEO);

        when(usuarioRepository.findByCorreoInstitucional(LOGISTICA)).thenReturn(Optional.of(logistica));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(reporteRepository.saveAndFlush(reporte)).thenReturn(reporte);

        ReporteResponse response = reporteService.completar(1, LOGISTICA);

        assertThat(response.getEstado()).isEqualTo("COMPLETADO");
        assertThat(response.getCompletadoPorNombre()).isEqualTo("Logistica");
        assertThat(response.getCompletadoEn()).isNotNull();
        verify(notificacionService).marcarLeidasPorReporte(1);
    }

    @Test
    void logisticaNoCompletaReportesDeOtrosTipos() {
        Sede sede = sede(1);
        Usuario logistica = usuario(2, "LOGISTICA", sede, LOGISTICA, "LOG-2");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede, DANO);

        when(usuarioRepository.findByCorreoInstitucional(LOGISTICA)).thenReturn(Optional.of(logistica));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));

        assertThatThrownBy(() -> reporteService.completar(1, LOGISTICA))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(403));
        verify(reporteRepository, never()).saveAndFlush(any());
        verify(notificacionService, never()).marcarLeidasPorReporte(any());
        verify(notificacionService, never()).notificarReporteCompletado(any());
    }

    @Test
    void adminCompletaCualquierReportePendiente() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede, DANO);

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(reporteRepository.saveAndFlush(reporte)).thenReturn(reporte);

        ReporteResponse response = reporteService.completar(1, ADMIN);

        assertThat(response.getEstado()).isEqualTo("COMPLETADO");
        assertThat(response.getCompletadoPorNombre()).isEqualTo("Administrador");
        verify(notificacionService).marcarLeidasPorReporte(1);
        verify(notificacionService).notificarReporteCompletado(reporte);
    }

    @Test
    void adminAsignaUnidadDelMismoEspacio() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede, DANO);
        UnidadElemento unidad = unidad(5, "A-101-PC-01", reporte.getEspacio());

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(unidadRepository.findById(5)).thenReturn(Optional.of(unidad));
        when(reporteRepository.saveAndFlush(reporte)).thenReturn(reporte);

        ReporteResponse response = reporteService.asignarUnidad(1, 5, ADMIN);

        assertThat(response.getUnidadId()).isEqualTo(5);
        assertThat(response.getUnidadCodigo()).isEqualTo("A-101-PC-01");
        assertThat(reporte.getUnidad()).isSameAs(unidad);
    }

    @Test
    void adminNoAsignaUnidadDeOtroEspacio() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede, DANO);
        Espacio otroEspacio = Espacio.builder()
                .id(99)
                .sede(sede)
                .codigo("B-202")
                .nombre("Aula 202")
                .build();
        UnidadElemento unidad = unidad(6, "B-202-PC-01", otroEspacio);

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(unidadRepository.findById(6)).thenReturn(Optional.of(unidad));

        assertThatThrownBy(() -> reporteService.asignarUnidad(1, 6, ADMIN))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(409));
        assertThat(reporte.getUnidad()).isNull();
        verify(reporteRepository, never()).saveAndFlush(any());
    }

    @Test
    void adminQuitaUnidadConNull() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede, DANO);
        reporte.setUnidad(unidad(5, "A-101-PC-01", reporte.getEspacio()));

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(reporteRepository.saveAndFlush(reporte)).thenReturn(reporte);

        ReporteResponse response = reporteService.asignarUnidad(1, null, ADMIN);

        assertThat(response.getUnidadId()).isNull();
        assertThat(response.getUnidadCodigo()).isNull();
        assertThat(reporte.getUnidad()).isNull();
    }

    @Test
    void elDetalleConservaLasImagenesBorradasPeroIndicaCualesSiguenDisponibles() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Reporte reporte = reporte(admin, null, sede, ASEO);
        EvidenciaReporte borrada = evidencia(10, LocalDateTime.of(2026, 12, 1, 0, 0));
        EvidenciaReporte vigente = evidencia(11, null);

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(evidenciaRepository.findByReporteIdOrderByIdAsc(1))
                .thenReturn(List.of(borrada, vigente));

        ReporteResponse response = reporteService.obtener(1, ADMIN);

        assertThat(response.isTieneEvidencia()).isTrue();
        assertThat(response.getEvidencias())
                .extracting(EvidenciaReporteResponse::disponible)
                .containsExactly(false, true);
    }

    @Test
    void elDetalleNoAnunciaEvidenciaCuandoTodasLasImagenesFueronBorradas() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Reporte reporte = reporte(admin, null, sede, ASEO);

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(evidenciaRepository.findByReporteIdOrderByIdAsc(1))
                .thenReturn(List.of(evidencia(10, LocalDateTime.of(2026, 12, 1, 0, 0))));

        ReporteResponse response = reporteService.obtener(1, ADMIN);

        assertThat(response.isTieneEvidencia()).isFalse();
        assertThat(response.getEvidencias())
                .extracting(EvidenciaReporteResponse::disponible)
                .containsExactly(false);
    }

    @Test
    void elListadoNoAnunciaEvidenciaCuandoLaUnicaImagenYaFueBorrada() {
        Sede sede = sede(1);
        Usuario estudiante = usuario(3, "ESTUDIANTE", sede, ESTUDIANTE, "2026001");
        Reporte reporte = reporte(estudiante, null, sede, ASEO);

        when(usuarioRepository.findByCorreoInstitucional(ESTUDIANTE))
                .thenReturn(Optional.of(estudiante));
        when(reporteRepository.findMisReportes(3)).thenReturn(List.of(reporte));
        when(evidenciaRepository.existsByReporteIdAndExpiradaEnIsNull(1)).thenReturn(false);

        List<ReporteResponse> reportes = reporteService.listarMisReportes(ESTUDIANTE);

        assertThat(reportes).hasSize(1);
        assertThat(reportes.get(0).isTieneEvidencia()).isFalse();
    }

    @Test
    void noEntregaLaPrimeraEvidenciaCuandoTodasLasImagenesFueronBorradas() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Reporte reporte = reporte(admin, null, sede, ASEO);

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(evidenciaRepository.findByReporteIdOrderByIdAsc(1))
                .thenReturn(List.of(evidencia(10, LocalDateTime.of(2026, 12, 1, 0, 0))));

        assertThatThrownBy(() -> reporteService.obtenerEvidencia(1, ADMIN))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(410));
        verifyNoInteractions(evidenciaStorage);
    }

    @Test
    void laPrimeraEvidenciaDisponibleSeEntregaAunqueLaAnteriorEsteBorrada() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Reporte reporte = reporte(admin, null, sede, ASEO);
        EvidenciaReporte borrada = evidencia(10, LocalDateTime.of(2026, 12, 1, 0, 0));
        EvidenciaReporte vigente = evidencia(11, null);
        EvidenciaDescargable descargable = new EvidenciaDescargable(
                new org.springframework.core.io.ByteArrayResource(new byte[]{1}),
                "image/webp", "evidencia.webp");

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(evidenciaRepository.findByReporteIdOrderByIdAsc(1))
                .thenReturn(List.of(borrada, vigente));
        when(evidenciaStorage.cargar(vigente)).thenReturn(descargable);

        assertThat(reporteService.obtenerEvidencia(1, ADMIN)).isSameAs(descargable);
        verify(evidenciaStorage).cargar(vigente);
        verify(evidenciaStorage, never()).cargar(borrada);
    }

    @Test
    void unaEvidenciaConcretaExpiradaRespondeGone() {
        Sede sede = sede(1);
        Usuario admin = usuario(1, "ADMIN", sede, ADMIN, "ADM-1");
        Reporte reporte = reporte(admin, null, sede, ASEO);

        when(usuarioRepository.findByCorreoInstitucional(ADMIN)).thenReturn(Optional.of(admin));
        when(reporteRepository.findDetallePorId(1)).thenReturn(Optional.of(reporte));
        when(evidenciaRepository.findByIdAndReporteId(10, 1))
                .thenReturn(Optional.of(evidencia(10, LocalDateTime.of(2026, 12, 1, 0, 0))));

        assertThatThrownBy(() -> reporteService.obtenerEvidencia(1, 10, ADMIN))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode().value()).isEqualTo(410));
        verifyNoInteractions(evidenciaStorage);
    }

    private EvidenciaReporte evidencia(int id, LocalDateTime expiradaEn) {
        return EvidenciaReporte.builder()
                .id(id)
                .publicId("ubicate/reportes/" + id)
                .formato("webp")
                .tipoArchivo("image/webp")
                .creadoEn(LocalDateTime.of(2026, 12, 1, 8, 0))
                .expiradaEn(expiradaEn)
                .build();
    }

    private UnidadElemento unidad(int id, String codigo, Espacio espacio) {
        return UnidadElemento.builder().id(id).codigo(codigo).espacio(espacio).build();
    }

    private Sede sede(int id) {
        return Sede.builder().id(id).nombre("Palmira").build();
    }

    private Usuario usuario(int id, String rol, Sede sede, String correo, String codigo) {
        String nombre = switch (rol) {
            case "ADMIN" -> "Administrador";
            case "LOGISTICA" -> "Logistica";
            default -> "Estudiante";
        };
        return Usuario.builder()
                .id(id)
                .nombre(nombre)
                .correoInstitucional(correo)
                .codigoInstitucional(codigo)
                .rol(Rol.builder().id(id).nombre(rol).build())
                .sede(sede)
                .build();
    }

    private Reporte reporte(Usuario reportadoPor, Usuario completadoPor, Sede sede, String tipoAnomalia) {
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
                .tipoAnomalia(TipoAnomalia.builder().id(1).nombre(tipoAnomalia).build())
                .reportadoPor(reportadoPor)
                .completadoPor(completadoPor)
                .descripcion("Falta aseo en el aula")
                .estado(completadoPor == null ? "PENDIENTE" : "COMPLETADO")
                .creadoEn(LocalDateTime.of(2026, 11, 8, 14, 35))
                .completadoEn(completadoPor == null ? null : LocalDateTime.of(2026, 11, 8, 16, 10))
                .build();
    }
}
