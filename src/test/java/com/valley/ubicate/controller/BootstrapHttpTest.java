package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.valley.ubicate.exception.BootstrapException;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.*;
import com.valley.ubicate.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class BootstrapHttpTest {
    @Autowired MockMvc mvc;
    @MockBean AuthService auth;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService users;
    @MockBean UsuarioRepository repository;
    final String body = "{\"nombre\":\"Admin\",\"correoInstitucional\":\"admin@correounivalle.edu.co\",\"contrasenia\":\"Password1\"}";
    @Test void estadoPublicoNoCacheable() throws Exception {
        when(auth.requiresSetup()).thenReturn(true);
        mvc.perform(get("/api/auth/bootstrap-status")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("{\"requiresSetup\":true}", true));
    }
    @Test void registroPublicoTransfiereClaveSinEmitirJwt() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .header("X-Bootstrap-Key", "clave").content(body)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").doesNotExist());
        verify(auth).register(any(), eq("clave"));
    }
    @Test void erroresConCodigoIncluyenClaveAusente() throws Exception {
        for (var http : new HttpStatus[]{HttpStatus.FORBIDDEN, HttpStatus.CONFLICT, HttpStatus.SERVICE_UNAVAILABLE}) {
            String code = switch (http) {
                case FORBIDDEN -> "BOOTSTRAP_INVALID_KEY";
                case CONFLICT -> "BOOTSTRAP_CLOSED";
                default -> "BOOTSTRAP_NOT_CONFIGURED";
            };
            doThrow(new BootstrapException(http, code, "No disponible")).when(auth).register(any(), isNull());
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().is(http.value())).andExpect(jsonPath("$.code").value(code));
        }
    }
    @Test void nombreLargoEs400SinLlamarServicio() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("Admin", "x".repeat(151)))).andExpect(status().isBadRequest());
        verifyNoInteractions(auth);
    }

    @Test void activacionPublicaSinJwt() throws Exception {
        when(auth.activate(any())).thenReturn(java.util.Map.of("message","Cuenta activada","rol","ESTUDIANTE"));
        mvc.perform(post("/api/auth/activate").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\""+"ab".repeat(32)+"\",\"contrasenia\":\"Password1\"}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                .andExpect(jsonPath("$.rol").value("ESTUDIANTE")).andExpect(jsonPath("$.token").doesNotExist());
    }
    @Test void activacionRechazaCamposVacios() throws Exception {
        mvc.perform(post("/api/auth/activate").contentType(MediaType.APPLICATION_JSON)
                .content("{}" )).andExpect(status().isBadRequest());
    }
    @Test
    @org.springframework.security.test.context.support.WithMockUser(username="actor@correounivalle.edu.co")
    void logoutTransfierePrincipalYRechazaOtraCuenta() throws Exception {
        doThrow(new BootstrapException(HttpStatus.FORBIDDEN,"LOGOUT_ACCOUNT_MISMATCH","No permitido"))
                .when(auth).logout("actor@correounivalle.edu.co","otro@correounivalle.edu.co");
        mvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"correoInstitucional\":\"otro@correounivalle.edu.co\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("LOGOUT_ACCOUNT_MISMATCH"));
    }
    @Test void informacionDeActivacionPublicaNoCacheableYMinima() throws Exception {
        when(auth.activationInfo(anyString())).thenReturn(new com.valley.ubicate.dto.ActivationInfoResponse("cuenta@correounivalle.edu.co"));
        mvc.perform(post("/api/auth/activation-info").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\""+"ab".repeat(32)+"\"}"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                .andExpect(content().json("{\"correoInstitucional\":\"cuenta@correounivalle.edu.co\"}",true));
    }
    @Test void informacionRechazaTokenAusente() throws Exception {
        mvc.perform(post("/api/auth/activation-info").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verify(auth,never()).activationInfo(any());
    }

}
