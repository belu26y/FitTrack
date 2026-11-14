import 'dart:convert';

import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  test(
    'Catálogo filtrado y bandeja usan la sesión y los contratos REST',
    () async {
      FlutterSecureStorage.setMockInitialValues({});
      var read = false;
      final paths = <String>[];
      final client = MockClient((request) async {
        final path = request.url.path;
        paths.add(path);
        Object result;
        switch (path) {
          case '/api/v1/usuarios/login':
            result = {
              'accessToken': 'test',
              'refreshToken': 'test-refresh',
              'tipoToken': 'Bearer',
            };
          case '/api/v1/usuarios/me':
            result = {
              'idUsuario': 1,
              'correo': 'test@example.invalid',
              'rol': 'USUARIO',
            };
          case '/api/v1/ejercicios':
            expect(request.url.queryParameters, {
              'texto': 'remo',
              'grupo': '2',
              'idioma': 'es',
            });
            result = {
              'contenido': [
                {'id': 2, 'nombre': 'Remo'},
              ],
              'total': 1,
            };
          case '/api/v1/ejercicios/2':
            result = {'id': 2, 'editable': false, 'nombre': 'Remo'};
          case '/api/v1/notificaciones':
            result = {
              'contenido': [
                {'id': 3, 'leida': read},
              ],
              'total': 1,
            };
          case '/api/v1/notificaciones/3/lectura':
            expect(request.method, 'PUT');
            read = true;
            return http.Response('', 204);
          default:
            return http.Response('{}', 503);
        }
        if (!path.endsWith('/login')) {
          expect(request.headers['authorization'], 'Bearer test');
        }
        return http.Response(jsonEncode(result), 200);
      });
      final session = SessionViewModel(
        AuthRepository(FittrackApi(client, 'https://fittrack.example.invalid')),
        const FlutterSecureStorage(),
      );
      addTearDown(session.dispose);
      await session.restore();
      await session.login('test@example.invalid', 'fake');
      final repo = TrainingRepository(session);
      final catalog = await repo.object(
        'ejercicios',
        query: {'texto': 'remo', 'grupo': '2', 'idioma': 'es'},
      );
      expect(catalog['total'], 1);
      expect((await repo.object('ejercicios/2'))['editable'], false);
      Future<bool> isRead() async =>
          ((await repo.object('notificaciones'))['contenido'] as List)
                  .single['leida']
              as bool;
      expect(await isRead(), false);
      await repo.request('notificaciones/3/lectura', method: 'PUT');
      expect(await isRead(), true);
      expect(paths.where((path) => path.endsWith('/lectura')), hasLength(1));
      await expectLater(
        repo.object('notificaciones/no-leidas'),
        throwsA(isA<ApiFailure>().having((e) => e.status, 'status', 503)),
      );
    },
  );
}
