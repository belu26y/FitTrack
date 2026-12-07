import 'dart:convert';

import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/catalog/reminders.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter/services.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences_platform_interface/in_memory_shared_preferences_async.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

class FakeScheduler extends ReminderScheduler {
  FakeScheduler([super.repository]);

  bool allowed = false;

  @override
  Future<bool> permitted() async => allowed;

  @override
  Future<bool> requestPermission() async => allowed;
}

void main() {
  final binding = TestWidgetsFlutterBinding.ensureInitialized();
  test('El aviso respeta el plan, el descanso y el idioma', () {
    final es = lookupAppLocalizations(const Locale('es'));
    final en = lookupAppLocalizations(const Locale('en'));
    expect(es.reminderGreeting('Yara'), '¡Buenos días, Yara!');
    expect(
      reminderBody(
        es,
        rest: false,
        planned: true,
        muscles: 'glúteos y femorales',
      ),
      contains('glúteos y femorales'),
    );
    expect(
      reminderBody(es, rest: true, planned: true, muscles: 'glúteos'),
      es.reminderRest,
    );
    expect(reminderBody(es, rest: false, planned: false), es.reminderText);
    expect(reminderBody(en, rest: false, planned: true), en.reminderTraining);
    expect(
      reminderBody(
        en,
        rest: false,
        planned: true,
        muscles: 'Glúteos, Isquiotibiales',
      ),
      contains('glutes and hamstrings'),
    );
  });

  test('Programa con el perfil y plan autenticados de la cuenta', () async {
    SharedPreferencesAsyncPlatform.instance =
        InMemorySharedPreferencesAsync.empty();
    FlutterSecureStorage.setMockInitialValues({});
    final client = MockClient((request) async {
      final path = request.url.path.replaceFirst('/api/v1/', '');
      if (path != 'usuarios/login') {
        expect(request.headers['authorization'], 'Bearer access');
      }
      if (path == 'plan-actual') {
        expect(request.url.queryParameters['zona'], 'America/La_Paz');
      }
      final body = switch (path) {
        'usuarios/login' => {
          'accessToken': 'access',
          'refreshToken': 'refresh',
          'tipoToken': 'Bearer',
        },
        'usuarios/me' => {
          'idUsuario': 42,
          'correo': 'test@example.invalid',
          'rol': 'USUARIO',
        },
        'perfil' => {
          'identidad': {'correo': 'test@example.invalid'},
          'nombre': 'Yara',
          'objetivos': [],
          'perfilCompleto': true,
        },
        'plan-actual' => {
          'dias': [
            {'dia': 'LUNES', 'idRutina': 9, 'descanso': false},
            {'dia': 'MARTES', 'idRutina': null, 'descanso': true},
          ],
        },
        'rutinas' => [
          {'id': 9, 'musculos': 'Glúteos, Isquiotibiales'},
          {'id': 10, 'musculos': 'Pecho'},
        ],
        _ => throw StateError('Unexpected request: $path'),
      };
      return http.Response(
        jsonEncode(body),
        200,
        headers: {'content-type': 'application/json; charset=utf-8'},
      );
    });
    final session = SessionViewModel(
      AuthRepository(FittrackApi(client, 'https://example.invalid')),
      const FlutterSecureStorage(),
    );
    addTearDown(session.dispose);
    await session.restore();
    await session.login('test@example.invalid', 'fake');
    final calls = <MethodCall>[];
    binding.defaultBinaryMessenger.setMockMethodCallHandler(
      ReminderScheduler.device,
      (call) async {
        if (call.method == 'timeZone') return 'America/La_Paz';
        calls.add(call);
        return null;
      },
    );
    addTearDown(
      () => binding.defaultBinaryMessenger.setMockMethodCallHandler(
        ReminderScheduler.device,
        null,
      ),
    );
    final scheduler = FakeScheduler(TrainingRepository(session))
      ..allowed = true;
    final strings = lookupAppLocalizations(const Locale('es'));
    expect(await scheduler.apply(true, strings), isTrue);
    final call = calls.single;
    expect(call.method, 'setDailyReminder');
    final payload = call.arguments as Map;
    expect(payload['account'], '42');
    expect(payload['title'], '¡Buenos días, Yara!');
    expect(payload['fallback'], strings.reminderText);
    expect(jsonDecode(payload['bodies'] as String), {
      '1': strings.reminderPlanned('Glúteos y Isquiotibiales'),
      '2': strings.reminderRest,
    });
    await scheduler.clear();
    expect(calls.last.method, 'reminderAccount');
    expect(calls.last.arguments, isNull);
  });

  testWidgets('Permiso denegado, preferencia anterior y cancelación', (
    tester,
  ) async {
    SharedPreferencesAsyncPlatform.instance =
        InMemorySharedPreferencesAsync.empty();
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    final accountCalls = <MethodCall>[];
    messenger.setMockMethodCallHandler(ReminderScheduler.device, (call) async {
      accountCalls.add(call);
      return null;
    });
    final scheduler = FakeScheduler();
    Future<void> open() async {
      await tester.pumpWidget(
        MaterialApp(
          localizationsDelegates: [
            ...GlobalMaterialLocalizations.delegates,
            ...AppLocalizations.localizationsDelegates,
          ],
          supportedLocales: AppLocalizations.supportedLocales,
          home: ReminderScreen(scheduler: scheduler),
        ),
      );
      await tester.pumpAndSettle();
    }

    await open();
    final s = AppLocalizations.of(tester.element(find.byType(Scaffold)))!;
    final toggle = find.byType(SwitchListTile);
    final save = find.text(s.reminderSave);
    expect(tester.widget<SwitchListTile>(toggle).value, false);
    expect(find.text(s.reminderDaily), findsOneWidget);
    await tester.tap(toggle);
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(find.text(s.reminderDenied), findsOneWidget);
    expect(await scheduler.enabled(), false);
    scheduler.allowed = true;
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(await scheduler.enabled(), true);
    await scheduler.preferences.setStringList(scheduler.settingsKey, [
      'on',
      '1080',
      '1',
    ]);
    await tester.pumpWidget(const SizedBox());
    await open();
    expect(tester.widget<SwitchListTile>(toggle).value, true);
    expect(find.byType(FilterChip), findsNothing);
    await tester.tap(toggle);
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(await scheduler.enabled(), false);
    expect(accountCalls.single.method, 'reminderAccount');
    expect(accountCalls.single.arguments, isNull);
  });
}
