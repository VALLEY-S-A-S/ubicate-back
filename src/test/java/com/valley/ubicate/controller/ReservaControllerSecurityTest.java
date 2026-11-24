package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.ReservaRequest;
import com.valley.ubicate.dto.ReservaResponse;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.ReservaService;

@WebMvcTest(controllers = ReservaController.class)
@Import(SecurityConfig.class)
// @juan david - pruebas de seguridad y roles del controller de reservas.
class ReservaControllerSecurityTest {

    private static final String CORREO = "estudiante@correounivalle.edu.co";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ReservaService reservaService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    void crear_sinToken_retorna401() throws Exception {
        mockMvc.perform(post("/api/reservas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bodyReserva()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"))
                .andExpect(jsonPath("$.message").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = CORREO, roles = "ESTUDIANTE")
    void crear_autenticado_retorna201() throws Exception {
        when(reservaService.crear(any(ReservaRequest.class), eq(CORREO)))
                .thenReturn(ReservaResponse.builder()
                        .id(5)
                        .espacioId(10)
                        .espacioNombre("Salón 301")
                        .estado("CONFIRMADA")
                        .build());

        mockMvc.perform(post("/api/reservas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bodyReserva()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.espacioNombre").value("Salón 301"))
                .andExpect(jsonPath("$.estado").value("CONFIRMADA"));
    }

    @Test
    @WithMockUser(username = CORREO, roles = "ADMIN")
    void crear_conAdmin_retorna201() throws Exception {
        when(reservaService.crear(any(ReservaRequest.class), eq(CORREO)))
                .thenReturn(ReservaResponse.builder().id(6).estado("CONFIRMADA").build());

        mockMvc.perform(post("/api/reservas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bodyReserva()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(6));
    }

    @Test
    @WithMockUser(username = CORREO, roles = "DOCENTE")
    void crear_conDocente_retorna201() throws Exception {
        when(reservaService.crear(any(ReservaRequest.class), eq(CORREO)))
                .thenReturn(ReservaResponse.builder().id(7).estado("CONFIRMADA").build());

        mockMvc.perform(post("/api/reservas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bodyReserva()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7));
    }

    @Test
    @WithMockUser(username = CORREO, roles = "INVITADO")
    void crear_conRolNoPermitido_retorna403() throws Exception {
        mockMvc.perform(post("/api/reservas")
                .contentType(MediaType.APPLICATION_JSON)
                .content(bodyReserva()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists());
    }

    @Test
    void listarMisReservas_sinToken_retorna401() throws Exception {
        mockMvc.perform(get("/api/reservas/mis-reservas"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cancelar_sinToken_retorna401() throws Exception {
        mockMvc.perform(patch("/api/reservas/7/cancelar"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void liberar_sinToken_retorna401() throws Exception {
        mockMvc.perform(patch("/api/reservas/7/liberar"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = CORREO, roles = "ESTUDIANTE")
    void listarMisReservas_retorna200() throws Exception {
        when(reservaService.listarMisReservas(CORREO))
                .thenReturn(List.of(ReservaResponse.builder().id(7).estado("CONFIRMADA").build()));

        mockMvc.perform(get("/api/reservas/mis-reservas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].estado").value("CONFIRMADA"));
    }

    @Test
    @WithMockUser(username = CORREO, roles = "ESTUDIANTE")
    void cancelar_retorna200() throws Exception {
        when(reservaService.cancelar(7, CORREO))
                .thenReturn(ReservaResponse.builder().id(7).estado("CANCELADA").build());

        mockMvc.perform(patch("/api/reservas/7/cancelar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.estado").value("CANCELADA"));
    }

    @Test
    @WithMockUser(username = CORREO, roles = "ESTUDIANTE")
    void liberar_retorna200() throws Exception {
        when(reservaService.liberar(7, CORREO))
                .thenReturn(ReservaResponse.builder().id(7).estado("LIBERADA").build());

        mockMvc.perform(patch("/api/reservas/7/liberar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.estado").value("LIBERADA"));
    }

    private String bodyReserva() {
        return """
                {
                  "espacioId": 10,
                  "fecha": "%s",
                  "horaInicio": "07:00",
                  "horaFin": "10:00",
                  "descripcionEvento": "Clase de prueba"
                }
                """.formatted(LocalDate.now().plusDays(2));
    }
}
