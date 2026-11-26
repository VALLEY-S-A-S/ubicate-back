package com.valley.ubicate.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

/**
 * V27 sobre un esquema que ya contiene filas de cambio_puntual_aula en su
 * formato original (solo ligadas a una ocupación, sin franja ni fecha).
 * Comprueba que la migración no pierde filas, rellena el contexto de clase y
 * deja los CHECK guardados por franja_id para que el legado siga siendo válido.
 * Requiere Docker: usa Testcontainers con PostgreSQL.
 */
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=${TEST_DB_URL_B7:jdbc:tc:postgresql:18:///ubicate_b7}",
        "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
        "spring.datasource.username=${TEST_DB_USERNAME:test}",
        "spring.datasource.password=${TEST_DB_PASSWORD:test}",
        "spring.flyway.clean-disabled=false",
        "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@org.springframework.test.context.ActiveProfiles("test")
class CambioPuntualAulaMigrationIT {

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void v27ConservaLasFilasLegadoYRellenaElContextoDeClase() {
        Flyway hasta26 = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .target(MigrationVersion.fromVersion("26"))
                .cleanDisabled(false)
                .load();
        hasta26.clean();
        hasta26.migrate();

        int sede = jdbc.queryForObject("select id from sede where nombre='Palmira'", Integer.class);
        int tipo = jdbc.queryForObject("select min(id) from tipo_espacio", Integer.class);
        int docente = jdbc.queryForObject(
                "insert into usuario(rol_id, sede_id, nombre, correo_institucional, contrasenia_hash, estado_usuario) "
                        + "select r.id, ?, 'Docente', 'docente-migracion@example.com', 'hash', 'VERIFICADO' "
                        + "from rol r where r.nombre='DOCENTE' returning id",
                Integer.class, sede);
        int espacioA = jdbc.queryForObject(
                "insert into espacio(sede_id, tipo_espacio_id, codigo, nombre, estado) "
                        + "values (?, ?, 'MIG-A', 'Aula MIG-A', 'DISPONIBLE') returning id",
                Integer.class, sede, tipo);
        int espacioB = jdbc.queryForObject(
                "insert into espacio(sede_id, tipo_espacio_id, codigo, nombre, estado) "
                        + "values (?, ?, 'MIG-B', 'Aula MIG-B', 'DISPONIBLE') returning id",
                Integer.class, sede, tipo);
        int programa = jdbc.queryForObject(
                "select id from programa where nombre='Ingeniería de Sistemas'", Integer.class);
        int asignatura = jdbc.queryForObject(
                "select id from asignatura where codigo='IS-101'", Integer.class);
        int periodo = jdbc.queryForObject(
                "select id from periodo_academico where nombre='2026-2'", Integer.class);
        int grupo = jdbc.queryForObject(
                "insert into grupo(programa_id, asignatura_id, periodo_id, docente_id, codigo) "
                        + "values (?, ?, ?, ?, 'GRP-MIGRA-26') returning id",
                Integer.class, programa, asignatura, periodo, docente);
        int franja = jdbc.queryForObject(
                "insert into franja_academica(grupo_id, dia_semana, hora_inicio, hora_fin) "
                        + "values (?, 2, TIME '08:00', TIME '10:00') returning id",
                Integer.class, grupo);
        jdbc.queryForObject(
                "insert into asignacion_espacio(franja_id, espacio_id, asignado_por, vigente_desde, vigente_hasta) "
                        + "values (?, ?, ?, DATE '2026-08-01', DATE '2026-12-15') returning id",
                Integer.class, franja, espacioA, docente);
        int ocupacionConFranja = jdbc.queryForObject(
                "insert into ocupacion_espacio(espacio_id, franja_id, inicio, fin) "
                        + "values (?, ?, TIMESTAMP '2026-12-01 08:00:00', TIMESTAMP '2026-12-01 10:00:00') returning id",
                Integer.class, espacioA, franja);
        int ocupacionSinFranja = jdbc.queryForObject(
                "insert into ocupacion_espacio(espacio_id, inicio, fin) "
                        + "values (?, TIMESTAMP '2026-12-02 08:00:00', TIMESTAMP '2026-12-02 10:00:00') returning id",
                Integer.class, espacioB);

        int legadoConFranja = jdbc.queryForObject(
                "insert into cambio_puntual_aula(ocupacion_id, espacio_anterior_id, espacio_nuevo_id, "
                        + "solicitado_por, fecha_cambio) "
                        + "values (?, ?, ?, ?, TIMESTAMP '2026-11-20 10:00:00') returning id",
                Integer.class, ocupacionConFranja, espacioA, espacioB, docente);
        int legadoSinFranja = jdbc.queryForObject(
                "insert into cambio_puntual_aula(ocupacion_id, espacio_anterior_id, espacio_nuevo_id, "
                        + "solicitado_por, fecha_cambio) "
                        + "values (?, ?, ?, ?, TIMESTAMP '2026-11-21 10:00:00') returning id",
                Integer.class, ocupacionSinFranja, espacioB, espacioA, docente);
        int totalLegado = jdbc.queryForObject(
                "select count(*) from cambio_puntual_aula", Integer.class);

        Flyway hasta27 = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .target(MigrationVersion.fromVersion("27"))
                .load();
        hasta27.migrate();

        // (a) columnas agregadas
        assertThat(columnaExiste("franja_academica", "activa")).isTrue();
        assertThat(columnaExiste("cambio_puntual_aula", "franja_id")).isTrue();
        assertThat(columnaExiste("cambio_puntual_aula", "fecha_clase")).isTrue();
        assertThat(columnaExiste("cambio_puntual_aula", "tipo_evento")).isTrue();
        assertThat(columnaExiste("cambio_puntual_aula", "espacio_habitual_id")).isTrue();

        // (b) filas existentes preservadas y con el contexto rellenado
        assertThat(jdbc.queryForObject("select count(*) from cambio_puntual_aula", Integer.class))
                .isEqualTo(totalLegado);
        assertThat(jdbc.queryForObject(
                "select franja_id from cambio_puntual_aula where id=?", Integer.class, legadoConFranja))
                .isEqualTo(franja);
        assertThat(jdbc.queryForObject(
                "select fecha_clase from cambio_puntual_aula where id=?", java.time.LocalDate.class, legadoConFranja))
                .isEqualTo(java.time.LocalDate.of(2026, 12, 1));
        assertThat(jdbc.queryForObject(
                "select espacio_habitual_id from cambio_puntual_aula where id=?", Integer.class, legadoConFranja))
                .isEqualTo(espacioA);
        assertThat(jdbc.queryForObject(
                "select tipo_evento from cambio_puntual_aula where id=?", String.class, legadoConFranja))
                .isEqualTo("CAMBIO");
        assertThat(jdbc.queryForObject(
                "select ocupacion_id from cambio_puntual_aula where id=?", Integer.class, legadoConFranja))
                .isEqualTo(ocupacionConFranja);

        // la fila cuya ocupación no tiene franja sigue siendo legado: sin fecha,
        // y con el espacio habitual tomado del espacio anterior ya registrado
        assertThat(jdbc.queryForObject(
                "select franja_id from cambio_puntual_aula where id=?", Integer.class, legadoSinFranja))
                .isNull();
        assertThat(jdbc.queryForObject(
                "select fecha_clase from cambio_puntual_aula where id=?", java.time.LocalDate.class, legadoSinFranja))
                .isNull();
        assertThat(jdbc.queryForObject(
                "select espacio_habitual_id from cambio_puntual_aula where id=?", Integer.class, legadoSinFranja))
                .isEqualTo(espacioB);
        assertThat(jdbc.queryForObject(
                "select tipo_evento from cambio_puntual_aula where id=?", String.class, legadoSinFranja))
                .isEqualTo("CAMBIO");

        // franja nueva marcada vigente por defecto
        assertThat(jdbc.queryForObject(
                "select activa from franja_academica where id=?", Boolean.class, franja)).isTrue();

        // (c) índice y constraints
        assertThat(indiceExiste("idx_cambio_puntual_franja_fecha_id")).isTrue();
        assertThat(constraintExiste("ck_cambio_puntual_tipo")).isTrue();
        assertThat(constraintExiste("ck_cambio_puntual_fecha_requerida")).isTrue();
        assertThat(constraintExiste("ck_cambio_puntual_franja_sin_fecha")).isTrue();
        assertThat(constraintExiste("ck_cambio_puntual_habitual")).isTrue();
        assertThat(constraintExiste("ck_cambio_puntual_contexto")).isTrue();
        assertThat(constraintExiste("fk_cambio_puntual_franja")).isTrue();
        assertThat(constraintExiste("fk_cambio_puntual_espacio_habitual")).isTrue();

        // una fila nueva sin ocupación, solo con franja + fecha, es válida
        assertThat(jdbc.queryForObject(
                "insert into cambio_puntual_aula(franja_id, fecha_clase, espacio_anterior_id, espacio_nuevo_id, "
                        + "espacio_habitual_id, solicitado_por, fecha_cambio, tipo_evento) "
                        + "values (?, DATE '2026-12-04', ?, ?, ?, ?, TIMESTAMP '2026-11-25 10:00:00', 'CAMBIO') "
                        + "returning id",
                Integer.class, franja, espacioA, espacioB, espacioA, docente))
                .isNotNull();

        // el CHECK de tipo solo aplica cuando hay franja
        assertThatThrownBy(() -> jdbc.update(
                "insert into cambio_puntual_aula(franja_id, fecha_clase, espacio_anterior_id, espacio_nuevo_id, "
                        + "espacio_habitual_id, solicitado_por, fecha_cambio, tipo_evento) "
                        + "values (?, DATE '2026-12-05', ?, ?, ?, ?, TIMESTAMP '2026-11-25 10:00:00', 'OTRO')",
                franja, espacioA, espacioB, espacioA, docente))
                .isInstanceOf(DataAccessException.class);

        // la FK de franja quedó activa
        assertThatThrownBy(() -> jdbc.update(
                "insert into cambio_puntual_aula(franja_id, fecha_clase, espacio_anterior_id, espacio_nuevo_id, "
                        + "espacio_habitual_id, solicitado_por, fecha_cambio, tipo_evento) "
                        + "values (999999, DATE '2026-12-06', ?, ?, ?, ?, TIMESTAMP '2026-11-25 10:00:00', 'CAMBIO')",
                espacioA, espacioB, espacioA, docente))
                .isInstanceOf(DataAccessException.class);
    }

    private boolean columnaExiste(String tabla, String columna) {
        return jdbc.queryForObject(
                "select count(*) from information_schema.columns "
                        + "where table_schema='public' and table_name=? and column_name=?",
                Integer.class, tabla, columna) > 0;
    }

    private boolean indiceExiste(String indice) {
        return jdbc.queryForObject(
                "select count(*) from pg_indexes where schemaname='public' and indexname=?",
                Integer.class, indice) > 0;
    }

    private boolean constraintExiste(String constraint) {
        return jdbc.queryForObject(
                "select count(*) from pg_constraint where conname=? and connamespace='public'::regnamespace",
                Integer.class, constraint) > 0;
    }
}
