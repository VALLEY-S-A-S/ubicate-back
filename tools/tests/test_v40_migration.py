"""Validación de V40 en PostgreSQL temporal sin sockets ni base real.

Aplica la cadena completa V1..V40 sobre un esquema vacío y comprueba la
activación por periodo y los cambios de importación/historial.
Ejecutar: python -m unittest discover -s tools/tests -v
Requiere initdb y postgres en PATH.
"""

from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
import uuid


ROOT = Path(__file__).resolve().parents[2]
MIGRATIONS = ROOT / "src/main/resources/db/migration"


def version(archivo):
    return int(archivo.name.split("__")[0][1:])


class V40MigrationTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        for binary in ("postgres", "initdb"):
            if not shutil.which(binary):
                raise RuntimeError(f"Instala PostgreSQL y añade {binary} a PATH")
        cls.temporary = tempfile.TemporaryDirectory(prefix="ubicate-v40-test-")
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
        cadena = sorted(MIGRATIONS.glob("V*__*.sql"), key=version)
        self.execute(
            f"CREATE SCHEMA {self.schema};\n"
            + "\n".join(p.read_text(encoding="utf-8-sig", errors="replace") for p in cadena)
        )

    def execute(self, sql, error=None):
        payload = f"SET search_path TO {self.schema}, public;\n" + sql
        payload = "\n".join(line for line in payload.splitlines() if line.strip()) + "\n\n"
        result = subprocess.run(
            ["postgres", "--single", "-j", "-D", str(self.data),
             "-c", "log_min_messages=warning", "postgres"],
            input=payload, capture_output=True, text=True,
            encoding="utf-8", errors="replace", timeout=60,
        )
        output = result.stdout + result.stderr
        self.assertEqual(result.returncode, 0, output)
        if error:
            self.assertRegex(output, error)
        else:
            self.assertNotRegex(output, r"(?:ERROR|FATAL|PANIC):", output)
        return output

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

    def usuario(self, email, role="ADMIN"):
        self.execute(f"""
            INSERT INTO usuario (rol_id, sede_id, nombre, correo_institucional,
                                 contrasenia_hash, estado_usuario, token_version)
            SELECT r.id, s.id, 'Cuenta', '{email}', 'hash', 'VERIFICADO', 3
            FROM rol r CROSS JOIN sede s
            WHERE r.nombre = '{role}' AND s.nombre = 'Palmira';
        """)

    def test_cadena_completa_deja_activo_verdadero_por_defecto(self):
        self.usuario("admin@correounivalle.edu.co")
        self.assert_sql("(SELECT activo FROM usuario WHERE correo_institucional = 'admin@correounivalle.edu.co')")
        self.assert_sql("(SELECT desactivado_en IS NULL AND motivo_desactivacion IS NULL FROM usuario)")

    def test_permite_varias_filas_de_importacion_para_el_mismo_usuario(self):
        self.usuario("admin@correounivalle.edu.co")
        self.usuario("alumno@correounivalle.edu.co", "ESTUDIANTE")
        self.execute("""
            INSERT INTO importacion_usuario (administrador_id, sede_id, total_usuarios)
            SELECT admin.id, admin.sede_id, 1 FROM usuario admin
            WHERE admin.correo_institucional = 'admin@correounivalle.edu.co';

            INSERT INTO importacion_usuario (administrador_id, sede_id, total_usuarios, periodo_academico_id)
            SELECT admin.id, admin.sede_id, 1, (SELECT id FROM periodo_academico ORDER BY id LIMIT 1)
            FROM usuario admin
            WHERE admin.correo_institucional = 'admin@correounivalle.edu.co';

            INSERT INTO importacion_usuario_fila (importacion_id, numero_fila, usuario_id, resultado)
            SELECT i.id, 2, u.id, 'NUEVO'
            FROM importacion_usuario i, usuario u
            WHERE u.correo_institucional = 'alumno@correounivalle.edu.co'
              AND i.periodo_academico_id IS NULL;

            INSERT INTO importacion_usuario_fila (importacion_id, numero_fila, usuario_id, resultado)
            SELECT i.id, 2, u.id, 'REACTIVADO'
            FROM importacion_usuario i, usuario u
            WHERE u.correo_institucional = 'alumno@correounivalle.edu.co'
              AND i.periodo_academico_id IS NOT NULL;
        """)
        self.assert_sql("(SELECT count(*) = 2 FROM importacion_usuario_fila WHERE resultado IN ('NUEVO', 'REACTIVADO'))")

    def test_indices_del_historial_existen(self):
        for indice in ("idx_usuario_activo", "idx_reserva_inicio", "idx_reserva_creada_en",
                       "idx_reporte_creado_en", "idx_importacion_usuario_periodo"):
            self.assert_sql(f"to_regclass('{indice}') IS NOT NULL")

    def test_periodo_academico_referenciado_por_importacion(self):
        self.usuario("admin@correounivalle.edu.co")
        self.execute("""
            INSERT INTO periodo_academico (nombre, fecha_inicio, fecha_fin, activo)
            VALUES ('periodo-v40-prueba', DATE '2026-01-01', DATE '2026-06-30', TRUE);
            INSERT INTO importacion_usuario (administrador_id, sede_id, total_usuarios, periodo_academico_id)
            SELECT u.id, u.sede_id, 1, (SELECT id FROM periodo_academico WHERE nombre = 'periodo-v40-prueba')
            FROM usuario u
            WHERE u.correo_institucional = 'admin@correounivalle.edu.co';
        """)
        self.assert_sql("(SELECT count(*) = 1 FROM importacion_usuario WHERE periodo_academico_id IS NOT NULL)")
        # Una referencia huérfana sigue siendo rechazada por la FK.
        self.execute("""
            INSERT INTO importacion_usuario (administrador_id, sede_id, total_usuarios, periodo_academico_id)
            SELECT u.id, u.sede_id, 1, 999999 FROM usuario u
            WHERE u.correo_institucional = 'admin@correounivalle.edu.co';
        """, error="foreign key")
