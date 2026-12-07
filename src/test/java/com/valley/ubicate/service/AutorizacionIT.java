package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valley.ubicate.config.TestDatabaseResetConfig;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties={"spring.config.import=", "app.mail-worker.enabled=false",
    "spring.datasource.url=${TEST_DB_URL_B6:jdbc:tc:postgresql:18:///ubicate_b6}",
    "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
    "spring.datasource.username=${TEST_DB_USERNAME:test}", "spring.datasource.password=${TEST_DB_PASSWORD:test}",
    "spring.flyway.clean-disabled=false", "test.db.reset=true",
    "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion", "app.bootstrap-key=bootstrap-b6-pruebas"})
@Import(TestDatabaseResetConfig.class)
@AutoConfigureMockMvc
@DirtiesContext(classMode=DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@org.springframework.test.context.ActiveProfiles("test")
class AutorizacionIT {
    static final String ADMIN="admin@correounivalle.edu.co";
    static final String PASSWORD="NuevaPassword1";
    static final String SECRET="clave-jwt-solo-pruebas-no-usar-en-produccion";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired ActivationMailWorker worker;
    //@HU-25 - el perfil test usa transporte en memoria: sin red y sin SMTP
    @org.springframework.beans.factory.annotation.Autowired
    com.valley.ubicate.service.InMemoryCorreoTransport correos;
    String adminToken;
    @BeforeEach void fixture() throws Exception {
        mvc.perform(get("/api/auth/bootstrap-status")).andExpect(status().isOk()).andExpect(jsonPath("$.requiresSetup").value(true));
        mvc.perform(post("/api/auth/register").header("X-Bootstrap-Key","bootstrap-b6-pruebas")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("nombre","Administrador","correoInstitucional",ADMIN,"contrasenia",PASSWORD))))
                .andExpect(status().isCreated());
        adminToken=login(ADMIN);
    }
    String login(String correo) throws Exception {
        var response=mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correoInstitucional",correo,"contrasenia",PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsString()).get("token").asText();
    }
    int importar(String... roles) throws Exception {
        byte[] bytes;
        try(var libro=new XSSFWorkbook();var out=new ByteArrayOutputStream()) {
            var hoja=libro.createSheet("Usuarios");var header=hoja.createRow(0);
            String[] campos={"ITEM","CEDULA O CODIGO","APELLIDOS","NOMBRE","CARGO","CORREO INSTITUCIONAL"};
            for(int i=0;i<6;i++) header.createCell(i).setCellValue(campos[i]);
            for(int i=0;i<roles.length;i++) {
                String cargo = switch (roles[i]) {
                    case "PERSONAL" -> "AUXILIAR ADMINISTRATIVA";
                    case "LOGISTICA" -> "AUXILIAR DE SERVICIOS GENERALES";
                    default -> roles[i];
                };
                UsuariosExcelTest.fila(libro,i+1,"Usuario "+roles[i],correo(roles[i]),cargo);
            }
            libro.write(out);bytes=out.toByteArray();
        }
        var response=mvc.perform(multipart("/api/admin/usuarios/importaciones")
                .file(new MockMultipartFile("archivo","usuarios.xlsx",null,bytes)).header("Authorization","Bearer "+adminToken))
                .andExpect(status().isCreated()).andReturn().getResponse();
        return json.readTree(response.getContentAsString()).get("id").asInt();
    }
    String correo(String rol) { return rol.toLowerCase(Locale.ROOT)+"@correounivalle.edu.co"; }
    @Test void flujoCompletoImportacionActivacionLoginYPermisosPorRol() throws Exception {
        String[] roles={"ESTUDIANTE","DOCENTE","LOGISTICA","PERSONAL"};
        // La cuenta bootstrap permanece fuera de las cuentas importadas.
        jdbc.update("update usuario set correo_institucional='bootstrap@correounivalle.edu.co' where correo_institucional=?",ADMIN);
        adminToken=login("bootstrap@correounivalle.edu.co");
        int lote=importar(roles);
        var tokens=new HashMap<String,String>();
        worker.procesar();
        assertThat(correos.enviados()).hasSize(4);
        for (com.valley.ubicate.service.CorreoMensaje mensaje : correos.enviados()) {
            var matcher=java.util.regex.Pattern.compile("token=([0-9a-f]{64})").matcher(mensaje.texto());
            assertThat(matcher.find()).isTrue();
            tokens.put(mensaje.destinatario(), matcher.group(1));
        }
        assertThat(tokens).hasSize(4);
        for(String rol:roles) {
            String correo=correo(rol);
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("correoInstitucional",correo,"contrasenia",PASSWORD))))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/activate").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("token",tokens.get(correo),"contrasenia",PASSWORD))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value(rol)).andExpect(jsonPath("$.token").doesNotExist());
            String token=login(correo);
            mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+token))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store"))
                    .andExpect(jsonPath("$.rol").value(rol)).andExpect(jsonPath("$.correoInstitucional").value(correo))
                    .andExpect(jsonPath("$.contraseniaHash").doesNotExist());

            mvc.perform(get("/api/reservas/mis-reservas").header("Authorization","Bearer "+token)).andExpect(status().isOk());
            mvc.perform(get("/api/admin/usuarios/importaciones/"+lote).header("Authorization","Bearer "+token)).andExpect(status().isForbidden());
            mvc.perform(get("/api/espacios").header("Authorization","Bearer "+token)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/auth/bootstrap-status")).andExpect(jsonPath("$.requiresSetup").value(false));
        assertThat(jdbc.queryForObject("select count(*) from usuario where estado_usuario='VERIFICADO'",Integer.class)).isEqualTo(5);
        assertThat(correos.enviados()).hasSize(4);
    }
    @Test void rolActualDeBdSeImponeALaClaimSinReemitirToken() throws Exception {
        jdbc.update("update usuario set rol_id=(select id from rol where nombre='TECNICO') where correo_institucional=?",ADMIN);
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("TECNICO"));
        mvc.perform(get("/api/admin/usuarios/plantilla").header("Authorization","Bearer "+adminToken)).andExpect(status().isForbidden());
        mvc.perform(get("/api/reservas/mis-reservas").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk());
        jdbc.update("update usuario set rol_id=(select id from rol where nombre='ESTUDIANTE') where correo_institucional=?",ADMIN);
        mvc.perform(get("/api/reservas/mis-reservas").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk());
        jdbc.update("update usuario set token_version=token_version+1 where correo_institucional=?",ADMIN);
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+adminToken)).andExpect(status().isUnauthorized());
    }
    @Test void estadosNoHabilitadosYRolDesconocidoInvalidanAcceso() throws Exception {
        for(String estado:List.of("CREADO","SUSPENDIDO")) {
            jdbc.update("update usuario set estado_usuario=? where correo_institucional=?",estado,ADMIN);
            mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+adminToken)).andExpect(status().isUnauthorized());
            mvc.perform(get("/api/admin/usuarios/plantilla").header("Authorization","Bearer "+adminToken)).andExpect(status().isUnauthorized());
        }
        jdbc.update("update usuario set estado_usuario='VERIFICADO',requiere_definir_contrasenia=true where correo_institucional=?",ADMIN);
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+adminToken)).andExpect(status().isUnauthorized());
        jdbc.update("insert into rol(nombre) values ('INVITADO')");
        jdbc.update("update usuario set requiere_definir_contrasenia=false,rol_id=(select id from rol where nombre='INVITADO') where correo_institucional=?",ADMIN);
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+adminToken)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correoInstitucional",ADMIN,"contrasenia",PASSWORD)))).andExpect(status().isUnauthorized());
    }
    @Test void tokenExpiradoFirmaAjenaOMissingVersionNoAutentican() throws Exception {
        var key=Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String expired=Jwts.builder().subject(ADMIN).claim("tokenVersion",0).expiration(new Date(System.currentTimeMillis()-60000)).signWith(key).compact();
        String sinVersion=Jwts.builder().subject(ADMIN).expiration(new Date(System.currentTimeMillis()+60000)).signWith(key).compact();
        String firmaAjena=Jwts.builder().subject(ADMIN).claim("rol","ADMIN").claim("tokenVersion",0)
                .expiration(new Date(System.currentTimeMillis()+60000)).signWith(Keys.hmacShaKeyFor("otra-clave-de-pruebas-no-usar-en-produccion".getBytes(StandardCharsets.UTF_8))).compact();
        for(String token:List.of(expired,sinVersion,firmaAjena,"malformado"))
            mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }
    @Test void logoutSoloPropioRevocaJwtYPermiteLoginNuevo() throws Exception {
        mvc.perform(post("/api/auth/logout").header("Authorization","Bearer "+adminToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"correoInstitucional\":\"otro@correounivalle.edu.co\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").header("Authorization","Bearer "+adminToken).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("correoInstitucional",ADMIN)))).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+adminToken)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+login(ADMIN))).andExpect(status().isOk());
    }
    @Test void perfilNoAceptaOtraIdentidadNiExponeSecretos() throws Exception {
        importar("ESTUDIANTE");
        var response=mvc.perform(get("/api/auth/me").param("correoInstitucional",correo("ESTUDIANTE")).param("id","999")
                .header("Authorization","Bearer "+adminToken)).andExpect(status().isOk()).andReturn().getResponse();
        var body=json.readTree(response.getContentAsString());var keys=new ArrayList<String>();body.fieldNames().forEachRemaining(keys::add);
        assertThat(keys).containsExactlyInAnyOrder("id","nombre","correoInstitucional","rol","sedeId","sedeNombre","codigoInstitucional","programa",
                "nombres","apellidos","cedulaOCodigo","cargo","documentoIdentidad","notificacionesActivas");
        assertThat(body.get("notificacionesActivas").asBoolean()).isTrue();
        assertThat(body.get("correoInstitucional").asText()).isEqualTo(ADMIN);
        // El administrador bootstrap no tiene los datos de la persona importada.
        for (String campo : List.of("nombres", "apellidos", "cedulaOCodigo", "cargo"))
            assertThat(body.get(campo).isNull()).as(campo).isTrue();
    }
    @Test void administradorHistoricoConservaPermisosDeAdminYReservas() throws Exception {
        jdbc.update("insert into rol(nombre) values ('ADMINISTRADOR') on conflict (nombre) do nothing");
        jdbc.update("update usuario set rol_id=(select id from rol where nombre='ADMINISTRADOR') where correo_institucional=?",ADMIN);
        String token=login(ADMIN);
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("ADMINISTRADOR"));
        mvc.perform(get("/api/admin/usuarios/plantilla").header("Authorization","Bearer "+token)).andExpect(status().isOk());
        mvc.perform(get("/api/reservas/mis-reservas").header("Authorization","Bearer "+token)).andExpect(status().isOk());
    }
}
