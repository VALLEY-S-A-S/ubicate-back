package com.valley.ubicate.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.model.PeriodoAcademico;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.PeriodoAcademicoService;

@WebMvcTest(controllers = PeriodoAcademicoController.class)
@Import(SecurityConfig.class)
class PeriodoAcademicoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PeriodoAcademicoService periodoAcademicoService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    void actual_sinToken_retorna200() throws Exception {
        when(periodoAcademicoService.obtenerActual()).thenReturn(PeriodoAcademico.builder()
                .id(2)
                .nombre("2026-2")
                .fechaInicio(LocalDate.of(2026, 8, 1))
                .fechaFin(LocalDate.of(2026, 12, 15))
                .build());

        mockMvc.perform(get("/api/periodos-academicos/actual"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("2026-2"))
                .andExpect(jsonPath("$.fechaInicio").value("2026-08-01"))
                .andExpect(jsonPath("$.fechaFin").value("2026-12-15"));
    }
}
