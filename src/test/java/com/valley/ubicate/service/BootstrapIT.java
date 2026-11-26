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
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(properties = {
    "spring.config.import=", "app.mail-worker.enabled=false",
    "spring.datasource.url=${TEST_DB_URL_B2:jdbc:tc:postgresql:18:///ubicate_b2}",
    "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
    "spring.datasource.username=${TEST_DB_USERNAME:test}", "spring.datasource.password=${TEST_DB_PASSWORD:test}",
    "spring.flyway.clean-disabled=false",
    "jwt.secret=clave-de-prueba-jwt-no-utilizar-en-produccion",
    "app.bootstrap-key=clave-de-prueba-bootstrap", "ubicate.sede-default=Palmira"
})
@Import(TestDatabaseResetConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@org.springframework.test.context.ActiveProfiles("test")
class BootstrapIT {
    @Autowired BootstrapService bootstrap;
    @Autowired AuthService auth;
    @Autowired JdbcTemplate jdbc;
    RegisterRequest request(String email) {
        return RegisterRequest.builder().nombre("Admin").correoInstitucional(email)
                .contrasenia("Password1").build();
    }
    @Test void creaCierraPermiteLoginYNoReabreTrasEliminarUsuarios() {
        assertThat(bootstrap.requiresSetup()).isTrue();
        bootstrap.register(request("admin@correounivalle.edu.co"), "clave-de-prueba-bootstrap");
        assertThat(bootstrap.requiresSetup()).isFalse();
        var response = auth.login(LoginRequest.builder().correoInstitucional("admin@correounivalle.edu.co")
                .contrasenia("Password1").build());
        assertThat(response.getToken()).isNotBlank();
        assertThat(response.getRol()).isEqualTo("ADMIN");
        assertThat(jdbc.queryForObject("select count(*) from token_verificacion", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from envio_correo", Integer.class)).isZero();
        jdbc.update("delete from usuario");
        assertThat(bootstrap.requiresSetup()).isFalse();
        assertThatThrownBy(() -> bootstrap.register(request("otro@correounivalle.edu.co"), null))
                .isInstanceOfSatisfying(BootstrapException.class, e -> assertThat(e.getCode()).isEqualTo("BOOTSTRAP_CLOSED"));
    }
    @Test void dosSolicitudesDistintasCreanExactamenteUnAdministrador() throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<Integer> first = () -> registrar(start, "uno@correounivalle.edu.co");
            Callable<Integer> second = () -> registrar(start, "dos@correounivalle.edu.co");
            var a = pool.submit(first); var b = pool.submit(second); start.countDown();
            assertThat(new Integer[]{a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(jdbc.queryForObject("select count(*) from usuario", Integer.class)).isEqualTo(1);
        assertThat(bootstrap.requiresSetup()).isFalse();
    }
    int registrar(CountDownLatch start, String email) throws Exception {
        start.await(10, TimeUnit.SECONDS);
        try { bootstrap.register(request(email), "clave-de-prueba-bootstrap"); return 201; }
        catch (BootstrapException e) { return e.getStatus().value(); }
    }
    @Test void falloDespuesDelTriggerRevierteCuentaYCierre() {
        jdbc.execute("CREATE FUNCTION fallo_b2() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'fallo controlado B2'; END $$");
        jdbc.execute("CREATE TRIGGER zz_fallo_b2 AFTER INSERT ON usuario FOR EACH ROW EXECUTE FUNCTION fallo_b2()");
        assertThatThrownBy(() -> bootstrap.register(request("admin@correounivalle.edu.co"), "clave-de-prueba-bootstrap"))
                .isInstanceOf(RuntimeException.class);
        assertThat(jdbc.queryForObject("select count(*) from usuario", Integer.class)).isZero();
        assertThat(bootstrap.requiresSetup()).isTrue();
    }
}
