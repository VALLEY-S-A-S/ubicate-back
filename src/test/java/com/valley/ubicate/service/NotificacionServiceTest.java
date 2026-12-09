package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.valley.ubicate.model.Bloque;
import com.valley.ubicate.model.Espacio;
import com.valley.ubicate.model.Piso;
import com.valley.ubicate.model.Reporte;
import com.valley.ubicate.model.Sede;
import com.valley.ubicate.model.TipoAnomalia;
import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.EvidenciaReporteRepository;
import com.valley.ubicate.repository.NotificacionReporteRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.RolesUsuario;

@ExtendWith(MockitoExtension.class)
class NotificacionServiceTest {

    @Mock
    private NotificacionReporteRepository notificacionRepository;
    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private EvidenciaReporteRepository evidenciaRepository;
    @Mock
    private CorreoTransport correoTransport;

    @Mock private com.valley.ubicate.push.PushQueue pushQueue;

    @InjectMocks
    private NotificacionService service;

    @Test
    void nuevoReporteEnviaCorreoConPlantillaInstitucional() throws Exception {
        Sede sede = Sede.builder().id(1).nombre("Palmira").build();
        Bloque bloque = Bloque.builder().id(1).nombre("Bloque A").build();
        Piso piso = Piso.builder().id(1).numero(1).bloque(bloque).build();
        Espacio espacio = Espacio.builder().id(3).nombre("Aula 102").sede(sede).piso(piso).build();
        TipoAnomalia tipo = TipoAnomalia.builder().id(1).nombre("Daño de insumos").build();
        Usuario reportante = Usuario.builder().id(2).nombre("Edgar Estudiante").build();
        Usuario tecnico = Usuario.builder().id(3).nombre("Tecnico QA")
                .correoInstitucional("tecnico.qa@correounivalle.edu.co").build();
        Reporte reporte = Reporte.builder().id(10).espacio(espacio).tipoAnomalia(tipo)
                .reportadoPor(reportante).descripcion("Falta una silla")
                .creadoEn(LocalDateTime.of(2026, 11, 30, 19, 30)).build();

        when(usuarioRepository.findNotificables(1, RolesUsuario.REPORTES_ATENCION, 2))
                .thenReturn(List.of(tecnico));

        org.mockito.Mockito.doAnswer(invocation -> {
            java.util.List<com.valley.ubicate.model.NotificacionReporte> avisos = invocation.getArgument(0);
            avisos.forEach(n -> n.setId(1));
            return avisos;
        }).when(notificacionRepository).saveAllAndFlush(any());
        service.crearParaReporte(reporte);

        ArgumentCaptor<CorreoMensaje> captor = ArgumentCaptor.forClass(CorreoMensaje.class);
        verify(correoTransport).enviar(captor.capture());
        CorreoMensaje mensaje = captor.getValue();
        assertThat(mensaje.destinatario()).isEqualTo("tecnico.qa@correounivalle.edu.co");
        assertThat(mensaje.asunto()).contains("Nuevo reporte", "Daño de insumos", "Aula 102");
        assertThat(mensaje.html()).contains("Ubícate", "Nuevo reporte registrado",
                "30/11/2026 19:30", "revisa el aplicativo");
        assertThat(mensaje.html())
                .doesNotContain("Univalle")
                .doesNotContain("Universidad del Valle")
                .doesNotContain("Carrera 31A")
                .doesNotContain("Palmira, Valle del Cauca")
                .doesNotContain("Ingresar a");
        assertThat(mensaje.texto()).contains("Fecha del reporte: 30/11/2026 19:30",
                "Para atender este reporte, revisa el aplicativo Ubícate en tu teléfono móvil.");
        assertThat(mensaje.incluirLogo()).isTrue();
        verify(notificacionRepository).saveAllAndFlush(any());
    }

    @Test
    void reporteCompletadoAvisaSoloAlCreadorSiNoLoCerroElMismo() {
        Usuario creador = Usuario.builder().id(2).build();
        Usuario admin = Usuario.builder().id(1).build();

        service.notificarReporteCompletado(Reporte.builder().id(10).reportadoPor(creador).completadoPor(admin).build());
        service.notificarReporteCompletado(Reporte.builder().id(11).reportadoPor(admin).completadoPor(admin).build());

        verify(pushQueue).reporteEstado(10);
        verify(pushQueue, never()).reporteEstado(11);
    }
}
