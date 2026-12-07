package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import com.valley.ubicate.enums.TipoEventoCambioAula;
import com.valley.ubicate.exception.CambioPuntualAulaException;
import com.valley.ubicate.exception.CodigoErrorAula;
import com.valley.ubicate.repository.CambioPuntualAulaRepository;

/**
 * Concurrencia y semántica de base de datos del doble bloqueo: dos cambios
 * simultáneos al mismo salón, bloqueo del habitual y del nuevo, liberación al
 * cancelar y fecha de evento acotada. Requiere Docker (Testcontainers).
 */
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=${TEST_DB_URL_B8:jdbc:tc:postgresql:18:///ubicate_b8}",
        "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
        "spring.datasource.username=${TEST_DB_USERNAME:test}",
        "spring.datasource.password=${TEST_DB_PASSWORD:test}",
        "spring.flyway.clean-disabled=false",
        "app.mail-worker.enabled=false",
        "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@org.springframework.test.context.ActiveProfiles("test")
class CambioPuntualAulaConcurrenteIT {

    // Reloj fijo: martes 2026-12-01 07:00 en America/Bogota, una hora antes
    // de que empiece la franja 08:00-10:00. Evita que el CI en UTC cambie la
    // fecha objetivo entre ejecuciones.
    static final ZoneId ZONA = ZoneId.of("America/Bogota");
    static final LocalDate FECHA = LocalDate.of(2026, 12, 1);
    static final LocalTime INICIO = LocalTime.of(8, 0);
    static final LocalTime FIN = LocalTime.of(10, 0);
    static final String ANA = "ana@hu25.example.com";
    static final String LUIS = "luis@hu25.example.com";

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojFijo {
        @Bean
        @Primary
        Clock relojHu25() {
            return Clock.fixed(LocalDateTime.of(2026, 12, 1, 7, 0).atZone(ZONA).toInstant(), ZONA);
        }
    }

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    CambioPuntualAulaService cambiosService;

    @Autowired
    DisponibilidadEspacioService disponibilidad;

    @Autowired
    CambioPuntualAulaRepository cambiosRepo;

    int franjaA;
    int franjaB;
    int salonHabitualA;
    int salonHabitualB;
    int salonDestino;
    int salonLibre;

    @BeforeEach
    void fixture() {
        limpiar();
        int sede = id("select id from sede where nombre='Palmira'");
        int tipo = id("select id from tipo_espacio where nombre='Salón'");
        int programa = id("select id from programa where nombre='Ingeniería de Sistemas'");
        int asignatura = id("select id from asignatura where codigo='IS-101'");
        int periodo = id("select id from periodo_academico where nombre='2026-2'");

        int ana = insertarDocente(ANA, "Ana Torres", sede);
        int luis = insertarDocente(LUIS, "Luis Gomez", sede);
        salonHabitualA = insertarEspacio(sede, tipo, "HU25-H1", "Salón H1");
        salonHabitualB = insertarEspacio(sede, tipo, "HU25-H2", "Salón H2");
        salonDestino = insertarEspacio(sede, tipo, "HU25-T", "Salón T");
        salonLibre = insertarEspacio(sede, tipo, "HU25-L", "Salón libre");

        int grupoA = insertarGrupo(programa, asignatura, periodo, ana, "GRP-HU25-A");
        int grupoB = insertarGrupo(programa, asignatura, periodo, luis, "GRP-HU25-B");
        franjaA = insertarFranja(grupoA);
        franjaB = insertarFranja(grupoB);
        insertarAsignacion(franjaA, salonHabitualA, ana);
        insertarAsignacion(franjaB, salonHabitualB, luis);
    }

    @Test
    void dosCambiosSimultaneosAlMismoSalonSoloUnoGana() throws Exception {
        var largada = new CountDownLatch(1);
        Callable<String> ana = () -> cambiar(ANA, franjaA);
        Callable<String> luis = () -> cambiar(LUIS, franjaB);

        String resultadoA;
        String resultadoL;
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futuroA = pool.submit(ana);
            var futuroL = pool.submit(luis);
            largada.countDown();
            resultadoA = futuroA.get(60, TimeUnit.SECONDS);
            resultadoL = futuroL.get(60, TimeUnit.SECONDS);
        }

        assertThat(List.of(resultadoA, resultadoL))
                .containsExactlyInAnyOrder("ok", CodigoErrorAula.SALON_NO_DISPONIBLE.name());
        assertThat(cambiosRepo.count()).isEqualTo(1);
        // El ganador puede ser Ana o Luis; el doble bloqueo cubre su habitual
        // y el destino compartido. Los salones ajenos siguen libres.
        int habitualGanador = "ok".equals(resultadoA) ? salonHabitualA : salonHabitualB;
        assertThat(disponibilidad.ocupados(
                List.of(habitualGanador, salonDestino), FECHA, INICIO, FIN))
                .containsExactlyInAnyOrder(habitualGanador, salonDestino);
        assertThat(disponibilidad.ocupados(List.of(salonLibre), FECHA, INICIO, FIN)).isEmpty();
    }

    @Test
    void dobleBloqueoCubreElSalonHabitualYElNuevo() {
        cambiosService.cambiar(ANA, franjaA, salonDestino);

        assertThat(disponibilidad.ocupados(
                List.of(salonHabitualA, salonDestino), FECHA, INICIO, FIN))
                .containsExactlyInAnyOrder(salonHabitualA, salonDestino);
        // un salón sin clase y sin cambio no se ve afectado
        assertThat(disponibilidad.ocupados(List.of(salonLibre), FECHA, INICIO, FIN)).isEmpty();
    }

    @Test
    void cancelarLiberaElSalonNuevoYConservaElHabitual() {
        cambiosService.cambiar(ANA, franjaA, salonDestino);
        cambiosService.cancelar(ANA, franjaA);

        assertThat(disponibilidad.ocupados(
                List.of(salonHabitualA, salonDestino), FECHA, INICIO, FIN))
                .containsExactly(salonHabitualA);
        assertThat(cambiosRepo.count()).isEqualTo(2);
        assertThat(cambiosRepo.findTopByFranjaIdAndFechaClaseOrderByIdDesc(franjaA, FECHA))
                .hasValueSatisfying(evento -> assertThat(evento.getTipoEvento())
                        .isEqualTo(TipoEventoCambioAula.CANCELACION));
    }

    @Test
    void eventoDeFranjaRetiradaNoBloquea() {
        cambiosService.cambiar(ANA, franjaA, salonDestino);
        jdbc.update("update franja_academica set activa=false where id=?", franjaA);

        assertThat(disponibilidad.ocupados(
                List.of(salonHabitualA, salonDestino), FECHA, INICIO, FIN)).isEmpty();
    }

    @Test
    void eventoNoSePropagaAOtraFecha() {
        cambiosService.cambiar(ANA, franjaA, salonDestino);
        LocalDate otraFecha = FECHA.plusDays(7);

        assertThat(disponibilidad.ocupados(List.of(salonDestino), otraFecha, INICIO, FIN))
                .isEmpty();
        // la clase recurrente sigue ocupando su salón habitual esa otra fecha
        assertThat(disponibilidad.ocupados(List.of(salonHabitualA), otraFecha, INICIO, FIN))
                .containsExactly(salonHabitualA);
    }

    private String cambiar(String correo, int franjaId) {
        try {
            cambiosService.cambiar(correo, franjaId, salonDestino);
            return "ok";
        } catch (CambioPuntualAulaException e) {
            return e.getCodigo().name();
        }
    }

    private void limpiar() {
        jdbc.update("delete from cambio_puntual_aula where franja_id in "
                + "(select id from franja_academica where grupo_id in "
                + "(select id from grupo where codigo like 'GRP-HU25-%'))");
        jdbc.update("delete from asignacion_espacio where franja_id in "
                + "(select id from franja_academica where grupo_id in "
                + "(select id from grupo where codigo like 'GRP-HU25-%'))");
        jdbc.update("delete from franja_academica where grupo_id in "
                + "(select id from grupo where codigo like 'GRP-HU25-%')");
        jdbc.update("delete from grupo where codigo like 'GRP-HU25-%'");
        jdbc.update("delete from usuario where correo_institucional like '%@hu25.example.com'");
        jdbc.update("delete from espacio where codigo like 'HU25-%'");
    }

    private int id(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    private int insertarDocente(String correo, String nombre, int sede) {
        return jdbc.queryForObject(
                "insert into usuario(rol_id, sede_id, nombre, correo_institucional, "
                        + "contrasenia_hash, estado_usuario) "
                        + "select r.id, ?, ?, ?, 'hash', 'VERIFICADO' from rol r "
                        + "where r.nombre='DOCENTE' returning id",
                Integer.class, sede, nombre, correo);
    }

    private int insertarEspacio(int sede, int tipo, String codigo, String nombre) {
        return jdbc.queryForObject(
                "insert into espacio(sede_id, tipo_espacio_id, codigo, nombre, estado) "
                        + "values (?, ?, ?, ?, 'DISPONIBLE') returning id",
                Integer.class, sede, tipo, codigo, nombre);
    }

    private int insertarGrupo(int programa, int asignatura, int periodo, int docente, String codigo) {
        return jdbc.queryForObject(
                "insert into grupo(programa_id, asignatura_id, periodo_id, docente_id, codigo) "
                        + "values (?, ?, ?, ?, ?) returning id",
                Integer.class, programa, asignatura, periodo, docente, codigo);
    }

    private int insertarFranja(int grupo) {
        return jdbc.queryForObject(
                "insert into franja_academica(grupo_id, dia_semana, hora_inicio, hora_fin) "
                        + "values (?, 2, TIME '08:00', TIME '10:00') returning id",
                Integer.class, grupo);
    }

    private int insertarAsignacion(int franja, int espacio, int docente) {
        return jdbc.queryForObject(
                "insert into asignacion_espacio(franja_id, espacio_id, asignado_por, "
                        + "vigente_desde, vigente_hasta) "
                        + "values (?, ?, ?, DATE '2026-08-01', DATE '2026-12-15') returning id",
                Integer.class, franja, espacio, docente);
    }
}
