"""Pruebas del importador. PostgreSQL usa exclusivamente esquemas demo_test_* desechables."""
import importlib.util
import os
from pathlib import Path
import unittest
from unittest.mock import patch
import uuid
import psycopg
from psycopg import sql
from argon2 import PasswordHasher

ROOT=Path(__file__).resolve().parent
spec=importlib.util.spec_from_file_location('import_demo',ROOT/'22_importar_historial_demo_postgres.py')
module=importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class ParsingTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.data=module.load_dataset()

    def test_counts_and_date_serials(self):
        counts=module.source_counts(self.data)
        self.assertEqual({k:counts[k] for k in ('usuarios','objetivos','mediciones','rutinas','series','completadas','canceladas','adicionales')},
                         dict(usuarios=10,objetivos=16,mediciones=53,rutinas=34,series=10830,completadas=802,canceladas=3,adicionales=49))
        self.assertEqual(self.data['users'][0]['profile']['Fecha nacimiento'].isoformat(),'2002-03-14')

    def test_hash_matches_spring_parameters_and_normalization(self):
        secret='Prueba-local-'+uuid.uuid4().hex
        encoded=module.password_hash(secret)
        self.assertIn('$argon2id$v=19$m=19456,t=2,p=1$',encoded)
        self.assertTrue(PasswordHasher().verify(encoded,secret))
        self.assertNotEqual(encoded,module.password_hash(secret))

    def test_jdbc_url_and_required_environment(self):
        opts=module.connection_options(dict(FITTRACK_DB_URL='jdbc:postgresql://localhost/fittrack',FITTRACK_DB_USER='demo',FITTRACK_DB_PASSWORD='unit-test-only'))
        self.assertEqual(opts['conninfo'],'postgresql://localhost/fittrack')
        with self.assertRaises(ValueError): module.connection_options({})


@unittest.skipUnless(os.environ.get('FITTRACK_TEST_DB_URL'),'Defina FITTRACK_TEST_DB_URL para PostgreSQL aislado')
class PostgresImportTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.data=module.load_dataset()
        cls.options=module.connection_options(dict(os.environ,FITTRACK_DB_URL=os.environ['FITTRACK_TEST_DB_URL']))

    def setUp(self):
        self.schema='demo_test_'+uuid.uuid4().hex
        self.admin=psycopg.connect(**self.options,autocommit=True)
        self.admin.execute(sql.SQL('CREATE SCHEMA {}').format(sql.Identifier(self.schema)))
        self.conn=psycopg.connect(**self.options,options='-csearch_path='+self.schema)
        migrations=ROOT.parent/'fittrack-backend/src/main/resources/db/migration'
        for migration in sorted(migrations.glob('V*.sql'),key=lambda p:int(p.name.split('__')[0][1:])):
            with self.conn.transaction(): self.conn.execute(migration.read_text(encoding='utf-8'))
        with self.conn.transaction():
            self.real=self.conn.execute("INSERT INTO usuarios(id_rol,correo,contrasena_hash,correo_verificado) SELECT id_rol,'real-protegido@example.test','TEST-NOT-A-CREDENTIAL',true FROM roles WHERE nombre='USUARIO' RETURNING id_usuario").fetchone()['id_usuario']

    def tearDown(self):
        self.conn.close()
        self.assertRegex(self.schema,r'^demo_test_[a-f0-9]{32}$')
        self.admin.execute(sql.SQL('DROP SCHEMA {} CASCADE').format(sql.Identifier(self.schema)))
        self.admin.close()

    def apply(self):
        with self.conn.transaction(): return module.execute(self.conn,self.data,'apply','Only-test-'+uuid.uuid4().hex)

    def test_dry_run_read_only_does_not_consume_ids(self):
        with self.conn.transaction():
            before=self.conn.execute('SELECT last_value FROM usuarios_id_usuario_seq').fetchone()['last_value']
        with self.conn.transaction():
            self.conn.execute('SET TRANSACTION READ ONLY')
            result=module.execute(self.conn,self.data,'dry-run')
            self.assertEqual(result['insertaria']['series'],10830)
        with self.conn.transaction():
            self.assertEqual(self.conn.execute('SELECT last_value FROM usuarios_id_usuario_seq').fetchone()['last_value'],before)
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM usuarios').fetchone()['n'],1)

    def test_apply_mapping_goals_series_cancelled_additional_and_idempotence(self):
        first=self.apply()
        self.assertEqual(first['conteos']['series'],10830)
        with self.conn.transaction():
            second=module.execute(self.conn,self.data,'apply')
            self.assertEqual(second['mapping_usuarios'],first['mapping_usuarios'])
            self.assertEqual(second['insertados'],0)
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM sesion_ejercicios WHERE id_ejercicio_planificado IS NULL AND NOT es_sustitucion').fetchone()['n'],49)
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM serie_segmentos').fetchone()['n'],0)
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM planes_entrenamiento').fetchone()['n'],0)

    def test_extend_original_package_without_creating_users_or_duplicates(self):
        original_users = []
        for user in self.data['users']:
            tables = user['tables']
            old = [row for row in tables['SESIONES'] if row['NOTA'] not in (module.EXTENSION,module.BACKFILL)]
            old_ids = {row['ID_SESION'] for row in old}
            original_users.append(dict(user, tables=dict(tables, SESIONES=old, EJECUCIONES=[
                row for row in tables['EJECUCIONES'] if row['ID_SESION'] in old_ids])))
        original = dict(self.data, hash=module.ORIGINAL_HASH, users=original_users)
        with self.conn.transaction():
            with self.assertRaisesRegex(ValueError, 'diez cuentas demo'):
                module.execute(self.conn, self.data, 'extend')
            seed = module.execute(self.conn, original, 'apply', 'Only-test-original-2026')
            overlap = next(row for row in self.data['users'][0]['tables']['SESIONES']
                           if row['NOTA'] == module.EXTENSION)
            self.conn.execute("""INSERT INTO sesiones_entrenamiento
                (id_usuario, fecha_entrenamiento, estado, nombre_rutina_snapshot)
                VALUES (%s, %s, 'COMPLETADO', 'Historial demo preexistente')""",
                (seed['mapping_usuarios']['U001'], module.validator.as_date(overlap['FECHA'])))
            first = module.execute(self.conn, self.data, 'extend')
            second = module.execute(self.conn, self.data, 'extend')
            self.assertEqual(sum(r['agregadas'] for r in first.values()), 180)
            self.assertEqual(first['U001']['omitidas_por_historial'], 1)
            self.assertEqual(sum(r['agregadas'] for r in second.values()), 0)
            self.assertEqual(sum(r['actuales'] for r in second.values()), 664)
            backfill = module.execute(self.conn, self.data, 'backfill')
            self.assertEqual(sum(r['agregadas'] for r in backfill.values()), 141)
            self.assertEqual(sum(r['agregadas'] for r in module.execute(self.conn, self.data, 'backfill').values()), 0)
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM usuarios').fetchone()['n'], 11)

    def test_failure_rolls_back_entire_package(self):
        original=module.import_user
        def fail(conn,user,*args):
            if user['id']=='U002': raise ValueError('Injected failure')
            return original(conn,user,*args)
        with self.assertRaisesRegex(ValueError,'Injected failure'):
            with patch.object(module,'import_user',side_effect=fail): self.apply()
        with self.conn.transaction():
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM usuarios').fetchone()['n'],1)
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM sesiones_entrenamiento').fetchone()['n'],0)

    def test_email_collision_is_not_treated_as_owned_demo(self):
        with self.conn.transaction():
            self.conn.execute('UPDATE usuarios SET correo=%s WHERE id_usuario=%s',(self.data['users'][0]['email'],self.real))
        with self.assertRaisesRegex(ValueError,'propiedad demo'): self.apply()
        with self.conn.transaction():
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM usuarios').fetchone()['n'],1)

    def test_technical_username_collision_rejected_before_insert(self):
        with self.conn.transaction():
            self.conn.execute("INSERT INTO perfiles(id_usuario,nombre,fecha_nacimiento,nombre_usuario) VALUES (%s,'Real','2000-01-01','demo_u001')",(self.real,))
        with self.assertRaisesRegex(ValueError,'ocupado por otra cuenta'):
            with self.conn.transaction(): module.execute(self.conn,self.data,'dry-run')

    def test_remove_deletes_only_imported_demos(self):
        self.apply()
        with self.conn.transaction():
            result=module.execute(self.conn,self.data,'remove')
            self.assertEqual(result['usuarios_eliminados'],10)
        with self.conn.transaction():
            self.assertEqual(self.conn.execute('SELECT id_usuario FROM usuarios').fetchone()['id_usuario'],self.real)
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM ejercicios WHERE es_catalogo_sistema').fetchone()['n'],118)
            self.assertEqual(self.conn.execute('SELECT count(*) n FROM series_entrenamiento').fetchone()['n'],0)

    def test_live_crud_and_edited_seed_are_valid(self):
        uid=self.apply()['mapping_usuarios']['U001']
        with self.conn.transaction():
            extra=self.conn.execute("INSERT INTO rutinas(id_usuario,nombre) VALUES (%s,'Extra') RETURNING id_rutina",(uid,)).fetchone()['id_rutina']
            self.assertEqual(module.execute(self.conn,self.data,'verify')['estado'],'YA_IMPORTADO')
            self.conn.execute("UPDATE rutinas SET nombre='Extra editada' WHERE id_rutina=%s",(extra,))
            self.assertEqual(module.execute(self.conn,self.data,'apply')['insertados'],0)
            self.conn.execute("DELETE FROM rutinas WHERE id_rutina=%s",(extra,))
            self.conn.execute("UPDATE rutinas SET descripcion='Editada por el usuario' WHERE id_rutina=(SELECT min(id_rutina) FROM rutinas WHERE id_usuario=%s)",(uid,))
            self.conn.execute('UPDATE series_entrenamiento SET carga=carga+1 WHERE id_serie=(SELECT min(id_serie) FROM series_entrenamiento)')
            self.assertEqual(module.execute(self.conn,self.data,'verify')['estado'],'YA_IMPORTADO')
        changed=dict(self.data,hash='0'*64)
        with self.assertRaisesRegex(ValueError,'Paquete diferente'):
            with self.conn.transaction(): module.execute(self.conn,changed,'apply')

    def test_duplicate_seed_marker_rejected(self):
        uid=self.apply()['mapping_usuarios']['U001']
        with self.assertRaisesRegex(ValueError,'Marcador de rutina duplicado'):
            with self.conn.transaction():
                self.conn.execute("INSERT INTO rutinas(id_usuario,nombre,descripcion) SELECT id_usuario,'Duplicada',descripcion FROM rutinas WHERE id_usuario=%s LIMIT 1",(uid,))
                module.execute(self.conn,self.data,'verify')

    def test_foreign_routine_reference_rejected(self):
        ids=self.apply()['mapping_usuarios']
        with self.assertRaisesRegex(ValueError,'Integridad referencial'):
            with self.conn.transaction():
                self.conn.execute("""UPDATE sesiones_entrenamiento SET id_rutina_origen=
                    (SELECT min(id_rutina) FROM rutinas WHERE id_usuario=%s)
                    WHERE id_sesion=(SELECT min(id_sesion) FROM sesiones_entrenamiento WHERE id_usuario=%s)""",
                    (ids['U002'],ids['U001']))
                module.execute(self.conn,self.data,'verify')


if __name__=='__main__': unittest.main()
