package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.DiaHorarioResponse;
import com.valley.ubicate.dto.EspacioHorarioResponse;
import com.valley.ubicate.dto.FranjaHorariaResponse;
import com.valley.ubicate.dto.HorarioResponse;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.HorarioService;

@WebMvcTest(controllers = HorarioController.class)
@Import(SecurityConfig.class)
class HorarioControllerTest {

    private static final String CORREO_ADMIN = "admin@correounivalle.edu.co";

    private final LocalDate fecha = LocalDate.of(2026, 11, 5);

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private HorarioService horarioService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    void consultar_sinToken_retorna401Json() throws Exception {
        mockMvc.perform(get("/api/espacios/horario"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"))
                .andExpect(jsonPath("$.message").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = "estudiante@correounivalle.edu.co", roles = "ESTUDIANTE")
    void consultar_conEstudiante_retorna403Json() throws Exception {
        mockMvc.perform(get("/api/espacios/horario"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = "docente@correounivalle.edu.co", roles = "DOCENTE")
    void consultar_conDocente_retorna403Json() throws Exception {
        mockMvc.perform(get("/api/espacios/horario"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists());
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void consultar_conAdmin_retornaHorarioSemanal() throws Exception {
        when(horarioService.consultar(
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull()))
                .thenReturn(horario());

        mockMvc.perform(get("/api/espacios/horario"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sedeNombre").value("Palmira"))
                .andExpect(jsonPath("$.fechaInicioSemana").value("2026-11-02"))
                .andExpect(jsonPath("$.fechaFinSemana").value("2026-11-07"))
                .andExpect(jsonPath("$.dias[0].nombre").value("Lunes"))
                .andExpect(jsonPath("$.dias[5].nombre").value("Sábado"))
                .andExpect(jsonPath("$.franjas[0].etiqueta").value("07:00 - 08:00"))
                .andExpect(jsonPath("$.espacios[0].codigo").value("SAL-101"))
                .andExpect(jsonPath("$.espacios[0].ocupaciones[0].tipo").value("ASIGNACION"))
                .andExpect(jsonPath("$.espacios[0].ocupaciones[0].diaSemana").value(4));
    }

    @Test
    @WithMockUser(username = "administrador@correounivalle.edu.co", roles = "ADMINISTRADOR")
    void consultar_conAdministrador_retornaHorario() throws Exception {
        when(horarioService.consultar(
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull()))
                .thenReturn(horario());

        mockMvc.perform(get("/api/espacios/horario"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sedeNombre").value("Palmira"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void consultar_conFiltrosCombinados_retornaHorario() throws Exception {
        when(horarioService.consultar(
                eq(2), eq(3), eq(4), eq(5), eq("lab"), eq("Andrea"), eq("Programación"),
                eq(fecha), eq(LocalTime.of(8, 0)), eq(LocalTime.of(12, 0))))
                .thenReturn(horario());

        mockMvc.perform(get("/api/espacios/horario")
                .param("sedeId", "2")
                .param("tipoEspacioId", "3")
                .param("pisoId", "4")
                .param("bloqueId", "5")
                .param("q", "lab")
                .param("docente", "Andrea")
                .param("asignatura", "Programación")
                .param("fecha", "2026-11-05")
                .param("horaInicio", "08:00")
                .param("horaFin", "12:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.espacios").isArray());
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void consultar_rangoInvalido_retorna400ConMensaje() throws Exception {
        when(horarioService.consultar(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new IllegalArgumentException("horaInicio debe ser anterior a horaFin"));

        mockMvc.perform(get("/api/espacios/horario")
                .param("horaInicio", "10:00")
                .param("horaFin", "08:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("horaInicio debe ser anterior a horaFin"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void consultar_sinCoincidencias_retorna200ConMensaje() throws Exception {
        when(horarioService.consultar(
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull()))
                .thenReturn(HorarioResponse.builder()
                        .sedeId(2)
                        .sedeNombre("Palmira")
                        .fechaInicioSemana(LocalDate.of(2026, 11, 2))
                        .fechaFinSemana(LocalDate.of(2026, 11, 7))
                        .horaInicio(LocalTime.of(7, 0))
                        .horaFin(LocalTime.of(22, 0))
                        .dias(List.of())
                        .franjas(List.of())
                        .espacios(List.of())
                        .mensaje("No existen espacios que cumplan con los criterios seleccionados")
                        .build());

        mockMvc.perform(get("/api/espacios/horario"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.espacios").isEmpty())
                .andExpect(jsonPath("$.mensaje")
                        .value("No existen espacios que cumplan con los criterios seleccionados"));
    }

    private HorarioResponse horario() {
        FranjaHorariaResponse franja = FranjaHorariaResponse.builder()
                .horaInicio(LocalTime.of(7, 0))
                .horaFin(LocalTime.of(8, 0))
                .etiqueta("07:00 - 08:00")
                .build();

        EspacioHorarioResponse espacio = EspacioHorarioResponse.builder()
                .id(10)
                .codigo("SAL-101")
                .nombre("Salón 101")
                .estado("DISPONIBLE")
                .tipoEspacioId(1)
                .tipoEspacioNombre("Salón")
                .bloqueId(3)
                .bloqueNombre("Bloque A")
                .pisoId(4)
                .pisoNumero(1)
                .ocupaciones(List.of(com.valley.ubicate.dto.OcupacionHorarioResponse.builder()
                        .id(100)
                        .tipo("ASIGNACION")
                        .diaSemana(4)
                        .horaInicio(LocalTime.of(8, 0))
                        .horaFin(LocalTime.of(10, 0))
                        .titulo("Introducción a la Ingeniería")
                        .build()))
                .build();

        return HorarioResponse.builder()
                .sedeId(2)
                .sedeNombre("Palmira")
                .fechaInicioSemana(LocalDate.of(2026, 11, 2))
                .fechaFinSemana(LocalDate.of(2026, 11, 7))
                .horaInicio(LocalTime.of(7, 0))
                .horaFin(LocalTime.of(22, 0))
                .dias(List.of(
                        DiaHorarioResponse.builder().diaSemana(1).nombre("Lunes")
                                .fecha(LocalDate.of(2026, 11, 2)).build(),
                        DiaHorarioResponse.builder().diaSemana(2).nombre("Martes")
                                .fecha(LocalDate.of(2026, 11, 3)).build(),
                        DiaHorarioResponse.builder().diaSemana(3).nombre("Miércoles")
                                .fecha(LocalDate.of(2026, 11, 4)).build(),
                        DiaHorarioResponse.builder().diaSemana(4).nombre("Jueves")
                                .fecha(LocalDate.of(2026, 11, 5)).build(),
                        DiaHorarioResponse.builder().diaSemana(5).nombre("Viernes")
                                .fecha(LocalDate.of(2026, 11, 6)).build(),
                        DiaHorarioResponse.builder().diaSemana(6).nombre("Sábado")
                                .fecha(LocalDate.of(2026, 11, 7)).build()))
                .franjas(List.of(franja))
                .espacios(List.of(espacio))
                .build();
    }
}
