package com.valley.ubicate.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.CambioPuntualAulaDtos.CambioResponse;
import com.valley.ubicate.dto.CambioPuntualAulaDtos.ProximaClase;
import com.valley.ubicate.dto.CambioPuntualAulaDtos.ProximasResponse;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.CambioPuntualAulaService;
import com.valley.ubicate.service.FinalizarClaseService;

//@HU-25 - contrato HTTP del cambio puntual: rol DOCENTE, códigos de error
//estables {codigo, mensaje} y fecha resuelta en el servidor.
@WebMvcTest(controllers = CambioPuntualAulaController.class)
@Import(SecurityConfig.class)
class CambioPuntualAulaControllerTest {

    private static final String CORREO_DOCENTE = "docente@correounivalle.edu.co";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CambioPuntualAulaService servicio;

    @MockBean
    private FinalizarClaseService finalizarClaseService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    void proximas_sinToken_retorna401() throws Exception {
        mockMvc.perform(get("/api/horarios/mios/proximas"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void proximas_estudiante_retorna403() throws Exception {
        mockMvc.perform(get("/api/horarios/mios/proximas")
                        .with(user("estudiante@correounivalle.edu.co").roles("ESTUDIANTE")))
                .andExpect(status().isForbidden());
    }

    @Test
    void proximas_docente_retornaLaProximaOcurrencia() throws Exception {
        when(servicio.proximas(CORREO_DOCENTE)).thenReturn(new ProximasResponse(List.of(
                new ProximaClase(55, 8, "GRP-POO", "Programación", "IS-201",
                        LocalDate.of(2026, 12, 1), 2, LocalTime.of(8, 0), LocalTime.of(10, 0),
                        101, "Aula 101", 213, "Aula 213", true))));

        mockMvc.perform(get("/api/horarios/mios/proximas")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].franjaId").value(55))
                .andExpect(jsonPath("$.contenido[0].fechaClase").value("2026-12-01"))
                .andExpect(jsonPath("$.contenido[0].salonHabitual").value("Aula 101"))
                .andExpect(jsonPath("$.contenido[0].salonEfectivo").value("Aula 213"))
                .andExpect(jsonPath("$.contenido[0].cambioPuntualActivo").value(true));
    }

    @Test
    void cambiar_estudiante_retorna403() throws Exception {
        mockMvc.perform(post("/api/horarios/mios/55/cambio-puntual")
                        .with(user("estudiante@correounivalle.edu.co").roles("ESTUDIANTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":213}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cambiar_docente_retornaElEvento() throws Exception {
        when(servicio.cambiarResponse(eq(CORREO_DOCENTE), eq(55), eq(213)))
                .thenReturn(cambio("CAMBIO", true, "El salón de la clase fue actualizado."));

        mockMvc.perform(post("/api/horarios/mios/55/cambio-puntual")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":213}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventoId").value(412))
                .andExpect(jsonPath("$.tipoEvento").value("CAMBIO"))
                .andExpect(jsonPath("$.fechaClase").value("2026-12-01"))
                .andExpect(jsonPath("$.salonEfectivo").value("Aula 213"))
                .andExpect(jsonPath("$.cambioPuntualActivo").value(true));
    }

    @Test
    void cancelar_docente_retornaLaCancelacion() throws Exception {
        when(servicio.cancelarResponse(eq(CORREO_DOCENTE), eq(55)))
                .thenReturn(cambio("CANCELACION", false, "La clase volvió a su salón habitual."));

        mockMvc.perform(post("/api/horarios/mios/55/cambio-puntual/cancelacion")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoEvento").value("CANCELACION"))
                .andExpect(jsonPath("$.salonEfectivo").value("Aula 101"))
                .andExpect(jsonPath("$.cambioPuntualActivo").value(false));
    }

    //@HU-25 - el móvil decide por `codigo`, no por el texto del mensaje
    @Test
    void cambiar_salonOcupado_responde409ConCodigoEstable() throws Exception {
        when(servicio.cambiarResponse(any(), any(), any()))
                .thenThrow(new CambioPuntualAulaException(CodigoErrorAula.SALON_NO_DISPONIBLE));

        mockMvc.perform(post("/api/horarios/mios/55/cambio-puntual")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":213}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("SALON_NO_DISPONIBLE"))
                .andExpect(jsonPath("$.mensaje").value("Salón no disponible"));
    }

    @Test
    void cambiar_claseAjena_responde403ConCodigoEstable() throws Exception {
        when(servicio.cambiarResponse(any(), any(), any()))
                .thenThrow(new CambioPuntualAulaException(CodigoErrorAula.CLASE_NO_PERTENECE_AL_DOCENTE));

        mockMvc.perform(post("/api/horarios/mios/55/cambio-puntual")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":213}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("CLASE_NO_PERTENECE_AL_DOCENTE"));
    }

    @Test
    void cambiar_sedeIncorrecta_responde422() throws Exception {
        when(servicio.cambiarResponse(any(), any(), any()))
                .thenThrow(new CambioPuntualAulaException(CodigoErrorAula.SEDE_INCORRECTA));

        mockMvc.perform(post("/api/horarios/mios/55/cambio-puntual")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":213}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("SEDE_INCORRECTA"));
    }

    @Test
    void cambiar_aSalaDeSistemas_responde409ConCodigoDeFormulario() throws Exception {
        when(servicio.cambiarResponse(any(), any(), any()))
                .thenThrow(new CambioPuntualAulaException(
                        CodigoErrorAula.REQUIERE_FORMULARIO_SALA_SISTEMAS));

        mockMvc.perform(post("/api/horarios/mios/55/cambio-puntual")
                        .with(user(CORREO_DOCENTE).roles("DOCENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":510}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("REQUIERE_FORMULARIO_SALA_SISTEMAS"));
    }

    private CambioResponse cambio(String tipo, boolean activo, String mensaje) {
        return new CambioResponse(412, tipo, 55, 8, "Programación",
                LocalDate.of(2026, 12, 1), 2, LocalTime.of(8, 0), LocalTime.of(10, 0),
                101, "Aula 101",
                activo ? 213 : 101, activo ? "Aula 213" : "Aula 101", activo, mensaje);
    }
}
