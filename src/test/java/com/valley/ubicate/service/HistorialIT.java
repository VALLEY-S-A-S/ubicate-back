package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import com.valley.ubicate.config.TestDatabaseResetConfig;
import com.valley.ubicate.dto.HistorialDtos.Alcance;
import com.valley.ubicate.dto.HistorialDtos.Conteo;
import com.valley.ubicate.dto.HistorialDtos.PuntoMes;

// Ejercita las consultas nativas del historial contra PostgreSQL real: las
// pruebas unitarias del servicio usan mocks y no validan el SQL.
@SpringBootTest(properties={"spring.config.import=", "app.mail-worker.enabled=false","test.db.reset=true",
    "spring.datasource.url=${TEST_DB_URL_B10:jdbc:tc:postgresql:18:///ubicate_b10}",
    "spring.datasource.driver-class-name=${TEST_DB_DRIVER:org.testcontainers.jdbc.ContainerDatabaseDriver}",
    "spring.datasource.username=${TEST_DB_USERNAME:test}","spring.datasource.password=${TEST_DB_PASSWORD:test}",
    "spring.flyway.clean-disabled=false",
    "jwt.secret=clave-jwt-solo-pruebas-no-usar-en-produccion"})
@Import(TestDatabaseResetConfig.class)
@DirtiesContext(classMode=DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
@org.springframework.test.context.ActiveProfiles("test")
class HistorialIT {

    @Autowired HistorialService service;
    @Autowired JdbcTemplate jdbc;

    final String admin = "admin@correounivalle.edu.co";

    @BeforeEach
    void fixture() {
        jdbc.update("""
                insert into usuario(rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario)
                select r.id,s.id,'Admin',?,'hash-no-login','VERIFICADO'
                from rol r cross join sede s where r.nombre='ADMIN' and s.nombre='Palmira'
                """, admin);
        // Dos reservas en febrero: una vigente de 2 horas y una cancelada.
        jdbc.update("""
                insert into reserva (solicitante_id, espacio_id, inicio, fin, estado, creada_en)
                select u.id, (select id from espacio where sede_id = u.sede_id order by id limit 1),
                       timestamp '2026-02-10 08:00', timestamp '2026-02-10 10:00', 'CONFIRMADA',
                       timestamp '2026-02-01 09:00'
                from usuario u where u.correo_institucional = ?
                """, admin);
        jdbc.update("""
                insert into reserva (solicitante_id, espacio_id, inicio, fin, estado, creada_en, cancelada_en)
                select u.id, (select id from espacio where sede_id = u.sede_id order by id limit 1),
                       timestamp '2026-02-11 14:00', timestamp '2026-02-11 16:00', 'CANCELADA',
                       timestamp '2026-02-02 09:00', timestamp '2026-02-05 09:00'
                from usuario u where u.correo_institucional = ?
                """, admin);
        // Dos reportes en febrero con el mismo elemento y uno en marzo sin elemento.
        jdbc.update("""
                insert into reporte (espacio_id, tipo_anomalia_id, reportado_por, descripcion, estado, creado_en, elemento_nombre)
                select (select id from espacio where sede_id = u.sede_id order by id limit 1),
                       (select id from tipo_anomalia order by id limit 1),
                       u.id, 'Falla de prueba', 'PENDIENTE', timestamp '2026-02-15 10:00', 'Proyector de prueba'
                from usuario u where u.correo_institucional = ?
                """, admin);
        jdbc.update("""
                insert into reporte (espacio_id, tipo_anomalia_id, reportado_por, completado_por, descripcion, estado, creado_en, completado_en, elemento_nombre)
                select (select id from espacio where sede_id = u.sede_id order by id limit 1),
                       (select id from tipo_anomalia order by id limit 1),
                       u.id, u.id, 'Falla de prueba', 'COMPLETADO', timestamp '2026-02-16 11:00',
                       timestamp '2026-02-17 08:00', 'Proyector de prueba'
                from usuario u where u.correo_institucional = ?
                """, admin);
        jdbc.update("""
                insert into reporte (espacio_id, tipo_anomalia_id, reportado_por, descripcion, estado, creado_en)
                select (select id from espacio where sede_id = u.sede_id order by id limit 1),
                       (select id from tipo_anomalia order by id limit 1),
                       u.id, 'Falla de prueba', 'PENDIENTE', timestamp '2026-03-20 09:00'
                from usuario u where u.correo_institucional = ?
                """, admin);
        // Inventario del salón: los reportes de febrero se asignan a una unidad
        // física, que debe prevalecer en el ranking de elementos dañados.
        jdbc.update("insert into categoria_elemento (nombre) values ('Equipos IT')");
        jdbc.update("""
                insert into elemento_catalogo (categoria_id, nombre)
                select id, 'Proyector IT' from categoria_elemento where nombre = 'Equipos IT'
                """);
        jdbc.update("""
                insert into unidad_elemento (codigo, elemento_id, espacio_id)
                select 'UN-IT-1', ec.id, (select id from espacio where sede_id = u.sede_id order by id limit 1)
                from elemento_catalogo ec, usuario u
                where ec.nombre = 'Proyector IT' and u.correo_institucional = ?
                """, admin);
        jdbc.update("""
                update reporte set unidad_id = (select id from unidad_elemento where codigo = 'UN-IT-1')
                where creado_en < timestamp '2026-03-01'
                """);
        // Clase académica asignada a un espacio para el uso combinado y el
        // ranking de asignadores.
        jdbc.update("insert into programa (nombre) values ('Programa IT')");
        jdbc.update("insert into asignatura (codigo, nombre) values ('IT101', 'Materia IT')");
        jdbc.update("""
                insert into periodo_academico (nombre, fecha_inicio, fecha_fin, activo)
                values ('IT-2026', date '2026-01-01', date '2026-12-31', false)
                """);
        jdbc.update("""
                insert into grupo (programa_id, asignatura_id, periodo_id, docente_id, codigo)
                select p.id, a.id, pe.id, u.id, 'G-IT'
                from programa p, asignatura a, periodo_academico pe, usuario u
                where p.nombre = 'Programa IT' and a.codigo = 'IT101'
                  and pe.nombre = 'IT-2026' and u.correo_institucional = ?
                """, admin);
        jdbc.update("""
                insert into franja_academica (grupo_id, dia_semana, hora_inicio, hora_fin)
                select id, 1, time '08:00', time '10:00' from grupo where codigo = 'G-IT'
                """);
        jdbc.update("""
                insert into asignacion_espacio (franja_id, espacio_id, asignado_por, vigente_desde, vigente_hasta)
                select f.id, (select id from espacio where sede_id = u.sede_id order by id limit 1),
                       u.id, date '2026-01-01', date '2026-12-31'
                from franja_academica f, usuario u
                where f.grupo_id = (select id from grupo where codigo = 'G-IT')
                  and u.correo_institucional = ?
                """, admin);
    }

    @Test
    void reservasAgregaTotalesTopEspaciosYSeries() {
        var r = service.reservas(admin, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), null, null);

        assertThat(r.total()).isEqualTo(2);
        assertThat(r.canceladas()).isEqualTo(1);
        assertThat(r.horas()).isCloseTo(2.0, within(0.01));
        assertThat(r.topEspacios()).hasSize(1);
        // Dos reservas + una clase asignada al mismo salón.
        assertThat(r.topEspacios().get(0).total()).isEqualTo(3);
        assertThat(r.topEspacios().get(0).horas()).isCloseTo(4.0, within(0.01));
        assertThat(r.topSolicitantes()).hasSize(1);
        assertThat(r.topSolicitantes().get(0).nombre()).isEqualTo("Admin");
        assertThat(r.topSolicitantes().get(0).total()).isEqualTo(2);
        assertThat(r.topAsignadores()).hasSize(1);
        assertThat(r.topAsignadores().get(0).total()).isEqualTo(1);
        assertThat(r.porMes()).extracting(PuntoMes::mes).containsExactly("2026-02");
        assertThat(r.porEstado()).extracting(Conteo::etiqueta).contains("CONFIRMADA", "CANCELADA");
        assertThat(r.porRol()).extracting(Conteo::etiqueta).contains("ADMIN");
        assertThat(r.porHora()).extracting(Conteo::etiqueta).contains("08:00", "14:00");
    }

    @Test
    void reportesAgregaTotalesElementoMasDanadoYSeries() {
        var r = service.reportes(admin, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, null);

        assertThat(r.total()).isEqualTo(3);
        assertThat(r.pendientes()).isEqualTo(2);
        assertThat(r.completados()).isEqualTo(1);
        assertThat(r.topElementos()).isNotEmpty();
        // Prevalece el elemento de la unidad del inventario del salón.
        assertThat(r.topElementos().get(0).etiqueta()).isEqualTo("Proyector IT");
        assertThat(r.topElementos().get(0).total()).isEqualTo(2);
        assertThat(r.topElementos().get(0).espacios()).isNotEmpty();
        assertThat(r.topElementos().get(0).tipos()).isNotBlank();
        assertThat(r.topCompletadores()).hasSize(1);
        assertThat(r.topCompletadores().get(0).nombre()).isEqualTo("Admin");
        assertThat(r.topCompletadores().get(0).total()).isEqualTo(1);
        assertThat(r.completadoresPorAnomalia()).isNotEmpty();
        assertThat(r.completadoresPorAnomalia().get(0).anomalia()).isNotBlank();
        assertThat(r.porMes()).extracting(PuntoMes::mes).containsExactly("2026-02", "2026-03");
        assertThat(r.porEstado()).extracting(Conteo::etiqueta).contains("PENDIENTE", "COMPLETADO");
        assertThat(r.porTipo()).isNotEmpty();
        assertThat(r.topEspacios()).isNotEmpty();
    }

    @Test
    void reportesFiltraPorEstadoYEspacio() {
        var porEstado = service.reportes(admin, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, "PENDIENTE");
        assertThat(porEstado.total()).isEqualTo(2);
        assertThat(porEstado.pendientes()).isEqualTo(2);
        assertThat(porEstado.completados()).isZero();

        Integer espacio = jdbc.queryForObject("""
                select e.id from espacio e join usuario u on u.sede_id = e.sede_id
                where u.correo_institucional = ? order by e.id limit 1
                """, Integer.class, admin);
        var porEspacio = service.reportes(admin, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), espacio, null);
        assertThat(porEspacio.total()).isEqualTo(3);
    }

    @Test
    void exportacionTodoGeneraResumenYDetalle() throws Exception {
        byte[] todo = service.exportarReportes(admin, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, null, Alcance.TODO);

        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(todo))) {
            assertThat(nombres(libro)).contains("Resumen", "Reportes");
            // Cabecera + 3 reportes.
            assertThat(libro.getSheet("Reportes").getLastRowNum()).isEqualTo(3);
            var hoja = libro.getSheet("Resumen");
            boolean conElemento = false;
            for (var fila : hoja) {
                if (fila != null && fila.getCell(0) != null
                        && "Proyector IT".equals(fila.getCell(0).toString())) conElemento = true;
            }
            assertThat(conElemento).as("el resumen incluye el elemento más dañado").isTrue();
        }
    }

    @Test
    void exportacionResumenNoIncluyeHojaDeDetalle() throws Exception {
        byte[] resumen = service.exportarReservas(admin, null, null, null, null, Alcance.RESUMEN);

        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(resumen))) {
            assertThat(nombres(libro)).containsExactly("Resumen");
        }
    }

    private static java.util.List<String> nombres(XSSFWorkbook libro) {
        var nombres = new java.util.ArrayList<String>();
        for (int i = 0; i < libro.getNumberOfSheets(); i++) nombres.add(libro.getSheetName(i));
        return nombres;
    }
}
