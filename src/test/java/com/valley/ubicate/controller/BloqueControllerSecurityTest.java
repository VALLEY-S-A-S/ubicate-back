package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.valley.ubicate.dto.BloqueAdminResponse;
import com.valley.ubicate.dto.BloqueRequest;
import com.valley.ubicate.dto.BloqueResponse;
import com.valley.ubicate.exception.AdminSinSedeException;
import com.valley.ubicate.exception.BloqueDuplicadoException;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.CustomUserDetailsService;
import com.valley.ubicate.security.JwtService;
import com.valley.ubicate.security.SecurityConfig;
import com.valley.ubicate.service.AuthService;
import com.valley.ubicate.service.BloqueService;
import com.valley.ubicate.service.EspacioFiltroService;

@WebMvcTest(controllers = {BloqueController.class, EspacioFiltroController.class, AuthController.class})
@Import(SecurityConfig.class)
class BloqueControllerSecurityTest {

    private static final String CORREO_ADMIN = "admin@correounivalle.edu.co";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BloqueService bloqueService;

    @MockBean
    private EspacioFiltroService espacioFiltroService;

    @MockBean
    private AuthService authService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private CustomUserDetailsService customUserDetailsService;

    @MockBean
    private UsuarioRepository usuarioRepository;

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void listar_conAdmin_retorna200() throws Exception {
        when(bloqueService.listar(CORREO_ADMIN))
                .thenReturn(List.of(BloqueAdminResponse.builder().id(1).nombre("A").pisos(2).build()));

        mockMvc.perform(get("/api/bloques"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].nombre").value("A"))
                .andExpect(jsonPath("$[0].pisos").value(2))
                .andExpect(jsonPath("$[0].sedeId").doesNotExist());
    }

    @Test
    void listar_sinToken_retorna401Json() throws Exception {
        mockMvc.perform(get("/api/bloques"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"))
                .andExpect(jsonPath("$.message").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = "estudiante@correounivalle.edu.co", roles = "ESTUDIANTE")
    void listar_conEstudiante_retorna403Json() throws Exception {
        mockMvc.perform(get("/api/bloques"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").value("No tienes permisos para realizar esta acción"))
                .andExpect(jsonPath("$.message").value("No tienes permisos para realizar esta acción"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_conAdmin_retorna201() throws Exception {
        when(bloqueService.crear(any(BloqueRequest.class), eq(CORREO_ADMIN)))
                .thenReturn(BloqueAdminResponse.builder().id(10).nombre("Bloque A").pisos(3).build());

        mockMvc.perform(post("/api/bloques")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Bloque A\",\"pisos\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.nombre").value("Bloque A"))
                .andExpect(jsonPath("$.pisos").value(3))
                .andExpect(jsonPath("$.sedeId").doesNotExist());
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_camposInvalidos_retorna400ConErroresYMessage() throws Exception {
        mockMvc.perform(post("/api/bloques")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"   \",\"pisos\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.nombre").value("Este campo es obligatorio"))
                .andExpect(jsonPath("$.errors.pisos").exists())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_pisosDecimal_retorna400ConMensajeDeEntero() throws Exception {
        mockMvc.perform(post("/api/bloques")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Bloque A\",\"pisos\":2.5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.pisos").value("El número de pisos debe ser un número entero"))
                .andExpect(jsonPath("$.message").value("El número de pisos debe ser un número entero"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_pisosTexto_retorna400ConMensajeDeEntero() throws Exception {
        mockMvc.perform(post("/api/bloques")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Bloque A\",\"pisos\":\"dos\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.pisos").value("El número de pisos debe ser un número entero"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_duplicadoEnLaSede_retorna409() throws Exception {
        when(bloqueService.crear(any(BloqueRequest.class), eq(CORREO_ADMIN)))
                .thenThrow(new BloqueDuplicadoException());

        mockMvc.perform(post("/api/bloques")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Bloque A\",\"pisos\":3}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.nombre").value("Ya existe un bloque con ese nombre en esta sede"))
                .andExpect(jsonPath("$.message").value("Ya existe un bloque con ese nombre en esta sede"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_mismoNombreEnOtraSede_retorna201() throws Exception {
        when(bloqueService.crear(any(BloqueRequest.class), eq(CORREO_ADMIN)))
                .thenReturn(BloqueAdminResponse.builder().id(30).nombre("Bloque A").pisos(1).build());

        mockMvc.perform(post("/api/bloques")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Bloque A\",\"pisos\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(30));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void crear_adminSinSede_retorna409() throws Exception {
        when(bloqueService.crear(any(BloqueRequest.class), eq(CORREO_ADMIN)))
                .thenThrow(new AdminSinSedeException());

        mockMvc.perform(post("/api/bloques")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Bloque A\",\"pisos\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.sede").value("El administrador no tiene una sede asignada"))
                .andExpect(jsonPath("$.message").value("El administrador no tiene una sede asignada"));
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void editar_conAdmin_retorna200() throws Exception {
        when(bloqueService.editar(eq(1), any(BloqueRequest.class), eq(CORREO_ADMIN)))
                .thenReturn(BloqueAdminResponse.builder().id(1).nombre("Bloque B").pisos(5).build());

        mockMvc.perform(put("/api/bloques/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Bloque B\",\"pisos\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.nombre").value("Bloque B"))
                .andExpect(jsonPath("$.pisos").value(5));
    }

    @Test
    void editar_sinToken_retorna401Json() throws Exception {
        mockMvc.perform(put("/api/bloques/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Bloque B\",\"pisos\":5}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errors.auth").value("No autenticado"));
    }

    @Test
    @WithMockUser(username = "estudiante@correounivalle.edu.co", roles = "ESTUDIANTE")
    void editar_conEstudiante_retorna403Json() throws Exception {
        mockMvc.perform(put("/api/bloques/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Bloque B\",\"pisos\":5}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errors.auth").exists());
    }

    @Test
    @WithMockUser(username = CORREO_ADMIN, roles = "ADMIN")
    void editar_camposInvalidos_retorna400ConErrores() throws Exception {
        mockMvc.perform(put("/api/bloques/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"   \",\"pisos\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.nombre").value("Este campo es obligatorio"))
                .andExpect(jsonPath("$.errors.pisos").exists());
    }

    @Test
    void espaciosBloques_sinToken_sigueSiendoPublico() throws Exception {
        when(espacioFiltroService.listarBloques(isNull()))
                .thenReturn(List.of(new BloqueResponse(1, "A", 2)));

        mockMvc.perform(get("/api/espacios/bloques"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].nombre").value("A"))
                .andExpect(jsonPath("$[0].sedeId").value(2));
    }

    @Test
    void loginInvalido_sigueRetornando400ConMessage() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"correoInstitucional\":\"\",\"contrasenia\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.correoInstitucional").value("El correo institucional es obligatorio"))
                .andExpect(jsonPath("$.errors.contrasenia").value("La contrasenia es obligatoria"))
                .andExpect(jsonPath("$.message").exists());
    }
}
