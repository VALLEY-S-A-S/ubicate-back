package com.valley.ubicate.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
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

/**
 * Contrato HTTP del cambio puntual de salón con el esquema real: rol DOCENTE,
 * aplicación del cambio, reflejo en horarios por fecha y cancelación.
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
class CambioPuntualAulaIT {

    static final String ADMIN = "admin@correounivalle.edu.co";
    static final String PASSWORD = "NuevaPassword1";
    static final ZoneId ZONA = ZoneId.of("America/Bogota");
    static final LocalDate HOY = LocalDate.now(ZONA);
    static final LocalDate FECHA = HOY.plusDays(2);
    static final LocalDate SEMANA_SIGUIENTE = FECHA.plusDays(7);

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate jdbc;

    String token;
    int franjaId;
    int salonHabitual;
    int salonDestino;

    @BeforeEach
    void fixture() throws Exception {
        mvc.perform(get("/api/auth/bootstrap-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requiresSetup").value(true));
        mvc.perform(post("/api/auth/register")
                        .header("X-Bootstrap-Key", "bootstrap-b9-pruebas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "nombre", "Docente", "correoInstitucional", ADMIN,
                                "contrasenia", PASSWORD))))
                .andExpect(status().isCreated());
        // el bootstrap crea un ADMIN; HU-25 exige que sea DOCENTE
        jdbc.update("update usuario set rol_id=(select id from rol where nombre='DOCENTE') "
                + "where correo_institucional=?", ADMIN);
        token = login();

        int sede = id("select id from sede where nombre='Palmira'");
        int tipo = id("select id from tipo_espacio where nombre='Salón'");
        int docente = id("select id from usuario where correo_institucional=?", ADMIN);
        int programa = id("select id from programa where nombre='Ingeniería de Sistemas'");
        int asignatura = id("select id from asignatura where codigo='IS-101'");
        int periodo = id("select id from periodo_academico where nombre='2026-2'");
        jdbc.update("update periodo_academico set fecha_inicio=?, fecha_fin=? where nombre='2026-2'",
                HOY.minusDays(1), SEMANA_SIGUIENTE);

        salonHabitual = insertarEspacio(sede, tipo, "IT-H", "Aula 101");
        salonDestino = insertarEspacio(sede, tipo, "IT-T", "Aula 213");
        int grupo = jdbc.queryForObject(
                "insert into grupo(programa_id, asignatura_id, periodo_id, docente_id, codigo) "
                        + "values (?, ?, ?, ?, 'GRP-HU25-IT') returning id",
                Integer.class, programa, asignatura, periodo, docente);
        franjaId = jdbc.queryForObject(
                "insert into franja_academica(grupo_id, dia_semana, hora_inicio, hora_fin) "
                        + "values (?, ?, TIME '08:00', TIME '10:00') returning id",
                Integer.class, grupo, FECHA.getDayOfWeek().getValue());
        jdbc.update("insert into asignacion_espacio(franja_id, espacio_id, asignado_por, "
                + "vigente_desde, vigente_hasta) values (?, ?, ?, ?, ?)",
                franjaId, salonHabitual, docente, HOY.minusDays(1), SEMANA_SIGUIENTE);
    }

    @Test
    void estudianteNoPuedeCambiarElSalon() throws Exception {
        // la misma cuenta con rol ESTUDIANTE: el endpoint exige DOCENTE
        jdbc.update("update usuario set rol_id=(select id from rol where nombre='ESTUDIANTE') "
                + "where correo_institucional=?", ADMIN);
        String estudiante = login();

        mvc.perform(post("/api/horarios/mios/" + franjaId + "/cambio-puntual")
                        .header("Authorization", "Bearer " + estudiante)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":" + salonDestino + "}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cambioAplicadoSeReflejaEnHorariosYSePuedeCancelar() throws Exception {
        mvc.perform(post("/api/horarios/mios/" + franjaId + "/cambio-puntual")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":" + salonDestino + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoEvento").value("CAMBIO"))
                .andExpect(jsonPath("$.fechaClase").value(FECHA.toString()))
                .andExpect(jsonPath("$.cambioPuntualActivo").value(true))
                .andExpect(jsonPath("$.mensaje")
                        .value("El salón de la clase fue actualizado."));

        // el horario personal de esa fecha muestra el salón nuevo
        mvc.perform(get("/api/horarios/mios").param("fecha", FECHA.toString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechaConsultada").value(FECHA.toString()))
                .andExpect(jsonPath("$.contenido[0].franjaId").value(franjaId))
                .andExpect(jsonPath("$.contenido[0].salon").value("IT-T"))
                .andExpect(jsonPath("$.contenido[0].salonHabitual").value("IT-H"))
                .andExpect(jsonPath("$.contenido[0].cambioPuntualActivo").value(true));

        // la semana siguiente no tiene excepción: vuelve al salón habitual
        mvc.perform(get("/api/horarios/mios").param("fecha", SEMANA_SIGUIENTE.toString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].salon").value("IT-H"))
                .andExpect(jsonPath("$.contenido[0].cambioPuntualActivo").value(false));

        mvc.perform(post("/api/horarios/mios/" + franjaId + "/cambio-puntual/cancelacion")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoEvento").value("CANCELACION"))
                .andExpect(jsonPath("$.salonEfectivo").value("Aula 101"))
                .andExpect(jsonPath("$.cambioPuntualActivo").value(false));

        mvc.perform(get("/api/horarios/mios").param("fecha", FECHA.toString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].salon").value("IT-H"))
                .andExpect(jsonPath("$.contenido[0].cambioPuntualActivo").value(false));
    }

    @Test
    void proximasDelDocenteIncluyeLaOcurrencia() throws Exception {
        mvc.perform(get("/api/horarios/mios/proximas")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].franjaId").value(franjaId))
                .andExpect(jsonPath("$.contenido[0].fechaClase").value(FECHA.toString()))
                .andExpect(jsonPath("$.contenido[0].salonHabitual").value("Aula 101"))
                .andExpect(jsonPath("$.contenido[0].cambioPuntualActivo").value(false));
    }

    @Test
    void dobleBloqueoImpideReservarLosDosSalones() throws Exception {
        mvc.perform(post("/api/horarios/mios/" + franjaId + "/cambio-puntual")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"espacioId\":" + salonDestino + "}"))
                .andExpect(status().isOk());

        for (int salon : new int[] {salonHabitual, salonDestino}) {
            mvc.perform(post("/api/reservas")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of(
                                    "espacioId", salon,
                                    "fecha", FECHA.toString(),
                                    "horaInicio", "08:00",
                                    "horaFin", "10:00",
                                    "descripcionEvento", "Prueba de bloqueo"))))
                    .andExpect(status().isConflict());
        }
    }

    @Test
    void reservaDirectaDeSalaSistemasExigeElFormularioYNoPersiste() throws Exception {
        int tipoSistemas = id("select id from tipo_espacio where nombre='Sala de sistemas'");
        int salaSistemas = insertarEspacio(
                id("select id from sede where nombre='Palmira'"), tipoSistemas,
                "IT-SIS", "Sala de sistemas IT");

        mvc.perform(post("/api/reservas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "espacioId", salaSistemas,
                                "fecha", FECHA.toString(),
                                "horaInicio", "08:00",
                                "horaFin", "09:00",
                                "descripcionEvento", "Solicitud de prueba"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("REQUIERE_FORMULARIO_SALA_SISTEMAS"))
                .andExpect(jsonPath("$.mensaje").value("Las salas de sistemas no se reservan directamente"));

        assertThat(jdbc.queryForObject(
                "select count(*) from reserva where espacio_id=?", Integer.class, salaSistemas))
                .isZero();
    }

    private String login() throws Exception {
        return loginComo(ADMIN);
    }

    private String loginComo(String correo) throws Exception {
        var response = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "correoInstitucional", correo, "contrasenia", PASSWORD))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsString()).get("token").asText();
    }

    private int id(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private int insertarEspacio(int sede, int tipo, String codigo, String nombre) {
        return jdbc.queryForObject(
                "insert into espacio(sede_id, tipo_espacio_id, codigo, nombre, estado) "
                        + "values (?, ?, ?, ?, 'DISPONIBLE') returning id",
                Integer.class, sede, tipo, codigo, nombre);
    }
}
