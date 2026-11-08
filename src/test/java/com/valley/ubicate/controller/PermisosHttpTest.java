package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.valley.ubicate.dto.*;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.*;
import com.valley.ubicate.service.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({AuthController.class,ReservaController.class})
@Import(SecurityConfig.class)
class PermisosHttpTest {
    @Autowired MockMvc mvc;
    @MockBean AuthService auth;
    @MockBean ReservaService reservas;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService details;
    @MockBean UsuarioRepository users;
    static final String CORREO="test@correounivalle.edu.co";
    @Test void perfilSinAutenticacion401() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());verifyNoInteractions(auth);
    }
    @ParameterizedTest @ValueSource(strings={"ADMIN","ADMINISTRADOR","ESTUDIANTE","DOCENTE","LOGISTICA","OPERARIO","PERSONAL"})
    void perfilSoloDelPrincipalSinSecretos(String rol) throws Exception {
        when(auth.me(CORREO)).thenReturn(new PerfilResponse(7,"Usuario",CORREO,rol,1,null,null,null,null,null,null));
        mvc.perform(get("/api/auth/me").param("id","999").param("correoInstitucional","otro@correounivalle.edu.co").with(user(CORREO).roles(rol)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                .andExpect(jsonPath("$.id").value(7)).andExpect(jsonPath("$.rol").value(rol))
                .andExpect(jsonPath("$.token").doesNotExist()).andExpect(jsonPath("$.contraseniaHash").doesNotExist())
                .andExpect(jsonPath("$.tokenVersion").doesNotExist());
        verify(auth).me(CORREO);
    }
    @ParameterizedTest @ValueSource(strings={"LOGISTICA","OPERARIO","PERSONAL"})
    void personalOperativoNoUsaNingunaOperacionDeReservas(String rol) throws Exception {
        var actor=user(CORREO).roles(rol);
        mvc.perform(get("/api/reservas/mis-reservas").with(actor)).andExpect(status().isForbidden());
        mvc.perform(post("/api/reservas").with(actor).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/reservas/1/cancelar").with(actor)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/reservas/1/liberar").with(actor)).andExpect(status().isForbidden());
        verifyNoInteractions(reservas);
    }
    @ParameterizedTest @ValueSource(strings={"ADMIN","ADMINISTRADOR","ESTUDIANTE","DOCENTE"})
    void rolesHabilitadosPuedenConsultarCancelarYLiberar(String rol) throws Exception {
        var actor=user(CORREO).roles(rol);
        when(reservas.listarMisReservas(CORREO)).thenReturn(List.of());
        mvc.perform(get("/api/reservas/mis-reservas").with(actor)).andExpect(status().isOk());
        mvc.perform(patch("/api/reservas/1/cancelar").with(actor)).andExpect(status().isOk());
        mvc.perform(patch("/api/reservas/1/liberar").with(actor)).andExpect(status().isOk());
    }
    @Test void preflightAdministrativoDeOrigenPermitido() throws Exception {
        mvc.perform(options("/api/admin/usuarios/importaciones").header("Origin","http://localhost:5173")
                .header("Access-Control-Request-Method","POST").header("Access-Control-Request-Headers","Authorization"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin","http://localhost:5173"));
    }
    @Test void metodosNoPublicadosNoAbrenRutasPublicas() throws Exception {
        mvc.perform(delete("/api/auth/login")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/pisos")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/tipos-espacio")).andExpect(status().isUnauthorized());
    }
}
