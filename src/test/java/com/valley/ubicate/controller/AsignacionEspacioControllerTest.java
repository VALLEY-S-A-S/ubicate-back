package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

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
}
