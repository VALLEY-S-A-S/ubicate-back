package com.valley.ubicate.controller;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.valley.ubicate.dto.ImportacionDtos.*;
import com.valley.ubicate.exception.ImportacionInvalidaException;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.*;
import com.valley.ubicate.service.ImportacionUsuariosService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ImportacionUsuariosController.class)
@Import(SecurityConfig.class)
class ImportacionUsuariosHttpTest {
    @Autowired MockMvc mvc;
    @MockBean ImportacionUsuariosService service;
    @MockBean JwtService jwt;
    @MockBean CustomUserDetailsService users;
    @MockBean UsuarioRepository repository;
    MockMultipartFile archivo() { return new MockMultipartFile("archivo", "usuarios.xlsx", null, new byte[]{1}); }
    @Test void anonimoNoPuedeDescargarNiImportarNiConsultarNiReintentar() throws Exception {
        mvc.perform(get("/api/admin/usuarios/plantilla")).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/admin/usuarios/importaciones").file(archivo())).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/usuarios/importaciones/1")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/usuarios/importaciones/1/reintentar-correos")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"ESTUDIANTE","DOCENTE","LOGISTICA","OPERARIO","PERSONAL"})
    void rolesNoAdministrativosSinAcceso(String rol) throws Exception {
        var actor=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("actor").roles(rol);
        mvc.perform(get("/api/admin/usuarios/plantilla").with(actor)).andExpect(status().isForbidden());
        mvc.perform(multipart("/api/admin/usuarios/importaciones").file(archivo()).with(actor)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/usuarios/importaciones/1").with(actor)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/usuarios/importaciones/1/reintentar-correos").with(actor)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }
    @Test @WithMockUser(username="admin@correounivalle.edu.co",roles="ADMIN")
    void creadaIncluyeLocationSinCredenciales() throws Exception {
        when(service.importar(anyString(),any())).thenReturn(new Creada(8,2));
        mvc.perform(multipart("/api/admin/usuarios/importaciones").file(archivo()))
                .andExpect(status().isCreated()).andExpect(header().string("Location","/api/admin/usuarios/importaciones/8"))
                .andExpect(header().string("Cache-Control","no-store"))
                .andExpect(content().json("{\"id\":8,\"totalUsuarios\":2}",true));
        verify(service).importar(eq("admin@correounivalle.edu.co"),any());
    }
    @Test @WithMockUser(roles="ADMINISTRADOR")
    void erroresPorFilaSon422() throws Exception {
        when(service.importar(anyString(),any())).thenThrow(new ImportacionInvalidaException(List.of(new ErrorFila(3,"rol","Rol inválido"))));
        mvc.perform(multipart("/api/admin/usuarios/importaciones").file(archivo())).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.errors[0].fila").value(3)).andExpect(jsonPath("$.errors[0].campo").value("rol"));
    }
    @Test @WithMockUser(roles="ADMIN")
    void plantillaYReintentos() throws Exception {
        when(service.plantilla(anyString())).thenReturn(new byte[]{1,2});
        when(service.reintentar(anyString(),eq(1))).thenReturn(new Reintento(2));
        mvc.perform(get("/api/admin/usuarios/plantilla")).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition","attachment; filename=plantilla-usuarios.xlsx"));
        mvc.perform(post("/api/admin/usuarios/importaciones/1/reintentar-correos")).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.encolados").value(2));
    }
}
