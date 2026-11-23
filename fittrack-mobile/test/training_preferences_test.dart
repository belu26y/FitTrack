import 'dart:convert';

import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/profile/profile_repository.dart';
import 'package:fittrack_mobile/features/profile/training_preferences_screen.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('Saves shared preferences and preserves exercise declarations', (
    tester,
  ) async {
    FlutterSecureStorage.setMockInitialValues({});
    Json preferences = {
      'inicioGradual': false,
      'limitarEquipo': false,
      'equipos': <int>[],
    };
    final assessment = <String, dynamic>{
      'catalogo': [
        {
          'id': 1,
          'nombre': 'Remo',
          'nombreEn': 'Row',
          'equipos': [4],
        },
      ],
      'ejercicios': [
        {
          'idEjercicio': 1,
          'experiencia': 'PUEDO',
          'evitar': false,
          'equipo': null,
        },
      ],
    };
    final client = MockClient((request) async {
      Object result;
      switch (request.url.path) {
        case '/api/v1/usuarios/login':
          result = {
            'accessToken': 'test',
            'refreshToken': 'test',
            'tipoToken': 'Bearer',
          };
        case '/api/v1/usuarios/me':
          result = {
            'idUsuario': 1,
            'correo': 'test@example.invalid',
            'rol': 'USUARIO',
          };
        case '/api/v1/perfil/web/entrenamiento':
          if (request.method == 'PUT')
            preferences = jsonDecode(request.body) as Json;
          result = preferences;
        case '/api/v1/perfil/web/evaluacion':
          if (request.method == 'PUT')
            assessment['ejercicios'] =
                (jsonDecode(request.body) as Json)['ejercicios'];
          result = assessment;
        case '/api/v1/ejercicios/metadata':
          result = {
            'equipamientos': [
              {'id': 4, 'codigo': 'BANCO', 'nombre': 'Bench'},
            ],
          };
        default:
          return http.Response('{}', 404);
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
    final screen = MaterialApp(
      locale: const Locale('en'),
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      supportedLocales: AppLocalizations.supportedLocales,
      home: TrainingPreferencesScreen(ProfileRepository(session)),
    );
    await tester.pumpWidget(screen);
    await tester.pumpAndSettle();
    await tester.tap(find.byType(SwitchListTile).last);
    await tester.pumpAndSettle();
    await tester.tap(find.text('Bench'));
    await tester.tap(find.text('Save training preferences'));
    await tester.pumpAndSettle();
    expect(preferences, {
      'inicioGradual': false,
      'limitarEquipo': true,
      'equipos': [4],
    });
    await tester.tap(find.text('Exercises to avoid'));
    await tester.pumpAndSettle();
    await tester.ensureVisible(find.text('Row'));
    await tester.tap(find.text('Row'));
    await tester.ensureVisible(find.text('Save exercises to avoid'));
    await tester.tap(find.text('Save exercises to avoid'));
    await tester.pumpAndSettle();
    expect(assessment['ejercicios'], [
      {
        'idEjercicio': 1,
        'experiencia': 'PUEDO',
        'evitar': true,
        'equipo': null,
      },
    ]);
  });
}
