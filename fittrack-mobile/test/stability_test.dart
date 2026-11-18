import 'dart:convert';

import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart';
import 'package:fittrack_mobile/features/training/workout_screen.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

http.Response reply(Object value, [int status = 200]) =>
    http.Response(jsonEncode(value), status);

const user = {
  'idUsuario': 1,
  'correo': 'test@example.invalid',
  'rol': 'USUARIO',
};
const storage = FlutterSecureStorage();

void main() {
  setUp(() => FlutterSecureStorage.setMockInitialValues({}));

  test(
    'Google reutiliza la sesión y distingue vinculación requerida',
    () async {
      var attempts = 0;
      final repo = AuthRepository(
        FittrackApi(
          MockClient((request) async {
            if (request.url.path == '/api/v1/usuarios/login/google') {
              expect(jsonDecode(request.body), {
                'idToken': 'fake-token',
                'dispositivo': 'FitTrack Android',
              });
              if (++attempts == 1) {
                return reply({'codigo': 'VINCULACION_REQUERIDA'}, 409);
              }
              return reply({
                'accessToken': 'a',
                'refreshToken': 'r',
                'tipoToken': 'Bearer',
              });
            }
            expect(request.url.path, '/api/v1/usuarios/me');
            expect(request.headers['authorization'], 'Bearer a');
            return reply(user);
          }),
          'https://fittrack.example.invalid',
        ),
      );
      final model = SessionViewModel(repo, storage);
      addTearDown(model.dispose);
      await model.restore();
      await model.loginGoogle('fake-token');
      expect(model.issue, LoginIssue.googleLinkRequired);
      expect(model.user, isNull);
      await model.loginGoogle('fake-token');
      expect(model.user?.id, 1);
      expect(await storage.read(key: 'fittrack.refresh'), 'r');
    },
  );

  testWidgets(
    'Recarga al volver, conserva series sin red y recupera al reabrir',
    (tester) async {
      await storage.write(key: 'fittrack.refresh', value: 'original');
      var reads = 0;
      var offline = false;
      var reps = 8;
      final api = FittrackApi(
        MockClient((request) async {
          switch (request.url.path) {
            case '/api/v1/usuarios/token/refresh':
              return reply({
                'accessToken': 'a',
                'refreshToken': 'r',
                'tipoToken': 'Bearer',
              });
            case '/api/v1/usuarios/me':
              return reply(user);
            case '/api/v1/sesiones/actual':
              reads++;
              expect(request.method, 'GET');
              if (offline) throw http.ClientException('offline');
              return reply({
                'id': 3,
                'nombre': 'Rutina',
                'estado': 'EN_PROGRESO',
                'ejercicios': [
                  {
                    'id': 5,
                    'nombre': 'Sentadilla',
                    'series': 1,
                    'descanso': 60,
                    'unidad': 'KG',
                    'registros': [
                      {
                        'numero': 1,
                        'repeticiones': reps,
                        'segmentos': [
                          {'repeticiones': 4},
                        ],
                      },
                    ],
                  },
                ],
              });
            default:
              throw StateError(request.url.path);
          }
        }),
        'https://fittrack.example.invalid',
      );

      Future<void> open() async {
        final model = SessionViewModel(AuthRepository(api), storage);
        addTearDown(model.dispose);
        await model.restore();
        expect(model.user?.id, 1);
        await tester.pumpWidget(
          MaterialApp(
            localizationsDelegates: [
              ...GlobalMaterialLocalizations.delegates,
              ...AppLocalizations.localizationsDelegates,
            ],
            supportedLocales: AppLocalizations.supportedLocales,
            home: Scaffold(
              body: SingleChildScrollView(
                child: WorkoutScreen(
                  TrainingRepository(model),
                  onPlan: () {},
                  onHome: () {},
                ),
              ),
            ),
          ),
        );
        await tester.pumpAndSettle();
      }

      await open();
      expect(reads, 1);
      expect(find.textContaining('8 '), findsOneWidget);
      offline = true;
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.paused);
      tester.binding.handleAppLifecycleStateChanged(AppLifecycleState.resumed);
      await tester.pumpAndSettle();
      expect(reads, 2);
      expect(find.textContaining('8 '), findsOneWidget);
      offline = false;
      reps = 9;
      final strings = AppLocalizations.of(
        tester.element(find.byType(Scaffold)),
      )!;
      await tester.tap(find.text(strings.profileRetry));
      await tester.pumpAndSettle();
      expect(find.textContaining('9 '), findsOneWidget);

      await tester.pumpWidget(const SizedBox());
      await open();
      expect(reads, 4);
      expect(find.textContaining('9 '), findsOneWidget);
      await tester.tap(find.text(strings.trainSetNumber(1)));
      await tester.pumpAndSettle();
      expect(find.text('4'), findsOneWidget);
    },
  );
}
