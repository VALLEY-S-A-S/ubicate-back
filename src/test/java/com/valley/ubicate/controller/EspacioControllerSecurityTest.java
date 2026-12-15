package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.BloqueResponse;
import com.valley.ubicate.dto.EspacioRequest;
import com.valley.ubicate.dto.EspacioResponse;
import com.valley.ubicate.dto.PageResponse;
import com.valley.ubicate.exception.EspacioDuplicadoException;
import com.valley.ubicate.exception.SolicitudEspacioInvalidaException;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.EspacioFiltroService;
import com.valley.ubicate.service.EspacioService;

@WebMvcTest(controllers = {EspacioController.class, EspacioFiltroController.class})
@Import(SecurityConfig.class)
class EspacioControllerSecurityTest {

    private static final String CORREO_ADMIN = "admin@correounivalle.edu.co";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private EspacioService espacioService;

    @MockBean
    private EspacioFiltroService espacioFiltroService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    void crear_sinToken_retorna401Json() throws Exception {
        mockMvc.perform(post("/api/espacios")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-101\",\"nombre\":\"Salón 101\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"))
                .andExpect(jsonPath("$.message").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = "estudiante@correounivalle.edu.co", roles = "ESTUDIANTE")
    void crear_conEstudiante_retorna403Json() throws Exception {
        mockMvc.perform(post("/api/espacios")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-101\",\"nombre\":\"Salón 101\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_conAdmin_retorna201() throws Exception {
        when(espacioService.crear(any(EspacioRequest.class), eq(CORREO_ADMIN)))
                .thenReturn(EspacioResponse.builder()
                        .id(1)
                        .codigo("SAL-101")
                        .nombre("Salón 101")
                        .estado("DISPONIBLE")
                        .sedeId(2)
                        .sedeNombre("Palmira")
                        .tipoEspacioId(1)
                        .tipoEspacioNombre("Salón")
                        .build());

        mockMvc.perform(post("/api/espacios")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-101\",\"nombre\":\"Salón 101\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.codigo").value("SAL-101"))
                .andExpect(jsonPath("$.estado").value("DISPONIBLE"))
                .andExpect(jsonPath("$.sedeId").value(2));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_camposInvalidos_retorna400ConErroresYMessage() throws Exception {
        mockMvc.perform(post("/api/espacios")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":null,\"codigo\":\"   \",\"nombre\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.tipoEspacioId").value("Este campo es obligatorio"))
                .andExpect(jsonPath("$.errors.codigo").value("Este campo es obligatorio"))
                .andExpect(jsonPath("$.errors.nombre").value("Este campo es obligatorio"))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_soloBloque_retorna400ConErroresYMessage() throws Exception {
        when(espacioService.crear(any(EspacioRequest.class), eq(CORREO_ADMIN)))
                .thenThrow(new SolicitudEspacioInvalidaException(
                        "piso", "Debes indicar bloque y piso juntos"));

        mockMvc.perform(post("/api/espacios")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-101\",\"nombre\":\"Salón 101\",\"bloqueId\":3}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.piso").value("Debes indicar bloque y piso juntos"))
                .andExpect(jsonPath("$.message").value("Debes indicar bloque y piso juntos"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_duplicado_retorna409ConErroresYMessage() throws Exception {
        when(espacioService.crear(any(EspacioRequest.class), eq(CORREO_ADMIN)))
                .thenThrow(new EspacioDuplicadoException());

        mockMvc.perform(post("/api/espacios")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-101\",\"nombre\":\"Salón 101\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.codigo")
                        .value("Ya existe un espacio con ese código en esta sede"))
                .andExpect(jsonPath("$.message")
                        .value("Ya existe un espacio con ese código en esta sede"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_pisoDecimal_retorna400ConMensajeDeEntero() throws Exception {
        mockMvc.perform(post("/api/espacios")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-101\",\"nombre\":\"Salón 101\",\"bloqueId\":3,\"piso\":2.5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.piso").value("El piso debe ser un número entero"))
                .andExpect(jsonPath("$.message").value("El piso debe ser un número entero"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_pisoTexto_retorna400ConMensajeDeEntero() throws Exception {
        mockMvc.perform(post("/api/espacios")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-101\",\"nombre\":\"Salón 101\",\"bloqueId\":3,\"piso\":\"dos\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.piso").value("El piso debe ser un número entero"))
                .andExpect(jsonPath("$.message").value("El piso debe ser un número entero"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void editar_conAdmin_retorna200() throws Exception {
        when(espacioService.editar(eq(1), any(EspacioRequest.class), eq(CORREO_ADMIN)))
                .thenReturn(EspacioResponse.builder().id(1).codigo("SAL-102").nombre("Salón 102").build());

        mockMvc.perform(put("/api/espacios/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-102\",\"nombre\":\"Salón 102\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("SAL-102"));
    }

    @Test
    void editar_sinToken_retorna401Json() throws Exception {
        mockMvc.perform(put("/api/espacios/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-102\",\"nombre\":\"Salón 102\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = "estudiante@correounivalle.edu.co", roles = "ESTUDIANTE")
    void editar_conEstudiante_retorna403Json() throws Exception {
        mockMvc.perform(put("/api/espacios/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipoEspacioId\":1,\"codigo\":\"SAL-102\",\"nombre\":\"Salón 102\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists());
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void cambiarEstado_conAdmin_retorna200() throws Exception {
        when(espacioService.cambiarEstado(eq(1), eq("DESHABILITADO"), eq(CORREO_ADMIN)))
                .thenReturn(EspacioResponse.builder().id(1).codigo("SAL-101").estado("DESHABILITADO").build());

        mockMvc.perform(patch("/api/espacios/1/estado")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"DESHABILITADO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("DESHABILITADO"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void cambiarEstado_valorInvalido_retorna400() throws Exception {
        when(espacioService.cambiarEstado(eq(1), eq("ROTO"), eq(CORREO_ADMIN)))
                .thenThrow(new SolicitudEspacioInvalidaException(
                        "estado", "El estado debe ser DISPONIBLE o DESHABILITADO"));

        mockMvc.perform(patch("/api/espacios/1/estado")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"ROTO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.estado")
                        .value("El estado debe ser DISPONIBLE o DESHABILITADO"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void eliminar_conAdmin_retorna204() throws Exception {
        mockMvc.perform(delete("/api/espacios/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void eliminar_sinToken_retorna401Json() throws Exception {
        mockMvc.perform(delete("/api/espacios/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = "estudiante@correounivalle.edu.co", roles = "ESTUDIANTE")
    void eliminar_conEstudiante_retorna403Json() throws Exception {
        mockMvc.perform(delete("/api/espacios/1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists());
    }

    @Test
    void listarEspacios_sinToken_sigueSiendoPublico() throws Exception {
        when(espacioService.listar(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), any(Pageable.class), eq(false)))
                .thenReturn(PageResponse.<EspacioResponse>builder()
                        .content(List.of(EspacioResponse.builder().id(1).codigo("SAL-101").build()))
                        .page(0)
                        .size(20)
                        .totalElements(1)
                        .totalPages(1)
                        .build());

        mockMvc.perform(get("/api/espacios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].codigo").value("SAL-101"));
    }

    @Test
    void listarEspacios_soloDisponibles_reenviaParametroAlServicio() throws Exception {
        when(espacioService.listar(isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), any(Pageable.class), eq(true)))
                .thenReturn(PageResponse.<EspacioResponse>builder()
                        .content(List.of(EspacioResponse.builder().id(2).codigo("SAL-102")
                                .disponible(true).build()))
                        .page(0)
                        .size(20)
                        .totalElements(1)
                        .totalPages(1)
                        .build());

        mockMvc.perform(get("/api/espacios").param("soloDisponibles", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].codigo").value("SAL-102"))
                .andExpect(jsonPath("$.content[0].disponible").value(true));
    }

    @Test
    void listarBloquesFiltro_sinToken_sigueSiendoPublico() throws Exception {
        when(espacioFiltroService.listarBloques(isNull()))
                .thenReturn(List.of(new BloqueResponse(1, "A", 2)));

        mockMvc.perform(get("/api/espacios/bloques"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].nombre").value("A"));
    }
}
