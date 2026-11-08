"""Integración SQL con PostgreSQL aislado, sin red, Docker ni credenciales reales.

Ejecutar: python -m unittest discover -s tools/tests -v
Requiere initdb y postgres en PATH, ejecutados como usuario sin privilegios.
"""

from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
import uuid


ROOT = Path(__file__).resolve().parents[2]
MIGRATIONS = ROOT / "src/main/resources/db/migration"
B1 = (MIGRATIONS / "V13__auth_roles_importaciones_base.sql").read_text()
PREFLIGHT = (ROOT / "tools/b1-preflight.sql").read_text()


class B1MigrationTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        for binary in ("postgres", "initdb"):
            if not shutil.which(binary):
                raise RuntimeError(f"Instala PostgreSQL y añade {binary} a PATH")
        cls.temporary = tempfile.TemporaryDirectory(prefix="ubicate-b1-test-")
        cls.addClassCleanup(cls.temporary.cleanup)
        cls.data = Path(cls.temporary.name) / "pgdata"
        result = subprocess.run(
            ["initdb", "-D", str(cls.data), "--no-locale", "--encoding=UTF8", "--auth=trust"],
            capture_output=True, text=True, timeout=60,
        )
        if result.returncode:
            raise RuntimeError(result.stdout + result.stderr)

    def setUp(self):
        self.schema = "test_" + uuid.uuid4().hex
        previous = sorted(
            (p for p in MIGRATIONS.glob("V*__*.sql")
             if int(p.name.split("__")[0][1:]) <= 12),
            key=lambda p: int(p.name.split("__")[0][1:]),
        )
        self.execute(
            f"CREATE SCHEMA {self.schema};\n" + "\n".join(p.read_text() for p in previous)
        )

    def execute(self, sql, error=None):
        # -j termina cada entrada con una línea vacía. Mantener los saltos de
        # comentarios SQL, retirando solo las líneas completamente vacías.
        payload = f"SET search_path TO {self.schema}, public;\n" + sql
        payload = "\n".join(line for line in payload.splitlines() if line.strip()) + "\n\n"
        result = subprocess.run(
            ["postgres", "--single", "-j", "-D", str(self.data),
             "-c", "log_min_messages=warning", "postgres"],
            input=payload, capture_output=True, text=True, timeout=30,
        )
        output = result.stdout + result.stderr
        self.assertEqual(result.returncode, 0, output)
        if error:
            self.assertRegex(output, error)
        else:
            self.assertNotRegex(output, r"(?:ERROR|FATAL|PANIC):", output)
        return output

    def migrate(self, error=None):
        self.execute("BEGIN;\n" + B1 + "\nCOMMIT;", error)

    def assert_sql(self, expression):
        self.execute(f"""
            DO $assert$
            BEGIN
                IF ({expression}) IS DISTINCT FROM TRUE THEN
                    RAISE EXCEPTION 'Falló la comprobación SQL';
                END IF;
            END
            $assert$;
        """)

    def user(self, email, role="ADMIN", state="VERIFICADO"):
        self.execute(f"""
            INSERT INTO usuario (rol_id, sede_id, nombre, correo_institucional,
                                 contrasenia_hash, estado_usuario, token_version)
            SELECT r.id, s.id, 'Cuenta anterior', '{email}', 'hash-anterior', '{state}', 7
            FROM rol r CROSS JOIN sede s
            WHERE r.nombre = '{role}' AND s.nombre = 'Palmira';
        """)

    def test_instalacion_vacia_no_crea_usuarios_ni_cierra_configuracion(self):
        self.execute(PREFLIGHT)
        self.migrate()
        self.assert_sql("(SELECT count(*) = 0 FROM usuario)")
        self.assert_sql("(SELECT NOT completada AND completada_en IS NULL FROM configuracion_inicial WHERE id = 1)")
        self.assert_sql("(SELECT count(*) = 5 FROM rol WHERE nombre IN ('ADMIN','ESTUDIANTE','DOCENTE','LOGISTICA','OPERARIO'))")

    def test_conserva_cuentas_tokens_y_correos_anteriores(self):
        self.user("ADMIN@correounivalle.edu.co")
        self.user("  Estudiante@correounivalle.edu.co  ", "ESTUDIANTE", "PENDIENTE_VERIFICACION")
        self.user("docente@correounivalle.edu.co", "DOCENTE", "SUSPENDIDO")
        self.execute("""
            INSERT INTO token_verificacion (usuario_id, token_hash, expira_en, creado_en, usado_en)
            SELECT id, repeat('a',64), TIMESTAMP '2099-01-01', TIMESTAMP '2026-01-01', NULL
            FROM usuario WHERE estado_usuario = 'PENDIENTE_VERIFICACION';
            INSERT INTO envio_correo (destinatario_id, tipo, estado, fecha_envio)
            SELECT id, 'VERIFICACION', 'PENDIENTE', TIMESTAMP '2026-01-02' FROM usuario;
            INSERT INTO envio_correo (destinatario_id, tipo, estado, fecha_envio)
            SELECT id, 'VERIFICACION', 'ENVIADO', TIMESTAMP '2026-01-03' FROM usuario;
        """)
        self.execute(PREFLIGHT)
        self.migrate()
        self.assert_sql("(SELECT count(*) = 3 AND bool_and(contrasenia_hash = 'hash-anterior' AND token_version = 7 AND NOT requiere_definir_contrasenia) FROM usuario)")
        self.assert_sql("(SELECT estado_usuario = 'CREADO' FROM usuario WHERE correo_institucional = '  Estudiante@correounivalle.edu.co  ')")
        self.assert_sql("(SELECT estado_usuario = 'SUSPENDIDO' FROM usuario WHERE correo_institucional = 'docente@correounivalle.edu.co')")
        self.assert_sql("(SELECT proposito = 'VERIFICACION_CORREO' AND token_hash = repeat('a',64) AND usado_en IS NULL AND expira_en = TIMESTAMP '2099-01-01' FROM token_verificacion)")
        self.assert_sql("(SELECT count(*) = 6 AND bool_and(NOT procesamiento_async AND intentos = 0 AND proximo_intento_en IS NULL AND creado_en = fecha_envio) FROM envio_correo)")
        self.assert_sql("(SELECT bool_and((estado = 'ENVIADO') = (enviado_en IS NOT NULL)) FROM envio_correo)")
        self.assert_sql("(SELECT completada AND completada_en IS NOT NULL FROM configuracion_inicial)")

    def test_duplicados_normalizados_rechazan_actualizacion_sin_cambios(self):
        self.user("admin@correounivalle.edu.co")
        self.user(" Alumno@correounivalle.edu.co ", "ESTUDIANTE", "PENDIENTE_VERIFICACION")
        self.user("alumno@correounivalle.edu.co", "ESTUDIANTE", "PENDIENTE_VERIFICACION")
        self.execute(PREFLIGHT, "B1: hay correos duplicados")
        self.migrate("B1: hay correos duplicados")
        self.assert_sql("to_regclass('configuracion_inicial') IS NULL")
        self.assert_sql("(SELECT count(*) = 0 FROM rol WHERE nombre = 'OPERARIO')")
        self.assert_sql("(SELECT count(*) = 2 FROM usuario WHERE estado_usuario = 'PENDIENTE_VERIFICACION')")

    def test_sin_admin_activo_rechaza_actualizacion_y_no_promueve_cuentas(self):
        self.user("estudiante@correounivalle.edu.co", "ESTUDIANTE")
        self.execute(PREFLIGHT, "requiere un administrador verificado")
        self.migrate("requiere un administrador verificado")
        self.assert_sql("to_regclass('configuracion_inicial') IS NULL")
        self.assert_sql("(SELECT r.nombre = 'ESTUDIANTE' FROM usuario u JOIN rol r ON r.id = u.rol_id)")

    def test_admin_suspendido_no_satisface_preflight(self):
        self.user("admin@correounivalle.edu.co", state="SUSPENDIDO")
        self.migrate("requiere un administrador verificado")

    def test_alias_administrador_existente_permanece_valido(self):
        self.execute("INSERT INTO rol (nombre) VALUES ('ADMINISTRADOR');")
        self.user("admin@correounivalle.edu.co", "ADMINISTRADOR")
        self.migrate()
        self.assert_sql("(SELECT r.nombre = 'ADMINISTRADOR' FROM usuario u JOIN rol r ON r.id = u.rol_id)")

    def test_rol_parecido_a_admin_no_cuenta_como_permiso_administrativo(self):
        self.execute("INSERT INTO rol (nombre) VALUES ('admin');")
        self.user("admin@correounivalle.edu.co", "admin")
        self.execute(PREFLIGHT, "requiere un administrador verificado")
        self.migrate("requiere un administrador verificado")

    def test_configuracion_se_cierra_al_insertar_y_no_reabre_tras_borrar(self):
        self.migrate()
        # Una inserción vacía no consume la configuración inicial.
        self.execute("INSERT INTO usuario SELECT * FROM usuario WHERE false;")
        self.assert_sql("(SELECT NOT completada FROM configuracion_inicial)")
        self.user("admin@correounivalle.edu.co")
        self.execute("DELETE FROM usuario;")
        self.assert_sql("(SELECT completada FROM configuracion_inicial)")
        self.execute("UPDATE configuracion_inicial SET completada = false, completada_en = NULL;",
                     "no se puede reabrir")
        self.execute("DELETE FROM configuracion_inicial;", "no se puede eliminar")

    def test_indice_unico_rechaza_duplicados_con_espacios_y_mayusculas(self):
        self.migrate()
        self.user("admin@correounivalle.edu.co")
        self.execute("""
            INSERT INTO usuario (rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario)
            SELECT rol_id,sede_id,nombre,' ADMIN@correounivalle.edu.co ','otro-hash','CREADO' FROM usuario;
        """, "uq_usuario_correo_normalizado")
        self.assert_sql("(SELECT count(*) = 1 FROM usuario)")

    def test_importacion_y_envios_async_conservan_relaciones_y_predeterminados(self):
        self.migrate()
        self.user("admin@correounivalle.edu.co")
        self.user("operario@correounivalle.edu.co", "OPERARIO", "CREADO")
        self.execute("""
            UPDATE usuario SET requiere_definir_contrasenia = true WHERE estado_usuario = 'CREADO';
            INSERT INTO importacion_usuario (administrador_id,sede_id,total_usuarios)
            SELECT id,sede_id,1 FROM usuario WHERE estado_usuario = 'VERIFICADO';
            INSERT INTO importacion_usuario_fila (importacion_id,numero_fila,usuario_id)
            SELECT i.id,2,u.id FROM importacion_usuario i CROSS JOIN usuario u WHERE u.estado_usuario = 'CREADO';
            INSERT INTO envio_correo (destinatario_id,tipo,estado,importacion_fila_id,procesamiento_async,proximo_intento_en)
            SELECT usuario_id,'ACTIVACION','PENDIENTE',id,true,LOCALTIMESTAMP FROM importacion_usuario_fila;
        """)
        self.assert_sql("(SELECT e.intentos = 0 AND e.fecha_envio IS NULL AND e.enviado_en IS NULL AND e.creado_en IS NOT NULL AND i.total_usuarios = 1 AND f.numero_fila = 2 AND u.requiere_definir_contrasenia FROM envio_correo e JOIN importacion_usuario_fila f ON f.id = e.importacion_fila_id JOIN importacion_usuario i ON i.id = f.importacion_id JOIN usuario u ON u.id = f.usuario_id)")
        self.execute("""
            INSERT INTO envio_correo (destinatario_id,tipo,estado,procesamiento_async)
            SELECT destinatario_id,tipo,'PENDIENTE',true FROM envio_correo;
        """, "uq_envio_async_activo")
        self.execute("UPDATE envio_correo SET bloqueado_hasta = LOCALTIMESTAMP;", "ck_envio_bloqueo")

    def test_cierre_por_insercion_participa_en_la_transaccion(self):
        self.migrate()
        self.execute("""
            BEGIN;
            INSERT INTO usuario (rol_id,sede_id,nombre,correo_institucional,contrasenia_hash,estado_usuario)
            SELECT r.id,s.id,'Admin','admin@correounivalle.edu.co','hash','VERIFICADO'
            FROM rol r CROSS JOIN sede s WHERE r.nombre = 'ADMIN' AND s.nombre = 'Palmira';
            ROLLBACK;
        """)
        self.assert_sql("(SELECT NOT completada FROM configuracion_inicial)")
        self.assert_sql("(SELECT count(*) = 0 FROM usuario)")


if __name__ == "__main__":
    unittest.main()
