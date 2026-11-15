package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.valley.ubicate.config.TestDatabaseResetConfig;
import com.valley.ubicate.dto.ActivateRequest;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.support.*;

@SpringBootTest(properties={"spring.config.import=", "app.mail-worker.enabled=false",
    "spring.datasource.url=${TEST_DB_URL_B5:jdbc:tc:postgresql:18:///ubicate_b5}",
    "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
    "spring.datasource.username=${TEST_DB_USERNAME:test}", "spring.datasource.password=${TEST_DB_PASSWORD:test}",
    "spring.flyway.clean-disabled=false",
    "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"})
@Import(TestDatabaseResetConfig.class)
@DirtiesContext(classMode=DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class ActivationQueueIT {
    @TestConfiguration static class Config {
        @Bean @Primary TestClock testClock() { return new TestClock(); }
    }
    static class TestClock extends Clock {
        private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-11-06T12:00:00Z"));
        @Override public Instant instant() { return now.get(); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
        void avanzar(Duration duration) { now.updateAndGet(t -> t.plus(duration)); }
    }
    @Autowired ActivationQueueService queue;
    @Autowired ActivationMailWorker worker;
    @Autowired AccountService accounts;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestClock clock;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @MockBean JavaMailSender smtp;
    int userId;
    int mailId;
    @BeforeEach void fixture() {
        jdbc.update("insert into usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario,requiere_definir_contrasenia) select r.id,s.id,'Fixture','fixture@correounivalle.edu.co','hash-no-login','CREADO',true from rol r cross join sede s where r.nombre='ESTUDIANTE' and s.nombre='Palmira'");
        userId=jdbc.queryForObject("select id from usuario",Integer.class);
        jdbc.update("insert into envio_correo(destinatario_id,tipo,estado,procesamiento_async,creado_en,proximo_intento_en) values (?,'ACTIVACION','PENDIENTE',true,?,?)", userId, now(), now());
        mailId=jdbc.queryForObject("select id from envio_correo",Integer.class);
        when(smtp.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
    }
    LocalDateTime now() { return LocalDateTime.now(clock); }
    String estado() { return jdbc.queryForObject("select estado from envio_correo where id=?",String.class,mailId); }
    int intentos() { return jdbc.queryForObject("select intentos from envio_correo where id=?",Integer.class,mailId); }
    String raw(ActivationDispatch dispatch) { return dispatch.enlace().split("token=",2)[1]; }
    @Test void tokenConfirmadoAntesDeSmtpYCorreoPermiteActivar() throws Exception {
        var token=new AtomicReference<String>();
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(estado()).isEqualTo("ENVIANDO");
            var message=(MimeMessage)invocation.getArgument(0); message.saveChanges();
            var text=ActivationMailSenderTest.contenido(message,"text/plain");
            var matcher=java.util.regex.Pattern.compile("token=([0-9a-f]{64})").matcher(text);
            assertThat(matcher.find()).isTrue(); token.set(matcher.group(1));
            assertThat(jdbc.queryForObject("select token_hash from token_verificacion where usado_en is null",String.class)).isEqualTo(AccountService.hash(token.get())).isNotEqualTo(token.get());
            return null;
        }).when(smtp).send(any(MimeMessage.class));
        worker.procesar();
        assertThat(estado()).isEqualTo("ENVIADO");assertThat(intentos()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select enviado_en from envio_correo where id=?",LocalDateTime.class,mailId)).isEqualTo(now());
        assertThat(jdbc.queryForObject("select intento_id from envio_correo where id=?",UUID.class,mailId)).isNull();
        accounts.activate(ActivateRequest.builder().token(token.get()).contrasenia("NuevaPassword1").build());
        assertThat(jdbc.queryForObject("select estado_usuario from usuario where id=?",String.class,userId)).isEqualTo("VERIFICADO");
    }
    @Test void tresFallosAplicanBackoffYTerminanSinFiltrarError() {
        doThrow(new MailSendException("token=secreto-no-guardar")).when(smtp).send(any(MimeMessage.class));
        worker.procesar();assertThat(intentos()).isEqualTo(1);assertThat(estado()).isEqualTo("PENDIENTE");
        assertThat(jdbc.queryForObject("select proximo_intento_en from envio_correo where id=?",LocalDateTime.class,mailId)).isEqualTo(now().plusMinutes(1));
        worker.procesar();assertThat(intentos()).isEqualTo(1);
        clock.avanzar(Duration.ofMinutes(1));worker.procesar();assertThat(intentos()).isEqualTo(2);
        assertThat(jdbc.queryForObject("select proximo_intento_en from envio_correo where id=?",LocalDateTime.class,mailId)).isEqualTo(now().plusMinutes(5));
        clock.avanzar(Duration.ofMinutes(5));worker.procesar();assertThat(intentos()).isEqualTo(3);assertThat(estado()).isEqualTo("FALLIDO");
        assertThat(queue.candidatos()).isEmpty();
        assertThat(jdbc.queryForObject("select error from envio_correo where id=?",String.class,mailId)).isEqualTo("SMTP_ERROR");
        assertThat(jdbc.queryForObject("select count(*) from token_verificacion",Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from token_verificacion where usado_en is null",Integer.class)).isEqualTo(1);
        verify(smtp,times(3)).send(any(MimeMessage.class));
    }
    @Test void dosReservasConcurrentesSoloUnaEmiteToken() throws Exception {
        var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            Callable<Boolean> action=()->{start.await();return queue.preparar(mailId).isPresent();};
            var a=pool.submit(action);var b=pool.submit(action);start.countDown();
            assertThat(List.of(a.get(30,TimeUnit.SECONDS),b.get(30,TimeUnit.SECONDS))).containsExactlyInAnyOrder(true,false);
        }
        assertThat(intentos()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from token_verificacion",Integer.class)).isEqualTo(1);
    }
    @Test void recuperaReservaVencidaEIgnoraResultadoDelIntentoAnterior() {
        var old=queue.preparar(mailId).orElseThrow();clock.avanzar(Duration.ofMinutes(5));
        assertThat(queue.candidatos()).containsExactly(mailId);
        var next=queue.preparar(mailId).orElseThrow();
        assertThat(next.intentoId()).isNotEqualTo(old.intentoId());assertThat(raw(next)).isNotEqualTo(raw(old));
        assertThat(jdbc.queryForObject("select usado_en from token_verificacion where token_hash=?",LocalDateTime.class,AccountService.hash(raw(old)))).isNotNull();
        queue.completar(old,true);assertThat(estado()).isEqualTo("ENVIANDO");
        assertThat(queue.puedeEnviar(old)).isFalse();assertThat(queue.puedeEnviar(next)).isTrue();
        queue.completar(next,true);assertThat(estado()).isEqualTo("ENVIADO");assertThat(intentos()).isEqualTo(2);
    }
    @Test void tercerIntentoAbandonadoTerminaFallidoSinCuartoToken() {
        for(int i=0;i<3;i++) { assertThat(queue.preparar(mailId)).isPresent();clock.avanzar(Duration.ofMinutes(5)); }
        assertThat(queue.preparar(mailId)).isEmpty();assertThat(estado()).isEqualTo("FALLIDO");assertThat(intentos()).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from token_verificacion",Integer.class)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select error from envio_correo where id=?",String.class,mailId)).isEqualTo("RESERVA_VENCIDA");
        verifyNoInteractions(smtp);
    }
    @Test void activacionCancelaReservaYRespuestaTardiaNoLaReabre() {
        var dispatch=queue.preparar(mailId).orElseThrow();
        accounts.activate(ActivateRequest.builder().token(raw(dispatch)).contrasenia("NuevaPassword1").build());
        assertThat(queue.puedeEnviar(dispatch)).isFalse();queue.completar(dispatch,true);
        assertThat(estado()).isEqualTo("CANCELADO");assertThat(queue.candidatos()).isEmpty();verifyNoInteractions(smtp);
    }
    @Test void suspensionAntesDeSmtpCancelaTarea() {
        var dispatch=queue.preparar(mailId).orElseThrow();jdbc.update("update usuario set estado_usuario='SUSPENDIDO' where id=?",userId);
        assertThat(queue.puedeEnviar(dispatch)).isFalse();assertThat(estado()).isEqualTo("CANCELADO");
        queue.completar(dispatch,false);assertThat(estado()).isEqualTo("CANCELADO");verifyNoInteractions(smtp);
    }
    @Test void falloAlReservarRevierteTokenConsumidoYTokenNuevo() {
        String anterior="ab".repeat(32);
        jdbc.update("insert into token_verificacion(usuario_id,token_hash,proposito,creado_en,expira_en) values (?,?,'ACTIVACION_CUENTA',?,?)",userId,AccountService.hash(anterior),now(),now().plusHours(24));
        jdbc.execute("create function fallo_b5() returns trigger language plpgsql as $$ begin if new.estado='ENVIANDO' then raise exception 'fallo controlado'; end if; return new; end $$");
        jdbc.execute("create trigger fallo_b5 before update on envio_correo for each row execute function fallo_b5()");
        assertThatThrownBy(()->queue.preparar(mailId)).isInstanceOf(RuntimeException.class);
        assertThat(estado()).isEqualTo("PENDIENTE");assertThat(intentos()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from token_verificacion",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select usado_en from token_verificacion where token_hash=?",LocalDateTime.class,AccountService.hash(anterior))).isNull();
        verifyNoInteractions(smtp);
    }
    @Test void historicosOtrosTiposYReservasVigentesNoSeSeleccionan() {
        jdbc.update("update envio_correo set procesamiento_async=false where id=?",mailId);
        jdbc.update("insert into envio_correo(destinatario_id,tipo,estado,procesamiento_async,proximo_intento_en) values (?,'RESERVA','PENDIENTE',true,?)",userId,now());
        assertThat(queue.candidatos()).isEmpty();assertThat(queue.preparar(mailId)).isEmpty();worker.procesar();
        assertThat(estado()).isEqualTo("PENDIENTE");verifyNoInteractions(smtp);
    }
    @Test void skipLockedNoEsperaUsuarioOcupado() throws Exception {
        var locked=new CountDownLatch(1);var release=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(1)) {
            var holding=pool.submit(()->new TransactionTemplate(transactions).execute(status->{
                jdbc.queryForObject("select id from usuario where id=? for update",Integer.class,userId);locked.countDown();
                try {if(!release.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("Timeout de prueba");}
                catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
                return null;
            }));
            assertThat(locked.await(10,TimeUnit.SECONDS)).isTrue();
            try { assertThat(queue.preparar(mailId)).isEmpty(); }
            finally { release.countDown(); }
            holding.get(10,TimeUnit.SECONDS);
        }
        assertThat(queue.preparar(mailId)).isPresent();
    }
    @Test void seleccionLimitaVeinteYRespetaVencimiento() {
        jdbc.update("insert into usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario,requiere_definir_contrasenia) select r.id,s.id,'Masivo','fixture'||n||'@correounivalle.edu.co','hash','CREADO',true from rol r cross join sede s cross join generate_series(1,21) n where r.nombre='ESTUDIANTE' and s.nombre='Palmira'");
        jdbc.update("insert into envio_correo(destinatario_id,tipo,estado,procesamiento_async,proximo_intento_en) select id,'ACTIVACION','PENDIENTE',true,? from usuario where id<>?",now(),userId);
        assertThat(queue.candidatos()).hasSize(20);
        jdbc.update("update envio_correo set proximo_intento_en=?",now().plusSeconds(1));assertThat(queue.candidatos()).isEmpty();
    }
}
