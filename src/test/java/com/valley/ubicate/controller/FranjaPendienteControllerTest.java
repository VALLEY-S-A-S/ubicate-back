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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.FranjaPendienteResponse;
import com.valley.ubicate.dto.FranjasPendientesResponse;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.FranjaPendienteService;

@WebMvcTest(controllers = FranjaPendienteController.class)
@Import(SecurityConfig.class)
class FranjaPendienteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private FranjaPendienteService franjaPendienteService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    void pendientes_sinToken_retorna401Json() throws Exception {
        mockMvc.perform(get("/api/franjas/pendientes"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"))
                .andExpect(jsonPath("$.message").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = "estudiante@correounivalle.edu.co", roles = "ESTUDIANTE")
    void pendientes_conEstudiante_retorna403Json() throws Exception {
        mockMvc.perform(get("/api/franjas/pendientes"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = "admin@correounivalle.edu.co", roles = "ADMIN")
    void pendientes_conAdmin_retornaFranjas() throws Exception {
        when(franjaPendienteService.consultar(
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(respuesta());

        mockMvc.perform(get("/api/franjas/pendientes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodoNombre").value("2026-2"))
                .andExpect(jsonPath("$.franjas[0].id").value(10))
                .andExpect(jsonPath("$.franjas[0].docenteNombre").value("Andrea Valle"))
                .andExpect(jsonPath("$.franjas[0].asignaturaNombre")
                        .value("Programación Orientada a Objetos"))
                .andExpect(jsonPath("$.franjas[0].grupoCodigo").value("GRP-POO-2026-2"))
                .andExpect(jsonPath("$.franjas[0].programaNombre")
                        .value("Ingeniería de Sistemas"))
                .andExpect(jsonPath("$.franjas[0].diaSemana").value(4))
                .andExpect(jsonPath("$.franjas[0].diaNombre").value("Jueves"))
                .andExpect(jsonPath("$.franjas[0].horaInicio").value("08:00:00"))
                .andExpect(jsonPath("$.franjas[0].horaFin").value("10:00:00"))
                .andExpect(jsonPath("$.franjas[0].etiqueta").value("08:00 - 10:00"))
                .andExpect(jsonPath("$.franjas[0].estado").value("PENDIENTE"));
    }

    @Test
    @WithMockUser(username = "administrador@correounivalle.edu.co", roles = "ADMINISTRADOR")
    void pendientes_conAdministradorYFiltros_retornaFranjas() throws Exception {
        when(franjaPendienteService.consultar(
                eq("Andrea"), eq("Programación"), eq("GRP"), eq("Ingeniería"),
                eq(4), eq(LocalTime.of(8, 0)), eq(LocalTime.of(12, 0))))
                .thenReturn(respuesta());

        mockMvc.perform(get("/api/franjas/pendientes")
                .param("docente", "Andrea")
                .param("asignatura", "Programación")
                .param("grupo", "GRP")
                .param("programa", "Ingeniería")
                .param("diaSemana", "4")
                .param("horaInicio", "08:00")
                .param("horaFin", "12:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.franjas").isArray());
    }

    @Test
    @WithMockUser(username = "admin@correounivalle.edu.co", roles = "ADMIN")
    void pendientes_rangoInvalido_retorna400ConMensaje() throws Exception {
        when(franjaPendienteService.consultar(
                isNull(), isNull(), isNull(), isNull(), isNull(),
                eq(LocalTime.of(12, 0)), eq(LocalTime.of(8, 0))))
                .thenThrow(new IllegalArgumentException("horaInicio debe ser anterior a horaFin"));

        mockMvc.perform(get("/api/franjas/pendientes")
                .param("horaInicio", "12:00")
                .param("horaFin", "08:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("horaInicio debe ser anterior a horaFin"));
    }

    private FranjasPendientesResponse respuesta() {
        return FranjasPendientesResponse.builder()
                .periodoId(1)
                .periodoNombre("2026-2")
                .franjas(List.of(FranjaPendienteResponse.builder()
                        .id(10)
                        .diaSemana(4)
                        .diaNombre("Jueves")
                        .horaInicio(LocalTime.of(8, 0))
                        .horaFin(LocalTime.of(10, 0))
                        .etiqueta("08:00 - 10:00")
                        .docenteId(3)
                        .docenteNombre("Andrea Valle")
                        .asignaturaId(1)
                        .asignaturaCodigo("IS-201")
                        .asignaturaNombre("Programación Orientada a Objetos")
                        .grupoId(4)
                        .grupoCodigo("GRP-POO-2026-2")
                        .programaId(2)
                        .programaNombre("Ingeniería de Sistemas")
                        .periodoId(1)
                        .periodoNombre("2026-2")
                        .estado("PENDIENTE")
                        .build()))
                .build();
    }
}
