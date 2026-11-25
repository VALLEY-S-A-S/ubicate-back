package com.valley.ubicate.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.HorarioSeguimientoDtos.HorarioMiosResponse;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SeguimientoRequest;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SeguimientoResponse;
import com.valley.ubicate.dto.HorarioSeguimientoDtos.SesionMia;
import com.valley.ubicate.enums.EstadoSesionHorario;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.HorarioSeguimientoService;

//@esteban moreno
//pruebas http de mis horarios: contrato de los endpoints nuevos y reglas de
//acceso (anonimo 401, rol no permitido 403 y PUT solo para estudiantes)
@WebMvcTest(controllers = HorarioSeguimientoController.class)
@Import(SecurityConfig.class)
class HorarioSeguimientoControllerTest {

    private static final String CORREO_ESTUDIANTE = "estudiante@correounivalle.edu.co";
    private static final String CORREO_DOCENTE = "docente@correounivalle.edu.co";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private HorarioSeguimientoService servicio;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    void mios_sinToken_retorna401() throws Exception {
        mockMvc.perform(get("/api/horarios/mios"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void seguimiento_sinToken_retorna401() throws Exception {
        mockMvc.perform(put("/api/horarios/seguimiento")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grupoIds\":[101]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void mios_estudiante_retornaSuHorario() throws Exception {
        when(servicio.consultarMios(eq(CORREO_ESTUDIANTE), isNull(), isNull()))
                .thenReturn(respuesta());

        mockMvc.perform(get("/api/horarios/mios")
                        .with(user(CORREO_ESTUDIANTE).roles("ESTUDIANTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diaSemana").value(5))
                .andExpect(jsonPath("$.periodo").value("2026-2"))
                .andExpect(jsonPath("$.consultadoEn").value("2026-11-20T10:30:00-05:00"))
                .andExpect(jsonPath("$.grupoIdsSeguimiento[0]").value(101))
                .andExpect(jsonPath("$.contenido[0].grupoId").value(101))
                .andExpect(jsonPath("$.contenido[0].estado").value("EN_CURSO"));

        verify(servicio).consultarMios(CORREO_ESTUDIANTE, null, null);
    }

    //@HU-25 - la fecha viaja al servidor para resolver el salón efectivo
    @Test
    void mios_conFecha_laPasaAlServicio() throws Exception {
        when(servicio.consultarMios(eq(CORREO_DOCENTE), isNull(),
                eq(java.time.LocalDate.of(2026, 12, 1))))
                .thenReturn(respuesta());

        mockMvc.perform(get("/api/horarios/mios").param("fecha", "2026-12-01")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].franjaId").value(55))
                .andExpect(jsonPath("$.fechaConsultada").value("2026-11-20"));
    }

    @Test
    void mios_docente_retornaSuHorario() throws Exception {
        when(servicio.consultarMios(eq(CORREO_DOCENTE), eq(5), isNull()))
                .thenReturn(respuesta());

        mockMvc.perform(get("/api/horarios/mios").param("diaSemana", "5")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].grupoId").value(101));
    }

    @Test
    void mios_rolNoPermitido_retorna403() throws Exception {
        mockMvc.perform(get("/api/horarios/mios")
                        .with(user("tecnico@correounivalle.edu.co").roles("TECNICO")))
                .andExpect(status().isForbidden());
    }

    @Test
    void mios_diaInvalido_retorna400() throws Exception {
        when(servicio.consultarMios(eq(CORREO_ESTUDIANTE), eq(9), isNull()))
                .thenThrow(new IllegalArgumentException("diaSemana debe estar entre 1 y 7"));

        mockMvc.perform(get("/api/horarios/mios").param("diaSemana", "9")
                        .with(user(CORREO_ESTUDIANTE).roles("ESTUDIANTE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("diaSemana debe estar entre 1 y 7"));
    }

    @Test
    void seguimiento_estudiante_guardaLaListaEnviada() throws Exception {
        when(servicio.actualizarSeguimiento(eq(CORREO_ESTUDIANTE), any(SeguimientoRequest.class)))
                .thenReturn(new SeguimientoResponse(List.of(101, 104), 2));

        mockMvc.perform(put("/api/horarios/seguimiento")
                        .with(user(CORREO_ESTUDIANTE).roles("ESTUDIANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grupoIds\":[101,104]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grupoIds[0]").value(101))
                .andExpect(jsonPath("$.grupoIds[1]").value(104))
                .andExpect(jsonPath("$.total").value(2));

        ArgumentCaptor<SeguimientoRequest> peticion = ArgumentCaptor.forClass(SeguimientoRequest.class);
        verify(servicio).actualizarSeguimiento(eq(CORREO_ESTUDIANTE), peticion.capture());
        assertThat(peticion.getValue().grupoIds()).containsExactly(101, 104);
    }

    @Test
    void seguimiento_docente_retorna403() throws Exception {
        mockMvc.perform(put("/api/horarios/seguimiento")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"grupoIds\":[101]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void seguimiento_listaInvalida_retorna400() throws Exception {
        when(servicio.actualizarSeguimiento(eq(CORREO_ESTUDIANTE), any(SeguimientoRequest.class)))
                .thenThrow(new IllegalArgumentException("grupoIds es obligatorio"));

        mockMvc.perform(put("/api/horarios/seguimiento")
                        .with(user(CORREO_ESTUDIANTE).roles("ESTUDIANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("grupoIds es obligatorio"));
    }

    private HorarioMiosResponse respuesta() {
        return new HorarioMiosResponse(5,
                java.time.LocalDate.of(2026, 11, 20),
                OffsetDateTime.of(2026, 11, 20, 10, 30, 0, 0, ZoneOffset.ofHours(-5)),
                "2026-2", List.of(101), List.of(new SesionMia(
                        101, "50", "2135-111023C-50", "MATEMÁTICAS BÁSICAS", "111023C",
                        "EDWIN LOAIZA ACUÑA", 5, "Viernes",
                        LocalTime.of(10, 0), LocalTime.of(12, 0), "AM",
                        EstadoSesionHorario.EN_CURSO, "Palmira", "109", "Bloque A", 1,
                        "PRESENCIAL", "2026-2", 55,
                        java.time.LocalDate.of(2026, 11, 20), "109", false)));
    }
}
