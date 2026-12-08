import 'dart:convert';

import 'package:fittrack_mobile/core/muscle_icon.dart';
import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart';
import 'package:fittrack_mobile/features/training/workout_screen.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter/services.dart';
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

  testWidgets('Entrenar muestra los músculos de la jornada completada', (
    tester,
  ) async {
    const channel = MethodChannel('fittrack/device');
    final messenger = tester.binding.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(channel, (_) async => 'America/La_Paz');
    addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
    await storage.write(key: 'fittrack.refresh', value: 'original');
    final api = FittrackApi(
      MockClient((request) async {
        final path = request.url.path;
        if (path.endsWith('/token/refresh')) {
          return reply({
            'accessToken': 'a',
            'refreshToken': 'r',
            'tipoToken': 'Bearer',
          });
        }
        expect(request.method, 'GET');
        if (path.endsWith('/usuarios/me')) return reply(user);
        if (path.endsWith('/sesiones/actual')) return reply({});
        expect(path, '/api/v1/entrenamiento-hoy');
        return http.Response.bytes(
          utf8.encode(
            jsonEncode({
              'estado': 'COMPLETADO',
              'completado': {
                'nombre': 'Rutina de prueba',
                'resumen': {
                  'grupos': [
                    {'codigo': 'PECHO', 'nombre': 'Pecho'},
                    {'codigo': 'TRICEPS', 'nombre': 'Tríceps'},
                  ],
                },
              },
            }),
          ),
          200,
        );
      }),
      'https://fittrack.example.invalid',
    );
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
          body: WorkoutScreen(
            TrainingRepository(model),
            onPlan: () {},
            onHome: () {},
          ),
        ),
      ),
    );
    await tester.pumpAndSettle(
      const Duration(milliseconds: 50),
      EnginePhase.sendSemanticsUpdate,
      const Duration(seconds: 3),
    );
    expect(find.text('Rutina de prueba'), findsOneWidget);
    expect(find.text('Pecho'), findsOneWidget);
    expect(find.text('Tríceps'), findsOneWidget);
    expect(find.byType(MuscleIcon), findsNWidgets(2));
    expect(find.byType(FilledButton), findsNothing);
  });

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
                    'series': 2,
                    'descanso': 60,
                    'unidad': 'KG',
                    'registrosAnteriores': [
                      {
                        'numero': 1,
                        'repeticiones': 5,
                        'carga': 40,
                        'unidad': 'KG',
                      },
                      {'numero': 2, 'repeticiones': 7},
                    ],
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
                  {
                    'id': 6,
                    'nombre': 'Prensa',
                    'series': 1,
                    'descanso': 180,
                    'unidad': 'KG',
                    'registros': [],
                  },
                ],
              });
            case '/api/v1/sesiones/3/ejercicios/5/series/2':
              expect(request.method, 'PUT');
              expect(jsonDecode(request.body)['repeticiones'], 6);
              expect(jsonDecode(request.body)['carga'], 0);
              expect(jsonDecode(request.body)['rir'], 0);
              return reply({
                'id': 3,
                'nombre': 'Rutina',
                'estado': 'EN_PROGRESO',
                'ejercicios': [
                  {
                    'id': 5,
                    'nombre': 'Sentadilla',
                    'series': 2,
                    'descanso': 60,
                    'unidad': 'KG',
                    'registros': [
                      {
                        'numero': 1,
                        'repeticiones': reps,
                        'carga': 0,
                        'unidad': 'KG',
                        'segmentos': [
                          {'repeticiones': 4, 'carga': 0, 'unidad': 'KG'},
                        ],
                      },
                      {
                        'numero': 2,
                        'repeticiones': 6,
                        'carga': 0,
                        'unidad': 'KG',
                      },
                    ],
                  },
                  {
                    'id': 6,
                    'nombre': 'Prensa',
                    'series': 1,
                    'descanso': 180,
                    'unidad': 'KG',
                    'registros': [],
                  },
                ],
              });
            default:
              throw StateError(request.url.path);
          }
        }),
        'https://fittrack.example.invalid',
      );

      var now = DateTime(2026, 12, 7);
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
                  now: () => now,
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
      Navigator.of(tester.element(find.byType(SetEditor))).pop();
      await tester.pumpAndSettle();
      expect(find.textContaining('40 kg'), findsOneWidget);
      final addSet = find.widgetWithText(ListTile, strings.trainSetNumber(2));
      await tester.ensureVisible(addSet);
      await tester.tap(addSet);
      await tester.pumpAndSettle();
      final input = find
          .descendant(
            of: find.byType(SetEditor),
            matching: find.byType(TextFormField),
          )
          .first;
      expect(tester.widget<TextFormField>(input).initialValue, isEmpty);
      final fields = find.descendant(
        of: find.byType(SetEditor),
        matching: find.byType(TextFormField),
      );
      final submit = find.widgetWithText(
        FilledButton,
        strings.trainflow_completeSet,
      );
      await tester.enterText(input, '51');
      await tester.tap(submit);
      await tester.pumpAndSettle();
      expect(find.text(strings.trainRepsRange), findsOneWidget);
      expect(find.text(strings.trainflow_invalidSet), findsOneWidget);
      await tester.enterText(input, '6');
      await tester.enterText(fields.at(1), '0e0');
      await tester.tap(submit);
      await tester.pumpAndSettle();
      expect(find.text(strings.trainInvalidNumber), findsOneWidget);
      await tester.enterText(fields.at(1), '0,00');
      await tester.enterText(fields.at(2), '0');
      await tester.tap(submit);
      await tester.pumpAndSettle();
      final pause = find.text(strings.pauseRest);
      await tester.ensureVisible(pause);
      expect(find.text('${strings.trainRestTimer} · 3:00'), findsOneWidget);
      now = now.add(const Duration(seconds: 10));
      await tester.pump(const Duration(milliseconds: 250));
      await tester.tap(pause);
      await tester.pump();
      expect(find.text(strings.resumeRest), findsOneWidget);
      await tester.tap(find.text('+1 min'));
      await tester.pump();
      expect(find.text('${strings.trainRestTimer} · 3:50'), findsOneWidget);
      await tester.tap(find.text('−1 min'));
      await tester.pump();
      expect(
        tester
            .widget<TextButton>(find.widgetWithText(TextButton, '−1 min'))
            .onPressed,
        isNull,
      );
      await tester.tap(find.text(strings.skipRest));
      await tester.pumpAndSettle();
      expect(find.text(strings.resumeRest), findsNothing);
      final prensa = find.widgetWithText(ChoiceChip, 'Prensa');
      final squat = find.widgetWithText(ChoiceChip, 'Sentadilla');
      expect(tester.widget<ChoiceChip>(prensa).selected, isTrue);
      expect(tester.widget<ChoiceChip>(squat).avatar, isA<Icon>());
      await tester.ensureVisible(squat);
      await tester.tap(squat);
      await tester.pumpAndSettle();
      expect(tester.widget<ChoiceChip>(squat).selected, isTrue);
      final recorded = find.widgetWithText(ListTile, strings.trainSetNumber(2));
      await tester.ensureVisible(recorded);
      await tester.tap(recorded);
      await tester.pumpAndSettle();
      expect(find.byType(SetEditor), findsOneWidget);
      Navigator.of(tester.element(find.byType(SetEditor))).pop();
      await tester.pumpAndSettle();
      expect(tester.widget<ChoiceChip>(squat).selected, isTrue);
      await tester.pumpWidget(const SizedBox());
    },
  );
}
