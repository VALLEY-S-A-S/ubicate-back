package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.HistorialDtos.Alcance;
import com.valley.ubicate.dto.HistorialDtos.Conteo;
import com.valley.ubicate.dto.HistorialDtos.ReservasResumen;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.HistorialService;

@WebMvcTest(HistorialController.class)
@Import(SecurityConfig.class)
class HistorialHttpTest {

    @Autowired MockMvc mvc;
    @MockBean HistorialService service;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService users;
    @MockBean UsuarioRepository repository;

    @Test
    void anonimoNoPuedeConsultarNiExportar() throws Exception {
        mvc.perform(get("/api/historial/reservas")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/historial/reportes")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/historial/reservas/export")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/historial/reportes/export")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void rolesNoAdministrativosNoPuedenConsultar() throws Exception {
        for (String rol : List.of("ESTUDIANTE", "DOCENTE", "TECNICO", "LOGISTICA", "PERSONAL")) {
            var actor = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                    .user("actor").roles(rol);
            mvc.perform(get("/api/historial/reservas").with(actor)).andExpect(status().isForbidden());
            mvc.perform(get("/api/historial/reservas/export").with(actor)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "admin@correounivalle.edu.co", roles = "ADMIN")
    void administradorConsultaReservasConFiltros() throws Exception {
        when(service.reservas(anyString(), any(), any(), any(), any())).thenReturn(new ReservasResumen(
                java.time.LocalDate.of(2026, 1, 1), java.time.LocalDate.of(2026, 1, 31),
                12, 2, 1, 30.5, List.of(), List.of(), List.of(), List.of(new Conteo("CONFIRMADA", 10)),
                List.of(), List.of(), List.of()));
        mvc.perform(get("/api/historial/reservas?desde=2026-01-01&hasta=2026-01-31&estado=CONFIRMADA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(12))
                .andExpect(jsonPath("$.porEstado[0].etiqueta").value("CONFIRMADA"));
        verify(service).reservas(eq("admin@correounivalle.edu.co"),
                eq(java.time.LocalDate.of(2026, 1, 1)), eq(java.time.LocalDate.of(2026, 1, 31)),
                eq(null), eq("CONFIRMADA"));
    }

    @Test
    @WithMockUser(username = "admin@correounivalle.edu.co", roles = "ADMINISTRADOR")
    void exportacionDevuelveExcelComoAdjunto() throws Exception {
        when(service.exportarReportes(anyString(), any(), any(), any(), any(), any(Alcance.class)))
                .thenReturn(new byte[]{1, 2, 3});
        mvc.perform(get("/api/historial/reportes/export?alcance=DETALLE"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("historial-reportes-")))
                .andExpect(content().contentType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    @Test
    @WithMockUser(username = "admin@correounivalle.edu.co", roles = "ADMIN")
    void alcanceInvalidoSeRechaza() throws Exception {
        mvc.perform(get("/api/historial/reservas/export?alcance=NADA"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
