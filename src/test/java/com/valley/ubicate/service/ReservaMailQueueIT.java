package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Properties;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import com.valley.ubicate.config.TestDatabaseResetConfig;

@SpringBootTest(properties = {"spring.config.import=", "app.mail-worker.enabled=false",
        "spring.datasource.url=${TEST_DB_URL_B6:jdbc:tc:postgresql:18:///ubicate_b6}",
        "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
        "spring.datasource.username=${TEST_DB_USERNAME:test}", "spring.datasource.password=${TEST_DB_PASSWORD:test}",
        "spring.flyway.clean-disabled=false", "test.db.reset=true",
        "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"})
@Import(TestDatabaseResetConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class ReservaMailQueueIT {

    @Autowired
    ReservaMailWorker worker;

    @Autowired
    JdbcTemplate jdbc;

    @MockBean
    org.springframework.mail.javamail.JavaMailSender smtp;

    int reservaId;
    int mailId;

    @BeforeEach
    void fixture() {
        jdbc.update("insert into usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario,requiere_definir_contrasenia) "
                + "select r.id,s.id,'Solicitante','sol@correounivalle.edu.co','hash','VERIFICADO',false from rol r cross join sede s where r.nombre='ESTUDIANTE' and s.nombre='Palmira'");
        jdbc.update("insert into usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario,requiere_definir_contrasenia) "
                + "select r.id,s.id,'Admin','adminit@correounivalle.edu.co','hash','VERIFICADO',false from rol r cross join sede s where r.nombre='ADMIN' and s.nombre='Palmira'");
        int solicitanteId = jdbc.queryForObject(
                "select id from usuario where correo_institucional='sol@correounivalle.edu.co'", Integer.class);
        int adminId = jdbc.queryForObject(
                "select id from usuario where correo_institucional='adminit@correounivalle.edu.co'", Integer.class);
        int espacioId = jdbc.queryForObject("select min(id) from espacio", Integer.class);
        jdbc.update("insert into reserva(solicitante_id,espacio_id,inicio,fin,estado,creada_en) values (?,?,?,?, 'CONFIRMADA', ?)",
                solicitanteId, espacioId, LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(1).plusHours(1),
                LocalDateTime.now());
        reservaId = jdbc.queryForObject("select max(id) from reserva", Integer.class);
        jdbc.update("insert into envio_correo(destinatario_id,reserva_id,tipo,estado,procesamiento_async,creado_en,proximo_intento_en) "
                + "values (?,?,?,?,true,?,?)", adminId, reservaId, "RESERVA_OPERATIVA", "PENDIENTE",
                LocalDateTime.now(), LocalDateTime.now());
        mailId = jdbc.queryForObject("select max(id) from envio_correo", Integer.class);
        when(smtp.createMimeMessage()).thenAnswer(
                invocation -> new MimeMessage(Session.getInstance(new Properties())));
    }

    String estado() {
        return jdbc.queryForObject("select estado from envio_correo where id=?", String.class, mailId);
    }

    @Test
    void workerConstruyeDatosEnTransaccionYEnvia() {
        worker.procesar();

        assertThat(estado()).isEqualTo("ENVIADO");
        verify(smtp).send(any(MimeMessage.class));
    }

    @Test
    void reservaCanceladaAntesDelEnvioCancelaLaTarea() {
        jdbc.update("update reserva set estado='CANCELADA', cancelada_en=? where id=?", LocalDateTime.now(), reservaId);

        worker.procesar();

        assertThat(estado()).isEqualTo("CANCELADO");
        verify(smtp, never()).send(any(MimeMessage.class));
    }
}
