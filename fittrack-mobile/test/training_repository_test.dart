import 'dart:convert';

import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart';
import 'package:flutter/services.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

http.Response json(Object data, [int status = 200]) =>
    http.Response(jsonEncode(data), status);

void main() {
  final binding = TestWidgetsFlutterBinding.ensureInitialized();
  test('Rutinas, plan y sesión usan contratos autenticados', () async {
    const device = MethodChannel('fittrack/device');
    final messenger = binding.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(device, (_) async => 'America/La_Paz');
    addTearDown(() => messenger.setMockMethodCallHandler(device, null));
    const storage = FlutterSecureStorage();
    FlutterSecureStorage.setMockInitialValues({});
    const user = {
      'idUsuario': 1,
      'correo': 'test@example.invalid',
      'rol': 'USUARIO',
    };
    const routine = {
      'nombre': 'Piernas',
      'descripcion': '',
      'grupos': [8],
      'ejercicios': [
        {
          'idEjercicio': 5,
          'series': 3,
          'repsMin': 8,
          'repsMax': 12,
          'descanso': 60,
          'unidad': 'KG',
          'notas': '',
        },
      ],
    };
    final calls = <String>[];
    final client = MockClient((request) async {
      final path = request.url.path.replaceFirst('/api/v1/', '');
      final body = request.body.isEmpty ? null : jsonDecode(request.body);
      calls.add('${request.method} $path');
      if (path == 'usuarios/login') {
        return json({
          'accessToken': 'access',
          'refreshToken': 'refresh',
          'tipoToken': 'Bearer',
        });
      }
      expect(request.headers['authorization'], 'Bearer access');
      switch (path) {
        case 'usuarios/me':
          return json(user);
        case 'rutinas':
          if (request.method == 'GET') return json([]);
          expect(body, routine);
          return json({...routine, 'id': 2});
        case 'rutinas/2':
          expect(body, routine);
          return json({...routine, 'id': 2});
        case 'plan-actual':
          expect(request.url.queryParameters['zona'], 'America/La_Paz');
          final days = body['dias'] as List;
          expect(days.length, 7);
          expect(days.first, {
            'dia': 'LUNES',
            'idRutina': 2,
            'descanso': false,
          });
          expect(days.last['descanso'], true);
          return json(body);
        case 'sesiones':
          expect(request.url.queryParameters['idioma'], 'es');
          expect(request.url.queryParameters['zona'], 'America/La_Paz');
          return json({'id': 3, 'estado': 'EN_PROGRESO'});
        case 'sesiones/actual':
          return json({'id': 3, 'estado': 'EN_PROGRESO'});
        case 'sesiones/3/ejercicios/4/series/1':
          expect(body, {'repeticiones': 9, 'unidad': 'KG'});
          return json({'id': 3, 'estado': 'EN_PROGRESO'});
        case 'sesiones/3/cierre':
          expect(body, {'estado': 'COMPLETADO'});
          return json({'id': 3, 'estado': 'COMPLETADO'});
        default:
          return json({}, 409);
      }
    });
    final model = SessionViewModel(
      AuthRepository(FittrackApi(client, 'https://fittrack.example.invalid')),
      storage,
    );
    addTearDown(model.dispose);
    await model.restore();
    await model.login('test@example.invalid', 'fake');
    final repo = TrainingRepository(model);

    expect(await repo.routines(), isEmpty);
    expect((await repo.saveRoutine(null, routine))['id'], 2);
    await repo.saveRoutine(2, routine);
    await repo.savePlan('Plan', {'LUNES': 2});
    expect((await repo.start('es'))['id'], 3);
    expect((await repo.object('sesiones/actual'))['id'], 3);
    await repo.object(
      'sesiones/3/ejercicios/4/series/1',
      method: 'PUT',
      body: {'repeticiones': 9, 'unidad': 'KG'},
    );
    final result = await repo.object(
      'sesiones/3/cierre',
      method: 'PUT',
      body: {'estado': 'COMPLETADO'},
    );
    expect(result['estado'], 'COMPLETADO');
    await expectLater(
      repo.object('sesiones/99'),
      throwsA(isA<ApiFailure>().having((error) => error.status, 'status', 409)),
    );
    expect(calls.skip(2), [
      'GET rutinas',
      'POST rutinas',
      'PUT rutinas/2',
      'PUT plan-actual',
      'POST sesiones',
      'GET sesiones/actual',
      'PUT sesiones/3/ejercicios/4/series/1',
      'PUT sesiones/3/cierre',
      'GET sesiones/99',
    ]);
  });
}
