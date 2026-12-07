package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import com.valley.ubicate.config.TestDatabaseResetConfig;
import com.valley.ubicate.dto.*;
import com.valley.ubicate.exception.BootstrapException;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(properties={"spring.config.import=", "app.mail-worker.enabled=false","spring.datasource.url=${TEST_DB_URL_B3:jdbc:tc:postgresql:18:///ubicate_b3}",
    "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
    "spring.datasource.username=${TEST_DB_USERNAME:test}","spring.datasource.password=${TEST_DB_PASSWORD:test}",
    "spring.flyway.clean-disabled=false",
    "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"})
@Import(TestDatabaseResetConfig.class)
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@DirtiesContext(classMode=DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@org.springframework.test.context.ActiveProfiles("test")
class AccountIT {
    @Autowired AccountService accounts;
    @Autowired AuthService auth;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    final String raw="ab".repeat(32);
    void fixture(boolean nuevo) {
        jdbc.update("insert into usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario,requiere_definir_contrasenia) select r.id,s.id,'Fixture','fixture@correounivalle.edu.co',?,'CREADO',? from rol r cross join sede s where r.nombre='ESTUDIANTE' and s.nombre='Palmira'",encoder.encode("Anterior1"),nuevo);
        jdbc.update("insert into token_verificacion(usuario_id,token_hash,proposito,creado_en,expira_en) select id,?,?,localtimestamp,localtimestamp+interval '24 hours' from usuario",AccountService.hash(raw),nuevo?"ACTIVACION_CUENTA":"VERIFICACION_CORREO");
    }
    ActivateRequest request(){return ActivateRequest.builder().token(raw).contrasenia("NuevaPassword1").build();}
    @Test void activaIniciaSesionYNoReutilizaEnlace() {
        fixture(true); accounts.activate(request());
        assertThat(auth.login(LoginRequest.builder().correoInstitucional("fixture@correounivalle.edu.co").contrasenia("NuevaPassword1").build()).getToken()).isNotBlank();
        assertThatThrownBy(()->accounts.activate(request())).isInstanceOfSatisfying(BootstrapException.class,e->assertThat(e.getCode()).isEqualTo("ACTIVATION_USED"));
        assertThat(jdbc.queryForObject("select token_version from usuario",Integer.class)).isEqualTo(1);
    }
    @Test void dosActivacionesSoloUnaValida() throws Exception {
        fixture(true); var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            Callable<Integer> action=()->{start.await();try{accounts.activate(request());return 200;}catch(BootstrapException e){return e.getStatus().value();}};
            var a=pool.submit(action);var b=pool.submit(action);start.countDown();
            assertThat(new Integer[]{a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS)}).containsExactlyInAnyOrder(200,400);
        }
    }
    @Test void dosReenviosSoloUnaTareaYTokenAnteriorInvalidado() throws Exception {
        fixture(true);var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            Callable<Void> action=()->{start.await();accounts.prepareResend("fixture@correounivalle.edu.co");return null;};
            var a=pool.submit(action);var b=pool.submit(action);start.countDown();a.get(30,TimeUnit.SECONDS);b.get(30,TimeUnit.SECONDS);
        }
        assertThat(jdbc.queryForObject("select count(*) from envio_correo where procesamiento_async and estado='PENDIENTE'",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from token_verificacion where usado_en is null",Integer.class)).isZero();
    }
    @Test void falloAlConsumirRevierteContraseniaEstadoYCierre() {
        fixture(true);
        jdbc.execute("create function fallo_b3() returns trigger language plpgsql as $$ begin raise exception 'fallo controlado'; end $$");
        jdbc.execute("create trigger fallo_b3 before update on token_verificacion for each row execute function fallo_b3()");
        assertThatThrownBy(()->accounts.activate(request())).isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("select estado_usuario from usuario",String.class)).isEqualTo("CREADO");
        assertThat(encoder.matches("Anterior1",jdbc.queryForObject("select contrasenia_hash from usuario",String.class))).isTrue();
        assertThat(jdbc.queryForObject("select token_version from usuario",Integer.class)).isZero();
    }
    @Test void enlaceAntiguoConservaContraseniaYLogoutNoAfectaTerceros() {
        fixture(false);assertThat(accounts.verify(raw)).isEqualTo("OK");
        assertThat(encoder.matches("Anterior1",jdbc.queryForObject("select contrasenia_hash from usuario",String.class))).isTrue();
        assertThatThrownBy(()->accounts.logout("fixture@correounivalle.edu.co","otro@correounivalle.edu.co")).isInstanceOf(BootstrapException.class);
        accounts.logout("FIXTURE@correounivalle.edu.co","fixture@correounivalle.edu.co");
        assertThat(jdbc.queryForObject("select token_version from usuario",Integer.class)).isEqualTo(2);
    }

    @Test void activacionConcurrenteConReenvioEsCoherente() throws Exception {
        fixture(true);var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->{start.await();try{accounts.activate(request());return 200;}catch(BootstrapException e){return 400;}});
            var b=pool.submit(()->{start.await();accounts.prepareResend("fixture@correounivalle.edu.co");return 200;});
            start.countDown();int activated=a.get(30,TimeUnit.SECONDS);b.get(30,TimeUnit.SECONDS);
            assertThat(jdbc.queryForObject("select estado_usuario from usuario",String.class)).isEqualTo(activated==200?"VERIFICADO":"CREADO");
            assertThat(jdbc.queryForObject("select count(*) from envio_correo where estado='PENDIENTE'",Integer.class)).isEqualTo(activated==200?0:1);
        }
    }
    @Autowired com.valley.ubicate.security.JwtService jwt;
    @Autowired com.valley.ubicate.repository.UsuarioRepository users;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Test void cancelaTareaEInvalidaJwtAnterior() throws Exception {
        fixture(true);var u=users.findByCorreoInstitucional("fixture@correounivalle.edu.co").orElseThrow();
        String old=jwt.generateToken(u);
        jdbc.update("insert into envio_correo(destinatario_id,tipo,estado,procesamiento_async) values (?,'ACTIVACION','PENDIENTE',true)",u.getId());
        accounts.activate(request());
        assertThat(jdbc.queryForObject("select estado from envio_correo",String.class)).isEqualTo("CANCELADO");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/reservas/mis-reservas").header("Authorization","Bearer "+old))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
    }

    @org.springframework.boot.test.mock.mockito.MockBean org.springframework.mail.javamail.JavaMailSender sender;
    @Test void verificacionAntiguaEnviaTrasCommitSinDuplicarRegistro() {
        fixture(false);
        org.mockito.Mockito.when(sender.createMimeMessage()).thenReturn(new jakarta.mail.internet.MimeMessage(jakarta.mail.Session.getInstance(new java.util.Properties())));
        org.mockito.Mockito.doAnswer(invocation -> {
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(jdbc.queryForObject("select count(*) from token_verificacion where usado_en is null",Integer.class)).isEqualTo(1);
            return null;
        }).when(sender).send(org.mockito.ArgumentMatchers.any(jakarta.mail.internet.MimeMessage.class));
        auth.resendVerification("fixture@correounivalle.edu.co");
        assertThat(jdbc.queryForObject("select count(*) from envio_correo",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select estado from envio_correo",String.class)).isEqualTo("ENVIADO");
    }
    @Test void consultaDestinatarioNoConsumeTokenYActivarLoInvalida() throws Exception {
        fixture(true);
        for(int i=0;i<2;i++) mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/activation-info")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"token\":\""+raw+"\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control","no-store"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().json("{\"correoInstitucional\":\"fixture@correounivalle.edu.co\"}",true));
        assertThat(jdbc.queryForObject("select count(*) from token_verificacion where usado_en is null",Integer.class)).isEqualTo(1);
        accounts.activate(request());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/activation-info")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"token\":\""+raw+"\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("ACTIVATION_USED"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.correoInstitucional").doesNotExist());
    }
    @Test void consultaEnlaceVencidoNoExponeCorreo() throws Exception {
        fixture(true);jdbc.update("update token_verificacion set expira_en=localtimestamp-interval '1 second'");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/auth/activation-info")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content("{\"token\":\""+raw+"\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("ACTIVATION_EXPIRED"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.correoInstitucional").doesNotExist());
    }

}
