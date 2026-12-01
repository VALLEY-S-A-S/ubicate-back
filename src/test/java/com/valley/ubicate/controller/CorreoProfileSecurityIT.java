package com.valley.ubicate.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.valley.ubicate.service.InMemoryCorreoTransport;
import com.valley.ubicate.service.MailtrapApiCorreoTransport;
import com.valley.ubicate.service.SmtpCorreoTransport;

/**
 * Seguridad del correo en el perfil {@code test}: no existe ningún
 * {@link SmtpCorreoTransport}, el transporte captura en memoria y el
 * formulario de Sala de sistemas usa el destino ficticio del perfil, con copia
 * al solicitante. Requiere Docker (Testcontainers).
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
class CorreoProfileSecurityIT {

    static final String ADMIN = "admin@correounivalle.edu.co";
    static final String PASSWORD = "NuevaPassword1";

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationContext contexto;

    @Autowired
    InMemoryCorreoTransport correos;

    String token;
    int salaSistemas;

    @BeforeEach
    void fixture() throws Exception {
        correos.limpiar();
        mvc.perform(post("/api/auth/register")
                        .header("X-Bootstrap-Key", "bootstrap-b9-pruebas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nombre", "Solicitante", "correoInstitucional", ADMIN,
                                "contrasenia", PASSWORD))))
                .andExpect(status().isCreated());
        token = login();
        int sede = jdbc.queryForObject("select id from sede where nombre='Palmira'", Integer.class);
        int tipo = jdbc.queryForObject(
                "select id from tipo_espacio where nombre='Sala de sistemas'", Integer.class);
        salaSistemas = jdbc.queryForObject(
                "insert into espacio(sede_id, tipo_espacio_id, codigo, nombre, estado) "
                        + "values (?, ?, 'IT-SIS', 'Sala de sistemas IT', 'DISPONIBLE') returning id",
                Integer.class, sede, tipo);
    }

    @Test
    void perfilTestNoCreaSmtpCorreoTransport() {
        assertThat(contexto.getBeansOfType(SmtpCorreoTransport.class)).isEmpty();
        assertThat(contexto.getBeansOfType(MailtrapApiCorreoTransport.class)).isEmpty();
        assertThat(contexto.getBean(InMemoryCorreoTransport.class)).isNotNull();
    }

    @Test
    void formularioUsaElDestinoFicticioDelPerfilYNoUnaDireccionReal() throws Exception {
        mvc.perform(post("/api/solicitudes/sala-sistemas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "tipoSolicitud", "RESERVA",
                                "espacioId", salaSistemas,
                                "fecha", "2026-12-01",
                                "horaInicio", "08:00",
                                "horaFin", "10:00",
                                "descripcion", "Prueba de formulario\r\ncon salto de línea"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje")
                        .value("Solicitud enviada. Se envió una copia a tu correo institucional."));

        assertThat(correos.enviados()).hasSize(1);
        var mensaje = correos.enviados().get(0);
        assertThat(mensaje.destinatario()).isEqualTo("solicitudes-test@example.com");
        assertThat(mensaje.copia()).isEqualTo(ADMIN);
        assertThat(mensaje.texto())
                .contains("Información suministrada:\nPrueba de formulario con salto de línea")
                .doesNotContain("Prueba de formulario\r\ncon salto de línea");
        // ninguna prueba debe usar una dirección real de personas
        assertThat(mensaje.destinatario()).doesNotContain("correounivalle.edu.co");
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
