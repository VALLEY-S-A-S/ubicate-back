package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import com.valley.ubicate.config.TestDatabaseResetConfig;
import com.valley.ubicate.dto.ImportacionDtos.*;
import java.io.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(properties={"spring.config.import=", "app.mail-worker.enabled=false","app.mail.activation-on-import=false","test.db.reset=true",
    "spring.datasource.url=${TEST_DB_URL_B4:jdbc:tc:postgresql:18:///ubicate_b4}",
    "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
    "spring.datasource.username=${TEST_DB_USERNAME:test}","spring.datasource.password=${TEST_DB_PASSWORD:test}",
    "spring.flyway.clean-disabled=false",
    "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"})
@Import(TestDatabaseResetConfig.class)
@DirtiesContext(classMode=DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@org.springframework.test.context.ActiveProfiles("test")
class ImportacionUsuariosSinActivacionIT {
    @Autowired ImportacionUsuariosService service;
    @Autowired UsuariosExcel excel;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountService accounts;
    final String admin="admin@correounivalle.edu.co";

    @BeforeEach void fixture() {
        jdbc.update("insert into usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario) select r.id,s.id,'Admin',?,'hash-no-login','VERIFICADO' from rol r cross join sede s where r.nombre='ADMIN' and s.nombre='Palmira'",admin);
    }

    MockMultipartFile archivo(String... correos) throws Exception {
        try (var libro=new XSSFWorkbook(new ByteArrayInputStream(excel.plantilla())); var out=new ByteArrayOutputStream()) {
            for(int i=0;i<correos.length;i++) UsuariosExcelTest.fila(libro,i+1,"Usuario "+i,correos[i],i==0?"PROFESOR":"LOGISTICA");
            libro.write(out); return new MockMultipartFile("archivo","usuarios.xlsx",null,out.toByteArray());
        }
    }
    Creada importar() throws Exception {
        return service.importar(admin,archivo("nuevo@correounivalle.edu.co","otro@correounivalle.edu.co"));
    }
    int count(String tabla) { return jdbc.queryForObject("select count(*) from "+tabla,Integer.class); }

    @Test void importaSinEncolarActivacionesMasivas() throws Exception {
        var creada=importar();
        assertThat(creada.totalUsuarios()).isEqualTo(2);
        assertThat(count("usuario")).isEqualTo(3);
        assertThat(count("importacion_usuario")).isEqualTo(1);
        assertThat(count("importacion_usuario_fila")).isEqualTo(2);
        assertThat(count("envio_correo")).isZero();
        assertThat(count("token_verificacion")).isZero();

        var detalle=service.detalle(admin,creada.id());
        assertThat(detalle.correos().get("SIN_ENVIO")).isEqualTo(2L);
        assertThat(detalle.correos().get("PENDIENTE")).isZero();
        assertThat(detalle.filas()).allSatisfy(f -> {
            assertThat(f.correoInstitucional()).isNotBlank();
            assertThat(f.estadoCorreo()).isEqualTo("SIN_ENVIO");
            assertThat(f.intentos()).isZero();
        });
    }

    @Test void solicitudIndividualSiguiendoEncolandoUnaActivacion() throws Exception {
        var creada=importar();
        assertThat(count("envio_correo")).isZero();

        accounts.prepareResend("nuevo@correounivalle.edu.co");

        assertThat(count("envio_correo")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select tipo from envio_correo",String.class)).isEqualTo("ACTIVACION");
        assertThat(jdbc.queryForObject("select estado from envio_correo",String.class)).isEqualTo("PENDIENTE");
        assertThat(count("token_verificacion")).isZero();

        var detalle=service.detalle(admin,creada.id());
        assertThat(detalle.correos().get("PENDIENTE")).isEqualTo(1L);
        assertThat(detalle.correos().get("SIN_ENVIO")).isEqualTo(1L);
    }

    @Test void reintentarNoCreaTareasCuandoLaOpcionSigueDesactivada() throws Exception {
        var creada=importar();
        assertThat(count("envio_correo")).isZero();
        assertThat(service.reintentar(admin,creada.id()).encolados()).isZero();
        assertThat(count("envio_correo")).isZero();
    }
}
