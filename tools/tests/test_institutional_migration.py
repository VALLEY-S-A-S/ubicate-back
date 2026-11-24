"""Validación de V16 en PostgreSQL temporal sin sockets ni base real."""
import unittest
from test_b1_migration import B1MigrationTest, MIGRATIONS

class InstitutionalMigrationTest(B1MigrationTest):
    def test_preserves_accounts_and_adds_personal(self):
        self.user('admin@correounivalle.edu.co')
        self.migrate()
        for number in (14, 15, 16):
            migration = next(MIGRATIONS.glob(f'V{number}__*.sql'))
            self.execute('BEGIN;\n' + migration.read_text() + '\nCOMMIT;')
        self.assert_sql("(SELECT count(*) = 1 FROM rol WHERE nombre = 'PERSONAL')")
        self.assert_sql("(SELECT nombre = 'Cuenta anterior' AND nombres IS NULL AND apellidos IS NULL AND cargo IS NULL AND cedula_o_codigo IS NULL FROM usuario)")
        self.execute("UPDATE usuario SET nombres='Ana', apellidos='Perez', cedula_o_codigo='001234', cargo='TECNICO'")
        self.assert_sql("(SELECT cedula_o_codigo = '001234' FROM usuario)")

def load_tests(loader, tests, pattern):
    return unittest.TestSuite([InstitutionalMigrationTest('test_preserves_accounts_and_adds_personal')])
