package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.AsignacionCandidatoDtos;
import com.valley.ubicate.dto.GuardarAsignacionesResponse;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.AsignacionEspacioService;

@WebMvcTest(controllers = AsignacionEspacioController.class)
@Import(SecurityConfig.class)
class AsignacionEspacioControllerTest {

    private static final String BODY = """
            {
              "crear": [{"franjaId": 15, "espacioId": 20}],
              "eliminar": [100]
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AsignacionEspacioService asignacionEspacioService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    void guardar_sinToken_retorna401Json() throws Exception {
        mockMvc.perform(put("/api/asignaciones")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = "estudiante@correounivalle.edu.co", roles = "ESTUDIANTE")
    void guardar_conEstudiante_retorna403Json() throws Exception {
        mockMvc.perform(put("/api/asignaciones")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists());
    }

    @Test
    @WithMockUser(username = "admin@correounivalle.edu.co", roles = "ADMIN")
    void guardar_conAdmin_retornaResultado() throws Exception {
        when(asignacionEspacioService.guardar(any(), eq("admin@correounivalle.edu.co")))
                .thenReturn(GuardarAsignacionesResponse.builder()
                        .creadas(1)
                        .eliminadas(1)
                        .mensaje("Cambios guardados")
                        .build());

        mockMvc.perform(put("/api/asignaciones")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creadas").value(1))
                .andExpect(jsonPath("$.eliminadas").value(1))
                .andExpect(jsonPath("$.mensaje").value("Cambios guardados"));
    }

    @Test
    @WithMockUser(username = "administrador@correounivalle.edu.co", roles = "ADMINISTRADOR")
    void guardar_conAdministrador_retornaResultado() throws Exception {
        when(asignacionEspacioService.guardar(any(),
                eq("administrador@correounivalle.edu.co")))
                .thenReturn(GuardarAsignacionesResponse.builder()
                        .creadas(1)
                        .eliminadas(0)
                        .mensaje("Cambios guardados")
                        .build());

        mockMvc.perform(put("/api/asignaciones")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.creadas").value(1));
    }

    @Test
    void candidatos_sinToken_retorna401Json() throws Exception {
        mockMvc.perform(get("/api/asignaciones/candidatos")
                .param("franjaId", "15")
                .param("sedeId", "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = "estudiante@correounivalle.edu.co", roles = "ESTUDIANTE")
    void candidatos_conEstudiante_retorna403Json() throws Exception {
        mockMvc.perform(get("/api/asignaciones/candidatos")
                .param("franjaId", "15")
                .param("sedeId", "1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists());
    }

    @Test
    @WithMockUser(username = "admin@correounivalle.edu.co", roles = "ADMIN")
    void candidatos_conAdmin_retornaClasificacion() throws Exception {
        when(asignacionEspacioService.candidatos(15, 1, "admin@correounivalle.edu.co"))
                .thenReturn(new AsignacionCandidatoDtos.Candidatos(15,
                        LocalDate.of(2026, 12, 7), 1,
                        LocalTime.of(14, 0), LocalTime.of(16, 0),
                        List.of(new AsignacionCandidatoDtos.CandidatoEspacio(
                                20, "A-102", "Aula 102", "Aula", "Bloque A", 1,
                                "SOLAPAMIENTO_ACADEMICO", List.of()))));

        mockMvc.perform(get("/api/asignaciones/candidatos")
                .param("franjaId", "15")
                .param("sedeId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.franjaId").value(15))
                .andExpect(jsonPath("$.diaSemana").value(1))
                .andExpect(jsonPath("$.candidatos.length()").value(1))
                .andExpect(jsonPath("$.candidatos[0].estado").value("SOLAPAMIENTO_ACADEMICO"))
                .andExpect(jsonPath("$.candidatos[0].nombre").value("Aula 102"));
    }
}
