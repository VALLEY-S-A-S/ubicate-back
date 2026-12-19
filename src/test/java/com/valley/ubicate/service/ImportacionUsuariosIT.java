package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.valley.ubicate.config.TestDatabaseResetConfig;
import com.valley.ubicate.dto.ImportacionDtos.*;
import com.valley.ubicate.exception.*;
import com.valley.ubicate.repository.UsuarioRepository;
import java.io.*;
import java.util.List;
import java.util.concurrent.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;

@SpringBootTest(properties={"spring.config.import=", "app.mail-worker.enabled=false","test.db.reset=true","spring.datasource.url=${TEST_DB_URL_B4:jdbc:tc:postgresql:18:///ubicate_b4}",
    "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
    "spring.datasource.username=${TEST_DB_USERNAME:test}","spring.datasource.password=${TEST_DB_PASSWORD:test}",
    "spring.flyway.clean-disabled=false",
    "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"})
@Import(TestDatabaseResetConfig.class)
@DirtiesContext(classMode=DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@org.springframework.test.context.ActiveProfiles("test")
class ImportacionUsuariosIT {
    @Autowired ImportacionUsuariosService service;
    @Autowired UsuariosExcel excel;
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountService accounts;
    @SpyBean UsuarioRepository usuarios;
    final String admin="admin@correounivalle.edu.co";
    @BeforeEach void fixture() {
        jdbc.update("insert into usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario) select r.id,s.id,'Admin',?,'hash-no-login','VERIFICADO' from rol r cross join sede s where r.nombre='ADMIN' and s.nombre='Palmira'",admin);
    }
    MockMultipartFile archivo(String... correos) throws Exception {
        try (var libro=new XSSFWorkbook(new ByteArrayInputStream(excel.plantilla())); var out=new ByteArrayOutputStream()) {
            for(int i=0;i<correos.length;i++) UsuariosExcelTest.fila(libro,i+1,"Usuario "+i,correos[i],i==0?"PROFESOR":"LOGISTICA");
            libro.write(out); return new MockMultipartFile("archivo","usuarios.xlsx",null,out.toByteArray());
        }
    }
    Creada importar() throws Exception { return service.importar(admin,archivo("nuevo@correounivalle.edu.co","otro@correounivalle.edu.co")); }
    int count(String tabla) { return jdbc.queryForObject("select count(*) from "+tabla,Integer.class); }
    @Test void creaUsuariosFilasYColaSinEmitirToken() throws Exception {
        var creada=importar();
        assertThat(creada.totalUsuarios()).isEqualTo(2);
        assertThat(count("usuario")).isEqualTo(3); assertThat(count("importacion_usuario_fila")).isEqualTo(2);
        assertThat(count("envio_correo")).isEqualTo(2); assertThat(count("token_verificacion")).isZero();
        assertThat(jdbc.queryForObject("select count(*) from usuario u join usuario a on a.correo_institucional=? where u.requiere_definir_contrasenia and u.estado_usuario='CREADO' and u.token_version=0 and u.sede_id=a.sede_id and u.contrasenia_hash like '$2%'",Integer.class,admin)).isEqualTo(2);
        var detalle=service.detalle(admin,creada.id());
        assertThat(detalle.correos().get("PENDIENTE")).isEqualTo(2L);
        assertThat(detalle.filas()).allSatisfy(f -> {
            assertThat(f.cedulaOCodigo()).isEqualTo("001234");
            assertThat(f.apellidos()).isEqualTo("Apellido");
            assertThat(f.cargo()).isIn("DOCENTE", "AUXILIAR DE SERVICIOS GENERALES");
        });
        assertThat(detalle.filas()).extracting(FilaResultado::rol).containsExactly("DOCENTE","LOGISTICA");
    }
    @Test void datosInvalidosYCorreoExistenteNoCreanNada() throws Exception {
        assertThatThrownBy(()->service.importar(admin,archivo("nuevo@correounivalle.edu.co","invalido@gmail.com"))).isInstanceOf(ImportacionInvalidaException.class);
        assertThatThrownBy(()->service.importar(admin,archivo("nuevo@correounivalle.edu.co"," ADMIN@CORREOUNIVALLE.EDU.CO "))).isInstanceOf(ImportacionInvalidaException.class);
        assertThat(count("usuario")).isEqualTo(1);assertThat(count("importacion_usuario")).isZero();assertThat(count("envio_correo")).isZero();
    }
    @Test void falloEnSegundaTareaRevierteTodoElLote() {
        jdbc.execute("create function fallo_b4() returns trigger language plpgsql as $$ begin if (select count(*) from envio_correo)>0 then raise exception 'fallo controlado B4'; end if; return new; end $$");
        jdbc.execute("create trigger fallo_b4 before insert on envio_correo for each row execute function fallo_b4()");
        assertThatThrownBy(this::importar).isInstanceOf(RuntimeException.class);
        assertThat(count("usuario")).isEqualTo(1);assertThat(count("importacion_usuario")).isZero();
        assertThat(count("importacion_usuario_fila")).isZero();assertThat(count("envio_correo")).isZero();
    }
    @Test void otraSedeNoPuedeConsultarNiReintentar() throws Exception {
        var creada=importar();
        jdbc.update("insert into sede(nombre) values ('Otra sede')");
        jdbc.update("insert into usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario) select r.id,s.id,'Otro admin','otroadmin@correounivalle.edu.co','hash','VERIFICADO' from rol r cross join sede s where r.nombre='ADMIN' and s.nombre='Otra sede'");
        assertThatThrownBy(()->service.detalle("otroadmin@correounivalle.edu.co",creada.id())).isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(()->service.reintentar("otroadmin@correounivalle.edu.co",creada.id())).isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(()->service.plantilla("nuevo@correounivalle.edu.co")).isInstanceOf(BootstrapException.class);
    }
    @Test void reintentaSoloFallidosConservandoHistorialYEsIdempotente() throws Exception {
        var creada=importar();
        jdbc.update("update envio_correo set estado='FALLIDO',intentos=3 where destinatario_id=(select id from usuario where correo_institucional='nuevo@correounivalle.edu.co')");
        assertThat(service.reintentar(admin,creada.id()).encolados()).isEqualTo(1);
        assertThat(service.reintentar(admin,creada.id()).encolados()).isZero();
        assertThat(count("envio_correo")).isEqualTo(3);assertThat(count("usuario")).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from envio_correo where estado='FALLIDO' and intentos=3",Integer.class)).isEqualTo(1);
        assertThat(service.detalle(admin,creada.id()).correos().get("PENDIENTE")).isEqualTo(2L);
    }
    @Test void dosReintentosConcurrentesNoDuplicanTareas() throws Exception {
        var creada=importar();jdbc.update("update envio_correo set estado='FALLIDO',intentos=3");
        var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            Callable<Integer> action=()->{start.await();return service.reintentar(admin,creada.id()).encolados();};
            var a=pool.submit(action);var b=pool.submit(action);start.countDown();
            assertThat(a.get(30,TimeUnit.SECONDS)+b.get(30,TimeUnit.SECONDS)).isEqualTo(2);
        }
        assertThat(count("envio_correo")).isEqualTo(4);
    }
    @Test void colisionConcurrenteRevierteLotePerdedorCompleto() throws Exception {
        // Ambos validan el mismo estado anterior a la primera inserción; la BD decide el ganador.
        var validado=new CyclicBarrier(2);
        doAnswer(invocation->{validado.await(30,TimeUnit.SECONDS);return List.of();}).when(usuarios).findPorCorreosParaActualizar(anyCollection());
        var primero=archivo("comun@correounivalle.edu.co","solo1@correounivalle.edu.co");
        var segundo=archivo("solo2@correounivalle.edu.co","comun@correounivalle.edu.co");
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->importarResultado(primero));var b=pool.submit(()->importarResultado(segundo));
            assertThat(new Integer[]{a.get(45,TimeUnit.SECONDS),b.get(45,TimeUnit.SECONDS)}).containsExactlyInAnyOrder(201,409);
        }
        assertThat(count("importacion_usuario")).isEqualTo(1);assertThat(count("usuario")).isEqualTo(3);
        assertThat(count("envio_correo")).isEqualTo(2);assertThat(count("importacion_usuario_fila")).isEqualTo(2);
    }
    int importarResultado(MockMultipartFile archivo) {
        try {service.importar(admin,archivo);return 201;}catch(DataIntegrityViolationException e){return 409;}
    }
    @Test void reintentoConcurrenteConActivacionNoDejaTrabajoActivoParaCuentaVerificada() throws Exception {
        var creada=importar();jdbc.update("update envio_correo set estado='FALLIDO',intentos=3");
        String raw="ab".repeat(32);
        jdbc.update("insert into token_verificacion(usuario_id,token_hash,proposito,creado_en,expira_en) select id,?,'ACTIVACION_CUENTA',localtimestamp,localtimestamp+interval '24 hours' from usuario where correo_institucional='nuevo@correounivalle.edu.co'",AccountService.hash(raw));
        var start=new CountDownLatch(1);
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->{start.await();return accounts.activate(com.valley.ubicate.dto.ActivateRequest.builder().token(raw).contrasenia("NuevaPassword1").build());});
            var b=pool.submit(()->{start.await();return service.reintentar(admin,creada.id());});
            start.countDown();a.get(30,TimeUnit.SECONDS);b.get(30,TimeUnit.SECONDS);
        }
        assertThat(jdbc.queryForObject("select count(*) from envio_correo c join usuario u on u.id=c.destinatario_id where u.estado_usuario='VERIFICADO' and c.estado in ('PENDIENTE','ENVIANDO')",Integer.class)).isZero();
    }

    // Reimportar el mismo correo en otro semestre actualiza la cuenta existente
    // y la reactiva sin duplicarla ni perder su estado de verificación.
    @Test void reimportacionReactivaYActualizaSinDuplicarCuenta() throws Exception {
        importar();
        jdbc.update("update usuario set estado_usuario='VERIFICADO', requiere_definir_contrasenia=false, activo=false, desactivado_en=localtimestamp, motivo_desactivacion='PERIODO_ACADEMICO' where correo_institucional='nuevo@correounivalle.edu.co'");
        var segunda=service.importar(admin,archivo("nuevo@correounivalle.edu.co","tercero@correounivalle.edu.co"));
        assertThat(count("usuario")).isEqualTo(4);
        assertThat(count("importacion_usuario")).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from usuario where correo_institucional='nuevo@correounivalle.edu.co'",Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select activo from usuario where correo_institucional='nuevo@correounivalle.edu.co'",Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("select motivo_desactivacion from usuario where correo_institucional='nuevo@correounivalle.edu.co'",String.class)).isNull();
        assertThat(jdbc.queryForObject("select estado_usuario from usuario where correo_institucional='nuevo@correounivalle.edu.co'",String.class)).isEqualTo("VERIFICADO");
        assertThat(service.detalle(admin,segunda.id()).filas()).extracting(FilaResultado::resultado)
                .containsExactlyInAnyOrder("REACTIVADO","NUEVO");
    }

    // Una suspensión administrativa no se reabre desde el Excel del periodo.
    @Test void suspensionManualNoSeReactivaPorImportacion() throws Exception {
        importar();
        jdbc.update("update usuario set estado_usuario='SUSPENDIDO', activo=false where correo_institucional='otro@correounivalle.edu.co'");
        var segunda=service.importar(admin,archivo("otro@correounivalle.edu.co"));
        assertThat(jdbc.queryForObject("select estado_usuario from usuario where correo_institucional='otro@correounivalle.edu.co'",String.class)).isEqualTo("SUSPENDIDO");
        assertThat(service.detalle(admin,segunda.id()).filas().get(0).resultado()).isEqualTo("SUSPENDIDO");
    }

    @Test void administradorNoSeModificaPorImportacion() throws Exception {
        assertThatThrownBy(()->service.importar(admin,archivo(admin))).isInstanceOf(ImportacionInvalidaException.class);
        assertThat(count("importacion_usuario")).isZero();
    }
}
