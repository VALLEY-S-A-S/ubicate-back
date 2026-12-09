package com.valley.ubicate.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.valley.ubicate.config.TestDatabaseResetConfig;
import com.valley.ubicate.repository.RecordatorioClaseCorreoRepository;
import com.valley.ubicate.repository.UsuarioRepository;
import com.valley.ubicate.security.JwtService;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = {"spring.config.import=", "app.push.enabled=true", "app.mail-worker.enabled=false",
        "spring.datasource.url=${TEST_DB_URL_B6:jdbc:tc:postgresql:18:///ubicate_b6}",
        "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
        "spring.datasource.username=${TEST_DB_USERNAME:test}", "spring.datasource.password=${TEST_DB_PASSWORD:test}",
        "spring.flyway.clean-disabled=false", "test.db.reset=true",
        "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"})
@Import(TestDatabaseResetConfig.class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class PushFlowIT {
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtService jwt;
    @Autowired UsuarioRepository users;
    @Autowired RecordatorioClaseCorreoRepository correosClase;
    @Autowired PlatformTransactionManager transactions;
    @Autowired PushQueue queue;
    @MockBean PushTransport transport;
    // Prevent scheduler interference; each test invokes a real worker explicitly.
    @MockBean PushWorker scheduledWorker;
    @MockBean ClaseRecordatorioWorker scheduledClassReminder;
    private final UUID installation = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private int owner, reservation, notice, reportNotice;
    private String ownerToken, otherToken;

    @BeforeEach void fixture() {
        owner = user("push-owner@correounivalle.edu.co");
        int other = user("push-other@correounivalle.edu.co");
        ownerToken = jwt.generateToken(users.findByCorreoInstitucional("push-owner@correounivalle.edu.co").orElseThrow());
        otherToken = jwt.generateToken(users.findByCorreoInstitucional("push-other@correounivalle.edu.co").orElseThrow());
        reservation = jdbc.queryForObject("""
            INSERT INTO reserva(solicitante_id,espacio_id,inicio,fin,estado,creada_en)
            VALUES (?,(SELECT min(id) FROM espacio),(now() AT TIME ZONE 'America/Bogota')+interval '1 day',
                (now() AT TIME ZONE 'America/Bogota')+interval '25 hours','CONFIRMADA',localtimestamp) RETURNING id
            """, Integer.class, owner);
        notice = jdbc.queryForObject("""
            INSERT INTO notificacion_reserva(reserva_id,destinatario_id,tipo_evento)
            VALUES (?,?,'CREACION') RETURNING id
            """, Integer.class, reservation, owner);
        int report = jdbc.queryForObject("""
            INSERT INTO reporte(espacio_id,tipo_anomalia_id,reportado_por,descripcion,estado,creado_en)
            VALUES ((SELECT min(id) FROM espacio),(SELECT min(id) FROM tipo_anomalia),?,
                'Push integration test','PENDIENTE',localtimestamp) RETURNING id
            """, Integer.class, other);
        reportNotice = jdbc.queryForObject("""
            INSERT INTO notificacion_reporte(reporte_id,destinatario_id,creada_en)
            VALUES (?,?,localtimestamp) RETURNING id
            """, Integer.class, report, owner);
    }

    private int user(String email) {
        return jdbc.queryForObject("""
            INSERT INTO usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,
                estado_usuario,requiere_definir_contrasenia)
            SELECT r.id,s.id,'Push test',?,'not-used-for-login','VERIFICADO',false
            FROM rol r CROSS JOIN sede s WHERE r.nombre='ADMIN' AND s.nombre='Palmira' RETURNING usuario.id
            """, Integer.class, email);
    }

    private String register(String fcmToken) throws Exception {
        var response = mvc.perform(put("/api/dispositivos-push/" + installation)
                .header("Authorization", "Bearer " + ownerToken).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("token", fcmToken))))
                .andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsString()).get("vinculoId").asText();
    }

    private PushWorker worker() { return new PushWorker(jdbc, transactions, transport); }
    private int queued() { return jdbc.queryForObject("SELECT count(*) FROM envio_push", Integer.class); }

    @Test void registrationIsIdempotentAndTokenRotationChangesBinding() throws Exception {
        String first = register("test-fcm-one");
        assertThat(register("test-fcm-one")).isEqualTo(first);
        assertThat(register("test-fcm-two")).isNotEqualTo(first);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM dispositivo_push", Integer.class)).isEqualTo(1);
    }

    @Test void simultaneousRegistrationKeepsOneBinding() throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<String> action = () -> { start.await(); return register("test-fcm"); };
            var first = pool.submit(action);
            var second = pool.submit(action);
            start.countDown();
            assertThat(first.get(30, TimeUnit.SECONDS)).isEqualTo(second.get(30, TimeUnit.SECONDS));
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM dispositivo_push", Integer.class)).isEqualTo(1);
    }

    @Test void logoutConcurrentWithRegistrationLeavesNoAuthorizedDevice() throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var registration = pool.submit(() -> {
                start.await();
                return mvc.perform(put("/api/dispositivos-push/" + installation)
                        .header("Authorization", "Bearer " + ownerToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"test-fcm\"}")).andReturn().getResponse().getStatus();
            });
            var logout = pool.submit(() -> {
                start.await();
                mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"correoInstitucional\":\"push-owner@correounivalle.edu.co\"}"))
                        .andExpect(status().isOk());
                return null;
            });
            start.countDown();
            assertThat(registration.get(30, TimeUnit.SECONDS)).isIn(200, 401);
            logout.get(30, TimeUnit.SECONDS);
        }
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM dispositivo_push d JOIN usuario u ON u.id=d.usuario_id
            WHERE d.activo AND d.token_version=u.token_version
            """, Integer.class)).isZero();
    }

    @Test void onlyTheRecipientCanReadNoticesAndGetDoesNotMarkRead() throws Exception {
        for (String path : new String[]{"/api/notificaciones/" + reportNotice,
                "/api/notificaciones/reservas/" + notice}) {
            mvc.perform(get(path).header("Authorization", "Bearer " + ownerToken)).andExpect(status().isOk());
            mvc.perform(get(path).header("Authorization", "Bearer " + otherToken)).andExpect(status().isNotFound());
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notificacion_reserva WHERE leida_en IS NOT NULL", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notificacion_reporte WHERE leida_en IS NOT NULL", Integer.class)).isZero();
    }

    @Test void deletingAnotherAccountsInstallationDoesNotUnlinkIt() throws Exception {
        register("test-fcm");
        mvc.perform(delete("/api/dispositivos-push/" + installation).header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM dispositivo_push", Integer.class)).isEqualTo(1);
        mvc.perform(delete("/api/dispositivos-push/" + installation).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM dispositivo_push", Integer.class)).isZero();
    }

    @Test void revokedJwtCannotRegisterAgain() throws Exception {
        register("test-fcm");
        jdbc.update("UPDATE usuario SET token_version=token_version+1 WHERE id=?", owner);
        mvc.perform(put("/api/dispositivos-push/" + installation).header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"new-test-fcm\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test void registeringDoesNotReplayHistoryAndQueueRollsBackAndDeduplicates() throws Exception {
        queue.reserva(reservation, "CREACION");
        assertThat(queued()).isZero();
        register("test-fcm");
        assertThat(queued()).isZero();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            queue.reserva(reservation, "CREACION");
            status.setRollbackOnly();
        });
        assertThat(queued()).isZero();
        queue.reserva(reservation, "CREACION");
        queue.reserva(reservation, "CREACION");
        assertThat(queued()).isEqualTo(1);
    }

    @Test void concurrentWorkersDoNotSendTheSameClaimedTask() throws Exception {
        register("test-fcm"); queue.reserva(reservation, "CREACION");
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(call -> { entered.countDown();
            if (!release.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("Test sender timeout");
            return null;
        }).when(transport).enviar(anyString(), anyMap(), anyLong());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> worker().procesar());
            try {
                assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
                pool.submit(() -> worker().procesar()).get(10, TimeUnit.SECONDS);
            } finally { release.countDown(); }
            first.get(10, TimeUnit.SECONDS);
        }
        verify(transport, times(1)).enviar(anyString(), anyMap(), anyLong());
        assertThat(jdbc.queryForObject("SELECT estado FROM envio_push", String.class)).isEqualTo("ENVIADO");
    }

    @Test void anExpiredLeaseIsRecoveredAndRevokedSessionsAreCancelled() throws Exception {
        register("test-fcm"); queue.reserva(reservation, "CREACION");
        jdbc.update("UPDATE envio_push SET estado='ENVIANDO',intentos=1,bloqueado_hasta=now()-interval '1 minute'");
        worker().procesar();
        assertThat(jdbc.queryForObject("SELECT estado FROM envio_push", String.class)).isEqualTo("ENVIADO");
        assertThat(jdbc.queryForObject("SELECT intentos FROM envio_push", Integer.class)).isEqualTo(2);
        verify(transport).enviar(anyString(), anyMap(), anyLong());
        jdbc.update("UPDATE envio_push SET estado='PENDIENTE',siguiente_en=now()");
        jdbc.update("UPDATE usuario SET token_version=token_version+1 WHERE id=?", owner);
        worker().procesar();
        assertThat(jdbc.queryForObject("SELECT estado FROM envio_push", String.class)).isEqualTo("CANCELADO");
        verifyNoMoreInteractions(transport);
    }

    @Test void completedReportIsPushedOnlyToItsCreator() throws Exception {
        register("test-fcm");
        int ownReport = jdbc.queryForObject("""
            INSERT INTO reporte(espacio_id,tipo_anomalia_id,reportado_por,descripcion,estado,creado_en)
            VALUES ((SELECT min(id) FROM espacio),(SELECT min(id) FROM tipo_anomalia),?,
                'Reporte propio','COMPLETADO',localtimestamp) RETURNING id
            """, Integer.class, owner);
        int foreignReport = jdbc.queryForObject("SELECT reporte_id FROM notificacion_reporte WHERE id=?", Integer.class, reportNotice);
        jdbc.update("UPDATE reporte SET estado='COMPLETADO' WHERE id=?", foreignReport);
        queue.reporteEstado(foreignReport);
        queue.reporteEstado(ownReport);
        queue.reporteEstado(ownReport);
        assertThat(queued()).isEqualTo(1);
        worker().procesar();
        assertThat(jdbc.queryForObject("SELECT estado FROM envio_push", String.class)).isEqualTo("ENVIADO");
        verify(transport).enviar(anyString(), org.mockito.ArgumentMatchers.argThat(d ->
            "REPORTE_ESTADO".equals(d.get("categoria")) && String.valueOf(ownReport).equals(d.get("recursoId"))), anyLong());
    }

    @Test void emailClaimIsIdempotentRetriableAndNeverDeletesTheRow() {
        int franja = jdbc.queryForObject("""
            WITH p AS (INSERT INTO programa(nombre) VALUES ('Correo clase') RETURNING id),
            a AS (INSERT INTO asignatura(codigo,nombre) VALUES ('MAIL-1','Correo') RETURNING id),
            g AS (INSERT INTO grupo(programa_id,asignatura_id,periodo_id,docente_id,codigo)
                SELECT p.id,a.id,(SELECT min(id) FROM periodo_academico),?,'G-MAIL' FROM p,a RETURNING id)
            INSERT INTO franja_academica(grupo_id,dia_semana,hora_inicio,hora_fin)
            SELECT g.id,1,'10:00','12:00' FROM g RETURNING id
            """, Integer.class, owner);
        var fecha = java.time.LocalDate.of(2026, 12, 9);

        assertThat(correosClase.reclamar(franja, fecha, owner)).isTrue();
        assertThat(correosClase.reclamar(franja, fecha, owner)).isFalse();
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM recordatorio_clase_correo
            WHERE franja_id=? AND fecha_clase=? AND destinatario_id=?
            """, Integer.class, franja, fecha, owner)).isEqualTo(1);

        correosClase.marcarFallido(franja, fecha, owner, "SMTP");
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM recordatorio_clase_correo
            WHERE franja_id=? AND fecha_clase=? AND destinatario_id=?
            """, Integer.class, franja, fecha, owner)).isEqualTo(1);
        assertThat(correosClase.reclamar(franja, fecha, owner)).isTrue();
        assertThat(jdbc.queryForObject("""
            SELECT intentos FROM recordatorio_clase_correo
            WHERE franja_id=? AND fecha_clase=? AND destinatario_id=?
            """, Integer.class, franja, fecha, owner)).isEqualTo(2);

        correosClase.marcarEnviado(franja, fecha, owner);
        assertThat(correosClase.reclamar(franja, fecha, owner)).isFalse();

        jdbc.update("""
            UPDATE recordatorio_clase_correo
            SET estado='ENVIANDO', actualizado_en=localtimestamp - interval '6 minutes'
            WHERE franja_id=? AND fecha_clase=? AND destinatario_id=?
            """, franja, fecha, owner);
        assertThat(correosClase.reclamar(franja, fecha, owner)).isTrue();
    }

    @Test void classReminderIsQueuedOnceAndCancelledIfTheSlotIsRetired() throws Exception {
        register("test-fcm");
        int franja = jdbc.queryForObject("""
            WITH p AS (INSERT INTO programa(nombre) VALUES ('Push') RETURNING id),
            a AS (INSERT INTO asignatura(codigo,nombre) VALUES ('PUSH-1','Cálculo') RETURNING id),
            g AS (INSERT INTO grupo(programa_id,asignatura_id,periodo_id,docente_id,codigo)
                SELECT p.id,a.id,(SELECT min(id) FROM periodo_academico),?,'G-PUSH' FROM p,a RETURNING id)
            INSERT INTO franja_academica(grupo_id,dia_semana,hora_inicio,hora_fin)
            SELECT g.id,1,'10:00','12:00' FROM g RETURNING id
            """, Integer.class, owner);
        int grupo = jdbc.queryForObject("SELECT grupo_id FROM franja_academica WHERE id=?", Integer.class, franja);
        var manana = java.time.LocalDate.now(java.time.ZoneId.of("America/Bogota")).plusDays(1);
        queue.clase(franja, manana, grupo, owner, "Cálculo · 10:00 · AULA", manana.atTime(10, 0));
        queue.clase(franja, manana, grupo, owner, "Cálculo · 10:00 · AULA", manana.atTime(10, 0));
        assertThat(queued()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM recordatorio_clase", Integer.class)).isEqualTo(1);
        worker().procesar();
        assertThat(jdbc.queryForObject("SELECT estado FROM envio_push", String.class)).isEqualTo("ENVIADO");
        verify(transport).enviar(anyString(), org.mockito.ArgumentMatchers.argThat(d -> "CLASE".equals(d.get("categoria"))), anyLong());
        jdbc.update("UPDATE envio_push SET estado='PENDIENTE',siguiente_en=now()");
        jdbc.update("UPDATE franja_academica SET activa=false WHERE id=?", franja);
        worker().procesar();
        assertThat(jdbc.queryForObject("SELECT estado FROM envio_push", String.class)).isEqualTo("CANCELADO");
    }
}
