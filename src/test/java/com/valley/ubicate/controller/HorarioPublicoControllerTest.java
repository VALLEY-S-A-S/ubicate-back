package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.HorarioPublicoDtos.Clase;
import com.valley.ubicate.dto.HorarioPublicoDtos.Respuesta;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.HorarioPublicoService;

@WebMvcTest(controllers = HorarioPublicoController.class)
@Import(SecurityConfig.class)
class HorarioPublicoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private HorarioPublicoService servicio;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    void consultar_sinToken_retornaHorarioPublico() throws Exception {
        when(servicio.consultar(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(respuesta());

        mockMvc.perform(get("/api/horarios/publicos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].asignatura").value("MATEMÁTICAS BÁSICAS"))
                .andExpect(jsonPath("$.contenido[0].grupoId").value(42))
                .andExpect(jsonPath("$.contenido[0].grupo").value("50"))
                .andExpect(jsonPath("$.contenido[0].docente").value("EDWIN LOAIZA ACUÑA"))
                .andExpect(jsonPath("$.contenido[0].diaNombre").value("Lunes"))
                .andExpect(jsonPath("$.contenido[0].salon").value("109"))
                .andExpect(jsonPath("$.contenido[0].bloque").value("Bloque A"))
                .andExpect(jsonPath("$.contenido[0].piso").value(1))
                .andExpect(jsonPath("$.contenido[0].franjaId").value(55));
    }

    @Test
    void consultar_conFiltros_losPasaAlServicio() throws Exception {
        when(servicio.consultar(eq("loaiza"), eq("matemáticas"), eq(3), eq(true), isNull(),
                eq(1), eq(20)))
                .thenReturn(respuesta());

        mockMvc.perform(get("/api/horarios/publicos")
                        .param("docente", "loaiza")
                        .param("asignatura", "matemáticas")
                        .param("diaSemana", "3")
                        .param("hoy", "true")
                        .param("page", "1")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isArray());
    }

    @Test
    void consultar_diaInvalido_retorna400() throws Exception {
        when(servicio.consultar(isNull(), isNull(), eq(9), isNull(), isNull(), isNull(), isNull()))
                .thenThrow(new IllegalArgumentException("diaSemana debe estar entre 1 y 7"));

        mockMvc.perform(get("/api/horarios/publicos").param("diaSemana", "9"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("diaSemana debe estar entre 1 y 7"));
    }

    private Respuesta respuesta() {
        return new Respuesta(List.of(new Clase(
                1, "Lunes", LocalTime.of(7, 0), LocalTime.of(9, 0), "AM",
                "MATEMÁTICAS BÁSICAS", "111023C", 42, "50", "2135-111023C-50",
                "EDWIN LOAIZA ACUÑA", "Palmira", "109", "Bloque A", 1,
                "PRESENCIAL", "2026-2", 55, null, "109", false)), 0, 50, 1, 1, null);
    }
}
