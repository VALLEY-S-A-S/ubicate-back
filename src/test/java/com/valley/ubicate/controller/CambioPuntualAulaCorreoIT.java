package com.valley.ubicate.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.valley.ubicate.service.InMemoryCorreoTransport;

/**
 * Correo de confirmación de cambio/cancelación: se publica después del commit
 * y un fallo de envío nunca revierte el cambio, solo queda registrado.
 * Requiere Docker (Testcontainers).
 */
@SpringBootTest(properties = {
        "spring.config.import=",
        "app.mail-worker.enabled=false",
        "app.bootstrap-key=bootstrap-b9-pruebas",
        "spring.datasource.url=${TEST_DB_URL_B9:jdbc:tc:postgresql:18:///ubicate_b9}",
        "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
        "spring.datasource.username=${TEST_DB_USERNAME:test}",
        "spring.datasource.password=${TEST_DB_PASSWORD:test}",
        "spring.flyway.clean-disabled=false",
        "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@org.springframework.test.context.ActiveProfiles("test")
class CambioPuntualAulaCorreoIT {

    static final String ADMIN = "admin@correounivalle.edu.co";
    static final String PASSWORD = "NuevaPassword1";
    static final ZoneId ZONA = ZoneId.of("America/Bogota");
    static final LocalDate HOY = LocalDate.now(ZONA);
    static final LocalDate FECHA = HOY.plusDays(2);
    static final DateTimeFormatter FECHA_CORREO =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT);

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    InMemoryCorreoTransport correos;

    String token;
    int franjaId;
    int salonDestino;

    @BeforeEach
    void fixture() throws Exception {
        correos.limpiar();
        mvc.perform(post("/api/auth/register")
                        .header("X-Bootstrap-Key", "bootstrap-b9-pruebas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nombre", "Ana Torres", "correoInstitucional", ADMIN,
                                "contrasenia", PASSWORD))))
                .andExpect(status().isCreated());
        jdbc.update("update usuario set rol_id=(select id from rol where nombre='DOCENTE') "
                + "where correo_institucional=?", ADMIN);
        token = login();

        int sede = jdbc.queryForObject("select id from sede where nombre='Palmira'", Integer.class);
        int tipo = jdbc.queryForObject("select id from tipo_espacio where nombre='Salón'", Integer.class);
        int docente = jdbc.queryForObject(
                "select id from usuario where correo_institucional=?", Integer.class, ADMIN);
        int programa = jdbc.queryForObject(
                "select id from programa where nombre='Ingeniería de Sistemas'", Integer.class);
        int asignatura = jdbc.queryForObject(
                "select id from asignatura where codigo='IS-101'", Integer.class);
        int periodo = jdbc.queryForObject(
                "select id from periodo_academico where nombre='2026-2'", Integer.class);
        int habitual = jdbc.queryForObject(
                "insert into espacio(sede_id, tipo_espacio_id, codigo, nombre, estado) "
                        + "values (?, ?, 'MAIL-H', 'Aula 101', 'DISPONIBLE') returning id",
                Integer.class, sede, tipo);
        salonDestino = jdbc.queryForObject(
                "insert into espacio(sede_id, tipo_espacio_id, codigo, nombre, estado) "
                        + "values (?, ?, 'MAIL-T', 'Aula 213', 'DISPONIBLE') returning id",
                Integer.class, sede, tipo);
        int grupo = jdbc.queryForObject(
                "insert into grupo(programa_id, asignatura_id, periodo_id, docente_id, codigo) "
                        + "values (?, ?, ?, ?, 'GRP-HU25-MAIL') returning id",
                Integer.class, programa, asignatura, periodo, docente);
        franjaId = jdbc.queryForObject(
                "insert into franja_academica(grupo_id, dia_semana, hora_inicio, hora_fin) "
                        + "values (?, ?, TIME '08:00', TIME '10:00') returning id",
                Integer.class, grupo, FECHA.getDayOfWeek().getValue());
        jdbc.update("insert into asignacion_espacio(franja_id, espacio_id, asignado_por, "
                + "vigente_desde, vigente_hasta) values (?, ?, ?, ?, ?)",
                franjaId, habitual, docente, HOY.minusDays(1), FECHA);
    }

    @Test
    void cambioEnviaLaConfirmacionAlCorreoDelDocente() throws Exception {
        cambiar();

        assertThat(correos.enviados()).hasSize(1);
        var mensaje = correos.enviados().get(0);
        assertThat(mensaje.destinatario()).isEqualTo(ADMIN);
        assertThat(mensaje.asunto()).contains("Salón actualizado");
        assertThat(mensaje.texto()).contains(FECHA.format(FECHA_CORREO)).contains("08:00 - 10:00");
        assertThat(mensaje.texto()).contains("Aula 101").contains("Aula 213");
        assertThat(mensaje.texto()).contains("únicamente a esa fecha");
        assertThat(correos.intentos()).isEqualTo(1);
    }

    @Test
    void falloDeCorreoNoRevierElCambio() throws Exception {
        correos.fallar(true);

        cambiar().andExpect(status().isOk());

        // el cambio quedó comprometido igual: el fallo SMTP no lo revierte
        assertThat(jdbc.queryForObject("select count(*) from cambio_puntual_aula", Integer.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "select espacio_nuevo_id from cambio_puntual_aula", Integer.class))
                .isEqualTo(salonDestino);
        assertThat(correos.enviados()).isEmpty();
        assertThat(correos.intentos()).isEqualTo(1);
    }

    private org.springframework.test.web.servlet.ResultActions cambiar() throws Exception {
        return mvc.perform(post("/api/horarios/mios/" + franjaId + "/cambio-puntual")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":" + salonDestino + "}"))
                .andExpect(jsonPath("$.tipoEvento").value("CAMBIO"));
    }

    private String login() throws Exception {
        var response = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "correoInstitucional", ADMIN, "contrasenia", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsString()).get("token").asText();
    }
}
