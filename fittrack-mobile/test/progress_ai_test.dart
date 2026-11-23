import 'dart:convert';

import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/training/progress_screen.dart';
import 'package:fittrack_mobile/features/training/ai_routine_screen.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter/services.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

const user = {
  'idUsuario': 7,
  'correo': 'fake@example.invalid',
  'rol': 'USUARIO',
};
const session = {
  'accessToken': 'test-access',
  'refreshToken': 'test-refresh',
  'tipoToken': 'Bearer',
};
http.Response reply(Object body, [int status = 200]) =>
    http.Response(jsonEncode(body), status);

Future<TrainingRepository> repository(http.Client client) async {
  FlutterSecureStorage.setMockInitialValues({});
  final model = SessionViewModel(
    AuthRepository(FittrackApi(client, 'https://fittrack.example.invalid')),
    const FlutterSecureStorage(),
  );
  addTearDown(model.dispose);
  await model.restore();
  await model.login('fake@example.invalid', 'fake');
  return TrainingRepository(model);
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  testWidgets('Progreso: error de carga, historial y detalle con series', (
    tester,
  ) async {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(
          const MethodChannel('fittrack/device'),
          (_) async => 'America/La_Paz',
        );
    var attempts = 0;
    final repo = await repository(
      MockClient((request) async {
        switch (request.url.path) {
          case '/api/v1/usuarios/login':
            return reply(session);
          case '/api/v1/usuarios/me':
            return reply(user);
          case '/api/v1/progreso':
            if (++attempts == 1) return reply({}, 503);
            return reply({
              'completados': 1,
              'semana': 1,
              'mes': 1,
              'segundos': 600,
              'volumen': 40,
              'historial': [
                {
                  'id': 5,
                  'fecha': '2026-01-02',
                  'nombre': 'Rutina A',
                  'estado': 'COMPLETADO',
                  'duracion': 600,
                  'volumen': 40,
                  'ejercicios': 1,
                },
              ],
            });
          case '/api/v1/sesiones/5/resumen':
            return reply({
              'fecha': '2026-01-02',
              'nombre': 'Rutina A',
              'estado': 'COMPLETADO',
              'duracion': 600,
              'resumen': {
                'series': 1,
                'seriesObjetivo': 2,
                'ejercicios': 1,
                'volumen': 40,
              },
              'ejercicios': [
                {
                  'nombre': 'Sentadilla',
                  'registros': [
                    {
                      'numero': 1,
                      'carga': 10,
                      'unidad': 'KG',
                      'repeticiones': 4,
                    },
                  ],
                },
              ],
            });
          default:
            throw StateError(request.url.path);
        }
      }),
    );
    await tester.pumpWidget(
      MaterialApp(
        locale: const Locale('es'),
        localizationsDelegates: [
          ...GlobalMaterialLocalizations.delegates,
          ...AppLocalizations.localizationsDelegates,
        ],
        supportedLocales: AppLocalizations.supportedLocales,
        home: Scaffold(
          body: SingleChildScrollView(child: ProgressScreen(repo)),
        ),
      ),
    );
    await tester.pumpAndSettle();
    final s = AppLocalizations.of(tester.element(find.byType(Scaffold)))!;
    expect(find.text(s.trainflow_loadError), findsOneWidget);
    await tester.tap(find.text(s.profileRetry));
    await tester.pumpAndSettle();
    expect(find.text('2026-01-02'), findsOneWidget);
    await tester.tap(find.text('Rutina A'));
    await tester.pumpAndSettle();
    expect(find.text(s.trainfinal_summaryTitle), findsOneWidget);
    expect(find.text('Sentadilla'), findsOneWidget);
    expect(find.textContaining('10 KG'), findsOneWidget);
  });

  test(
    'IA autenticada: estado de servicio, solicitud, rechazo y guardado editado',
    () async {
      var generation = 0;
      final repo = await repository(
        MockClient((request) async {
          final path = request.url.path;
          if (path.endsWith('/login')) return reply(session);
          if (path.endsWith('/me')) return reply(user);
          expect(request.headers['authorization'], 'Bearer test-access');
          if (path.endsWith('/salud')) return reply({'estado': 'OK'});
          if (path.endsWith('/contexto-ia')) {
            return reply({'experiencia': 'PRINCIPIANTE'});
          }
          if (path.endsWith('/jornada')) {
            expect(jsonDecode(request.body), {
              'objetivos': [1],
              'grupos': [2],
              'minutos': 45,
            });
            if (++generation == 1) return reply({}, 503);
            return reply({
              'id': 3,
              'dias': [
                {'nombre': 'Propuesta'},
              ],
              'modeloAplicado': true,
            });
          }
          if (path.endsWith('/3/guardar')) {
            expect(jsonDecode(request.body), {'nombre': 'Revisada'});
            return reply({'id': 11, 'nombre': 'Revisada'});
          }
          expect(path, '/api/v1/rutinas/propuestas-ia/4/descartar');
          return http.Response('', 204);
        }),
      );
      expect((await repo.aiContext())['experiencia'], 'PRINCIPIANTE');
      expect((await repo.aiHealth())['estado'], 'OK');
      await expectLater(
        repo.generate([1], [2], 45),
        throwsA(isA<ApiFailure>().having((e) => e.status, 'status', 503)),
      );
      final proposal = await repo.generate([1], [2], 45);
      expect(proposal['modeloAplicado'], true);
      expect(
        (await repo.saveProposal(proposal['id'] as int, {
          'nombre': 'Revisada',
        }))['id'],
        11,
      );
      await repo.discardProposal(4);
    },
  );

  test('Jornada automática conserva avisos reconocidos y zona', () async {
    final repo = await repository(
      MockClient((request) async {
        final path = request.url.path;
        if (path.endsWith('/login')) return reply(session);
        if (path.endsWith('/me')) return reply(user);
        expect(request.headers['authorization'], 'Bearer test-access');
        expect(request.url.queryParameters['zona'], isNotEmpty);
        if (path.endsWith('/avisos-ayer')) {
          expect(request.url.queryParameters['grupos'], '2,3');
          return reply([
            {
              'estado': 'INCOMPLETO',
              'sesion': 71,
              'grupos': [2],
            },
          ]);
        }
        if (path.endsWith('/resumenes')) {
          expect(request.method, 'POST');
          return http.Response('', 204);
        }
        expect(path, endsWith('/jornada-automatica'));
        expect(jsonDecode(request.body), {
          'objetivo': 1,
          'objetivosAdicionales': [8],
          'grupos': [2, 3],
          'minutos': 45,
          'nivel': 'PRINCIPIANTE',
          'sesionesReconocidas': [71],
        });
        return reply({'id': 7});
      }),
    );
    final notices = await repo.yesterdayNotices([2, 3]);
    expect(notices.single['sesion'], 71);
    expect(
      (await repo.generateAutomatic(
        1,
        [2, 3],
        45,
        'PRINCIPIANTE',
        [71],
        additionalGoals: [8],
      ))['id'],
      7,
    );
    await repo.refreshPeriodSummaries();
  });

  for (final kind in ['COMPLETADO', 'PROGRAMADO', 'INCOMPLETO']) {
    testWidgets('IA muestra y respeta aviso $kind', (tester) async {
      final messenger =
          TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
      const channel = MethodChannel('fittrack/device');
      messenger.setMockMethodCallHandler(
        channel,
        (_) async => 'America/La_Paz',
      );
      addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
      await tester.binding.setSurfaceSize(const Size(800, 1100));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final writes = <String>[];
      final repo = await repository(
        MockClient((request) async {
          final path = request.url.path;
          if (path.endsWith('/login')) return reply(session);
          if (path.endsWith('/me')) return reply(user);
          if (request.method != 'GET') writes.add(path);
          if (path.endsWith('/contexto-ia')) {
            expect(request.url.queryParameters['permitirSinObjetivos'], 'true');
            return reply({'objetivos': [], 'experiencia': 'PRINCIPIANTE'});
          }
          if (path.endsWith('/metadata'))
            return reply({
              'grupos': [
                {'id': 2, 'nombre': 'Pecho'},
              ],
            });
          if (path.endsWith('/objetivos'))
            return reply([
              {'idObjetivo': 1, 'nombre': 'AUMENTAR_FUERZA'},
            ]);
          if (path.endsWith('/salud')) return reply({'estado': 'OK'});
          if (path.endsWith('/avisos-ayer')) {
            expect(request.url.queryParameters['grupos'], '2');
            return reply([
              {
                'estado': kind,
                'sesion': kind == 'INCOMPLETO' ? 71 : null,
                'grupos': [2],
              },
            ]);
          }
          if (path.endsWith('/jornada-automatica')) {
            final body = jsonDecode(request.body) as Map;
            expect(body['nivel'], 'AVANZADO');
            expect(
              body['sesionesReconocidas'],
              kind == 'INCOMPLETO' ? [71] : [],
            );
            return reply({
              'id': 7,
              'minutosEstimados': 30,
              'cantidadGenerada': 1,
              'cantidadSolicitada': 1,
              'motivos': ['ESTATURA_FUERA_RANGO_DOCUMENTADO', 'PESO_SUPERA_LIMITE_EQUIPO'],
              'dias': [
                {'nombre': 'Propuesta QA', 'ejercicios': []},
              ],
            });
          }
          throw StateError('Unexpected fixture route');
        }),
      );
      await tester.pumpWidget(
        MaterialApp(
          locale: Locale(kind == 'PROGRAMADO' ? 'en' : 'es'),
          localizationsDelegates: [
            ...GlobalMaterialLocalizations.delegates,
            ...AppLocalizations.localizationsDelegates,
          ],
          supportedLocales: AppLocalizations.supportedLocales,
          home: AiRoutineScreen(repo, onProfile: () async {}),
        ),
      );
      await tester.pumpAndSettle();
      final s = AppLocalizations.of(
        tester.element(find.byType(AiRoutineScreen)),
      )!;
      await tester.tap(find.byType(DropdownButtonFormField<String>));
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.profilelevels_AVANZADO).last);
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.profilegoals_AUMENTAR_FUERZA));
      await tester.tap(find.text('Pecho'));
      await tester.pumpAndSettle();
      await tester.ensureVisible(find.text(s.iaGenerate));
      await tester.tap(find.text(s.iaGenerate));
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 350));
      expect(
        find.text(switch (kind) {
          'COMPLETADO' => s.iaYesterdayCompleted,
          'PROGRAMADO' => s.iaYesterdayPlanned,
          _ => s.iaYesterdayIncomplete,
        }),
        findsOneWidget,
      );
      expect(
        find.descendant(
          of: find.byType(AlertDialog),
          matching: find.text('Pecho'),
        ),
        findsOneWidget,
      );
      expect(writes, isEmpty);
      if (kind == 'INCOMPLETO')
        expect(find.text(s.iaResumeYesterday), findsOneWidget);
      await tester.tap(
        find.text(kind == 'INCOMPLETO' ? s.iaSkipYesterday : s.iaContinue),
      );
      await tester.pumpAndSettle();
      expect(find.text('Propuesta QA'), findsOneWidget);
      expect(find.text(s.iaUsedHeightRange), findsOneWidget);
      expect(find.text(s.iaUsedWeightLimit), findsOneWidget);
      expect(writes, ['/api/v1/rutinas/propuestas-ia/jornada-automatica']);
    });
  }
}
