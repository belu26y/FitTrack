import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/navigation/admin_screen.dart';
import 'package:fittrack_mobile/features/profile/profile_repository.dart'
    show Json;
import 'package:fittrack_mobile/features/training/progress_screen.dart';
import 'package:fittrack_mobile/features/training/routines_screen.dart';
import 'package:fittrack_mobile/features/training/ai_routine_screen.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart';
import 'package:fittrack_mobile/features/training/experience_feedback.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter/services.dart';
import 'package:flutter/rendering.dart';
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
    http.Response.bytes(utf8.encode(jsonEncode(body)), status);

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

  testWidgets(
    'Evaluación voluntaria: omisión, consentimiento explícito y reintento',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(430, 830));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final writes = <Map>[];
      final repo = await repository(
        MockClient((request) async {
          if (request.url.path.endsWith('/usuarios/login'))
            return reply(session);
          if (request.url.path.endsWith('/usuarios/me')) return reply(user);
          if (!request.url.path.endsWith('/evaluacion-ia'))
            throw StateError('Unexpected route');
          if (request.method == 'PUT') {
            writes.add(jsonDecode(request.body) as Map);
            return writes.length == 1 ? reply({}, 503) : http.Response('', 204);
          }
          return reply({
            'registrada': false,
            'ejercicios': [
              {
                'id': 15,
                'nombre': 'Press de banca',
                'realizado': 'Press en máquina',
                'sustitucion': true,
              },
            ],
          });
        }),
      );
      const frame = ValueKey('experience-frame');
      final output = Platform.environment['FITTRACK_EVIDENCIA_ANDROID'];
      final textFont = Platform.environment['FITTRACK_EVIDENCIA_TEXTO'];
      final iconFont = Platform.environment['FITTRACK_EVIDENCIA_ICONOS'];
      if (output != null && textFont != null && iconFont != null) {
        await tester.runAsync(() async {
          for (final entry in {
            'ExperienceEvidence': textFont,
            'MaterialIcons': iconFont,
          }.entries) {
            final loader = FontLoader(entry.key)
              ..addFont(
                File(entry.value).readAsBytes().then(ByteData.sublistView),
              );
            await loader.load();
          }
        });
      }
      Future<void> open(int id) async {
        await tester.pumpWidget(
          MaterialApp(
            key: ValueKey(id),
            locale: const Locale('es'),
            theme: textFont == null
                ? null
                : ThemeData(fontFamily: 'ExperienceEvidence'),
            localizationsDelegates: [
              ...GlobalMaterialLocalizations.delegates,
              ...AppLocalizations.localizationsDelegates,
            ],
            supportedLocales: AppLocalizations.supportedLocales,
            home: Scaffold(
              body: RepaintBoundary(
                key: frame,
                child: Material(
                  color: const Color(0xFFF8F6FC),
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.all(20),
                    child: ExperienceFeedback(repo, id),
                  ),
                ),
              ),
            ),
          ),
        );
        await tester.tap(find.text('Evaluar rutina (opcional)'));
        await tester.pumpAndSettle();
      }

      await open(3);
      await tester.tap(find.text('Omitir por ahora'));
      await tester.pumpAndSettle();
      expect(writes, isEmpty);
      await open(4);
      expect(find.text('Press de banca → Press en máquina'), findsOneWidget);
      expect(
        tester.widget<CheckboxListTile>(find.byType(CheckboxListTile)).value,
        false,
      );
      await tester.tap(find.byTooltip('4 de 5 estrellas'));
      await tester.pumpAndSettle();
      if (output != null) {
        final boundary = tester.renderObject<RenderRepaintBoundary>(
          find.byKey(frame),
        );
        await tester.runAsync(() async {
          final image = await boundary.toImage(pixelRatio: 2);
          final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
          await File(output).writeAsBytes(bytes!.buffer.asUint8List());
          image.dispose();
        });
      }
      await tester.tap(find.text('Enviar evaluación'));
      await tester.pumpAndSettle();
      expect(writes.single['autorizar'], false);
      expect(find.textContaining('Puedes volver a intentar'), findsOneWidget);
      await tester.tap(find.byType(CheckboxListTile));
      await tester.tap(find.text('Enviar evaluación'));
      await tester.pumpAndSettle();
      expect(writes.last['autorizar'], true);
      expect(find.text('Gracias por tu evaluación.'), findsOneWidget);
    },
  );

  testWidgets(
    'Todas las rutinas abre el buscador y reconoce músculos sin tilde',
    (tester) async {
      await tester.binding.setSurfaceSize(const Size(800, 1100));
      addTearDown(() => tester.binding.setSurfaceSize(null));
      const channel = MethodChannel('fittrack/device');
      final messenger = tester.binding.defaultBinaryMessenger;
      messenger.setMockMethodCallHandler(
        channel,
        (_) async => 'America/La_Paz',
      );
      addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
      final repo = await repository(
        MockClient((request) async {
          return switch (request.url.path) {
            '/api/v1/usuarios/login' => reply(session),
            '/api/v1/usuarios/me' => reply(user),
            '/api/v1/plan-actual' => reply({'dias': []}),
            '/api/v1/rutinas' => reply([
              {
                'id': 7,
                'nombre': 'Trabajo superior',
                'musculos': 'Bíceps',
                'cantidad': 2,
              },
              {
                'id': 8,
                'nombre': 'Trabajo inferior',
                'musculos': 'Glúteos',
                'cantidad': 1,
              },
            ]),
            _ => reply({}, 404),
          };
        }),
      );
      await tester.pumpWidget(
        MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: Scaffold(
            body: SingleChildScrollView(
              child: RoutinesScreen(repo, onAi: (_) async => false),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      final s = AppLocalizations.of(
        tester.element(find.byType(RoutinesScreen)),
      )!;
      expect(find.widgetWithText(ListTile, 'Trabajo superior'), findsNothing);
      final all = find.text(s.mobileAllRoutines);
      await tester.ensureVisible(all);
      await tester.tap(all);
      await tester.pumpAndSettle();
      await tester.enterText(find.byType(TextField), 'biceps');
      await tester.pumpAndSettle();
      expect(find.widgetWithText(ListTile, 'Trabajo superior'), findsOneWidget);
      expect(find.widgetWithText(ListTile, 'Trabajo inferior'), findsNothing);
    },
  );

  test('La activación pública de IA no envía credenciales', () async {
    var requests = 0;
    final client = MockClient((request) async {
      requests++;
      expect(request.method, 'GET');
      expect(
        request.url.toString(),
        'https://fittrack-ml.onrender.com/api/v1/salud',
      );
      expect(request.headers, isNot(contains('authorization')));
      return reply({}, 503);
    });
    await FittrackApi(
      client,
      'https://fittrack-backend-126q.onrender.com',
    ).wakeRoutineService();
    await FittrackApi(
      client,
      'https://other.example.invalid',
    ).wakeRoutineService();
    expect(requests, 1);
  });

  for (final principal in [false, true]) {
    testWidgets('Administración usa el permiso del servidor ($principal)', (
      tester,
    ) async {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(
            const MethodChannel('fittrack/device'),
            (_) async => 'America/La_Paz',
          );
      final paths = <String>[];
      final repo = await repository(
        MockClient((request) async {
          expect(request.method, anyOf('GET', 'POST'));
          paths.add(request.url.path);
          return switch (request.url.path) {
            '/api/v1/usuarios/login' => reply(session),
            '/api/v1/usuarios/me' => reply({...user, 'rol': 'ADMINISTRADOR'}),
            '/api/v1/admin/usuarios/permisos' => reply({
              'gestionarAdministradores': principal,
            }),
            '/api/v1/admin/dashboard' => reply({
              'usuarios': 2,
              'activos30': 1,
              'entrenamientos': 0,
              'rutinasManuales': 1,
              'rutinasIa': 0,
            }),
            _ => throw StateError(request.url.path),
          };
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
          home: AdminScreen(repo),
        ),
      );
      await tester.pumpAndSettle();
      await tester.tap(find.text('Resumen').first);
      await tester.pumpAndSettle();
      expect(
        find.text('Gestionar administradores'),
        principal ? findsOneWidget : findsNothing,
      );
      expect(paths, contains('/api/v1/admin/usuarios/permisos'));
    });
  }

  testWidgets('La edición conserva las repeticiones previstas opcionales', (
    tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(800, 1100));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    final writes = <Json>[];
    final repo = await repository(
      MockClient((request) async {
        switch (request.url.path) {
          case '/api/v1/usuarios/login':
            return reply(session);
          case '/api/v1/usuarios/me':
            return reply(user);
          case '/api/v1/ejercicios/metadata':
            return reply({
              'grupos': [
                {'id': 2, 'nombre': 'Pecho'},
              ],
            });
          case '/api/v1/rutinas/7':
            if (request.method == 'PUT') {
              writes.add(jsonDecode(request.body) as Json);
              return reply({'id': 7}, 200);
            }
            return reply({
              'nombre': 'Mi rutina',
              'grupos': [2],
              'ejercicios': [
                {
                  'idEjercicio': 2,
                  'nombre': 'Press',
                  'series': 3,
                  'repsMin': null,
                  'repsMax': null,
                  'descanso': 60,
                  'unidad': 'KG',
                },
              ],
            });
        }
        throw StateError('Unexpected fixture route');
      }),
    );
    await tester.pumpWidget(
      MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: RoutineEditor(repo, 7),
      ),
    );
    await tester.pumpAndSettle();
    final s = AppLocalizations.of(tester.element(find.byType(RoutineEditor)))!;
    final fields = find.byType(TextFormField);
    expect(find.text(s.trainflow_repsMin), findsNothing);
    expect(find.text(s.trainflow_repsMax), findsNothing);
    final reps = fields.at(3);
    final rest = fields.at(4);
    expect(tester.widget<TextFormField>(reps).initialValue ?? '', isEmpty);
    await tester.enterText(reps, '10–12');
    await tester.enterText(rest, '1,5');
    final save = find.text(s.trainSaveRoutine);
    await tester.ensureVisible(save);
    await tester.tap(save);
    await tester.pumpAndSettle();
    final exercise = (writes.single['ejercicios'] as List).single as Map;
    expect(exercise['series'], 3);
    expect(exercise['repsMin'], 10);
    expect(exercise['descanso'], 90);
    expect(exercise['repsMax'], 12);
  });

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
          case '/api/v1/progreso/dashboard':
            final period = request.url.queryParameters['periodo'];
            expect(period, anyOf('DIA', 'ULTIMO'));
            if (period == 'DIA' && ++attempts == 1) return reply({}, 503);
            return reply({
              'sesiones': [
                {
                  'id': 5,
                  'fecha': '2026-01-02',
                  'nombre': 'Rutina A',
                  'duracion': 600,
                },
              ],
              'ejerciciosDia': [
                {
                  'sesion': 5,
                  'nombre': 'Sentadilla',
                  'series': 1,
                  'repeticiones': 4,
                  'carga': 10,
                },
              ],
              'cambiosDia': [
                {
                  'sesion': 5,
                  'nombre': 'Sentadilla',
                  'estado': 'PROGRESO',
                  'metrica': 'CARGA',
                  'referencia': 4,
                  'antes': 8,
                  'despues': 10,
                },
              ],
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
    expect(find.text(s.progressLatest), findsOneWidget);
    expect(find.text('2026-01-02'), findsOneWidget);
    expect(find.byType(LinearProgressIndicator), findsNothing);
    expect(find.text(s.periodInsufficient), findsNothing);
    expect(find.textContaining('10 KG'), findsOneWidget);
    await tester.tap(find.text(s.history));
    await tester.pumpAndSettle();
    await tester.ensureVisible(find.widgetWithText(ListTile, 'Rutina A'));
    await tester.tap(find.widgetWithText(ListTile, 'Rutina A'));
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
      await tester.binding.setSurfaceSize(
        Size(kind == 'COMPLETADO' ? 800 : 390, 1100),
      );
      addTearDown(() => tester.binding.setSurfaceSize(null));
      final writes = <String>[];
      var healthChecks = 0;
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
              {'idObjetivo': 8, 'nombre': 'GANAR_MASA_MUSCULAR'},
            ]);
          if (path.endsWith('/salud')) {
            if (++healthChecks == 1) return reply({}, 503);
            return reply({'estado': 'OK'});
          }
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
            expect(body['objetivo'], 8);
            expect(body.containsKey('objetivosAdicionales'), isFalse);
            expect(
              body['sesionesReconocidas'],
              kind == 'INCOMPLETO' ? [71] : [],
            );
            return reply({
              'id': 7,
              'minutosEstimados': 30,
              'cantidadGenerada': 1,
              'cantidadSolicitada': 1,
              'explicacionesEjercicios': {
                '2': [
                  'NIVEL_GRUPOS_COMPATIBLES',
                  'PRIORIDAD_MODELO',
                  'DESCONOCIDO',
                ],
              },
              'motivos': [
                'ESTATURA_FUERA_RANGO_DOCUMENTADO',
                'PESO_SUPERA_LIMITE_EQUIPO',
              ],
              'dias': [
                {
                  'nombre': 'Propuesta QA',
                  'grupos': [2],
                  'ejercicios': [
                    {
                      'idEjercicio': 2,
                      'nombre': 'Press de banca',
                      'nombreEn': 'Bench press',
                      'series': 2,
                      'repsMin': 8,
                      'repsMax': 12,
                      'descanso': 60,
                      'unidad': 'KG',
                    },
                  ],
                },
              ],
            });
          }
          if (path.endsWith('/7/guardar')) {
            final body = jsonDecode(request.body) as Map;
            expect(body['nombre'], 'Rutina editada');
            expect((body['ejercicios'] as List).single['series'], 2);
            return reply({'id': 8});
          }
          throw StateError('Unexpected fixture route');
        }),
      );
      await tester.pumpWidget(
        MaterialApp(
          locale: Locale(kind == 'PROGRAMADO' ? 'en' : 'es'),
          theme: ThemeData(
            brightness: kind == 'PROGRAMADO'
                ? Brightness.dark
                : Brightness.light,
          ),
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
      expect(find.text(s.iaPreparing), findsOneWidget);
      expect(find.text(s.profileRetry), findsNothing);
      expect(writes, isEmpty);
      await tester.pump(const Duration(seconds: 4));
      await tester.pumpAndSettle();
      expect(healthChecks, 2);
      expect(find.text(s.iaPreparing), findsNothing);
      await tester.tap(find.byType(DropdownButtonFormField<String>));
      await tester.pumpAndSettle();
      await tester.tap(find.text(s.profilelevels_AVANZADO).last);
      await tester.pumpAndSettle();
      final strength = find.widgetWithText(
        ChoiceChip,
        s.profilegoals_AUMENTAR_FUERZA,
      );
      final mass = find.widgetWithText(
        ChoiceChip,
        s.profilegoals_GANAR_MASA_MUSCULAR,
      );
      await tester.tap(strength);
      await tester.pump();
      expect(tester.widget<ChoiceChip>(strength).selected, isTrue);
      await tester.tap(mass);
      await tester.pump();
      expect(tester.widget<ChoiceChip>(strength).selected, isFalse);
      expect(tester.widget<ChoiceChip>(mass).selected, isTrue);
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
      final why = find.text(s.iaExerciseWhyTitle);
      await tester.ensureVisible(why);
      await tester.tap(why);
      await tester.pumpAndSettle();
      expect(find.text(s.iaExerciseWhyCompatible), findsOneWidget);
      expect(find.text(s.iaExerciseWhyPriority), findsOneWidget);
      expect(find.text('DESCONOCIDO'), findsNothing);
      await tester.tap(why);
      await tester.pumpAndSettle();
      final exercise = find.text(s.iaExerciseDose(2, 8, 12, 60));
      final explanation = find.text(s.iaContextTitle);
      final save = find.text(s.iaReviewAndSave);
      expect(
        tester.getTopLeft(exercise).dy,
        lessThan(tester.getTopLeft(explanation).dy),
      );
      expect(
        tester.getTopLeft(explanation).dy,
        lessThan(tester.getTopLeft(save).dy),
      );
      expect(find.text(s.iaUsedHeightRange), findsOneWidget);
      expect(find.text(s.iaUsedWeightLimit), findsOneWidget);
      expect(writes, ['/api/v1/rutinas/propuestas-ia/jornada-automatica']);
      if (kind == 'PROGRAMADO') {
        await tester.ensureVisible(save);
        await tester.tap(save);
        await tester.pumpAndSettle();
        await tester.enterText(
          find.byType(TextFormField).first,
          'Rutina editada',
        );
        final saveRoutine = find.text(s.trainSaveRoutine);
        await tester.ensureVisible(saveRoutine);
        await tester.tap(saveRoutine);
        await tester.pumpAndSettle();
        expect(writes.last, '/api/v1/rutinas/propuestas-ia/7/guardar');
      }
    });
  }
}
