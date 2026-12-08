import 'dart:convert';

import 'package:fittrack_mobile/app/fittrack_app.dart';
import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/settings/settings_view_model.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:shared_preferences_platform_interface/in_memory_shared_preferences_async.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';

const user = {
  'idUsuario': 1,
  'correo': 'test@example.invalid',
  'rol': 'USUARIO',
};
const storage = FlutterSecureStorage();
const base = 'https://fittrack.example.invalid';

http.Response jsonResponse(Object body, [int status = 200]) =>
    http.Response(jsonEncode(body), status);

http.Response session(String access, String refresh) => jsonResponse({
  'accessToken': access,
  'refreshToken': refresh,
  'tipoToken': 'Bearer',
  'accessExpiresInSeconds': 900,
  'usuario': user,
});

Map<String, Object?> profileData({bool complete = false}) => {
  'identidad': user,
  'nombre': complete ? 'Ada' : null,
  'apellidos': complete ? 'Prueba' : null,
  'nombreUsuario': complete ? 'ada_test' : null,
  'fechaNacimiento': complete ? '1990-03-02' : null,
  'pesoKg': complete ? 65 : null,
  'estaturaCm': complete ? 170 : null,
  'nivelExperiencia': complete ? 'PRINCIPIANTE' : null,
  'genero': complete ? 'MUJER' : null,
  'disponibilidadSemanal': complete ? 3 : null,
  'objetivos': complete
      ? [
          {'idObjetivo': 1, 'nombre': 'AUMENTAR_FUERZA'},
        ]
      : [],
  'perfilCompleto': complete,
};

void main() {
  setUp(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(
          const MethodChannel('fittrack/device'),
          (_) async => 'America/La_Paz',
        );
    FlutterSecureStorage.setMockInitialValues({});
    SharedPreferencesAsyncPlatform.instance =
        InMemorySharedPreferencesAsync.empty();
  });

  testWidgets('Rutas privadas, credenciales incorrectas, acceso y salida', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 760);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    final requests = <String>[];
    final client = MockClient((request) async {
      final path = request.url.path;
      requests.add(path);
      if (path.endsWith('/login')) {
        expect(request.method, 'POST');
        final body = jsonDecode(request.body) as Map;
        expect(body['correo'], user['correo']);
        expect(body['dispositivo'], 'FitTrack Android');
        return body['contrasena'] == 'fake-correct'
            ? session('access', 'refresh')
            : jsonResponse({}, 401);
      }
      if (path.endsWith('/me')) {
        expect(
          request.headers.entries.any(
            (entry) =>
                entry.key.toLowerCase() == 'authorization' &&
                entry.value == 'Bearer access',
          ),
          isTrue,
        );
        return jsonResponse(user);
      }
      if (path == '/api/v1/perfil') return jsonResponse(profileData());
      if (path == '/api/v1/entrenamiento-hoy') {
        return jsonResponse({'estado': 'SIN_PLAN'});
      }
      if (path == '/api/v1/sesiones/actual') return jsonResponse({});
      if (path == '/api/v1/records-personales') return jsonResponse([]);
      if (path == '/api/v1/progreso/dashboard') {
        expect(request.url.queryParameters['periodo'], 'DIA');
        return jsonResponse({'sesiones': [], 'historial': []});
      }
      expect(path, '/api/v1/usuarios/logout');
      expect(jsonDecode(request.body), {'refreshToken': 'refresh'});
      return http.Response('', 204);
    });
    await tester.pumpWidget(FittrackApp(client: client, apiUrl: base));
    await tester.pumpAndSettle();
    final s = AppLocalizations.of(tester.element(find.byType(Scaffold)))!;
    expect(find.text(s.home), findsNothing);

    Future<void> tapText(String label) async {
      final target = find.text(label).first;
      await tester.scrollUntilVisible(
        target,
        100,
        scrollable: find
            .descendant(
              of: find.byType(ListView),
              matching: find.byType(Scrollable),
            )
            .first,
      );
      await tester.ensureVisible(target);
      await tester.tap(target);
      await tester.pumpAndSettle();
    }

    await tester.enterText(
      find.byKey(const Key('email')),
      'test@example.invalid',
    );
    await tester.enterText(find.byKey(const Key('password')), 'fake-wrong');
    await tapText(s.submit);
    expect(find.text(s.credentials), findsOneWidget);
    await tester.enterText(find.byKey(const Key('password')), 'fake-correct');
    await tapText(s.submit);
    expect(requests.take(3), [
      '/api/v1/usuarios/login',
      '/api/v1/usuarios/login',
      '/api/v1/usuarios/me',
    ]);
    expect(
      find.text(s.mobileTodayWorkout),
      findsOneWidget,
      reason: tester
          .widgetList<Text>(find.byType(Text))
          .map((text) => text.data)
          .join(' | '),
    );
    expect(find.text(s.albumTitle), findsNothing);
    expect(find.text(s.recordsTitle), findsNothing);
    expect(find.text(s.evolutionTitle), findsNothing);
    final bar = tester
        .widget<Scaffold>(find.byType(Scaffold))
        .bottomNavigationBar!;
    expect(bar, isA<Material>());
    final labels = find.descendant(
      of: find.byWidget(bar),
      matching: find.byType(Text),
    );
    expect(tester.widgetList<Text>(labels).map((label) => label.data), [
      s.home,
      s.routines,
      s.progress,
      s.exercises,
      s.profile,
    ]);
    await tester.tap(find.byIcon(Icons.menu));
    await tester.pumpAndSettle();
    await tester.tap(find.text(s.albumTitle));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    expect(find.text(s.evolutionTitle), findsOneWidget);
    await tester.pageBack();
    await tester.pumpAndSettle();
    await tester.tap(find.byIcon(Icons.menu));
    await tester.pumpAndSettle();
    await tester.tap(find.text(s.recordsTitle));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    expect(find.text(s.recordsTitle), findsOneWidget);
    await tester.pageBack();
    await tester.pumpAndSettle();
    await tester.tap(find.text(s.progress).last);
    await tester.pumpAndSettle();
    expect(find.text(s.progressNoCompleted), findsOneWidget);
    await tester.tap(find.byIcon(Icons.menu));
    await tester.pumpAndSettle();
    await tester.tap(find.text(s.logout));
    await tester.pumpAndSettle();
    expect(find.text(s.welcome), findsOneWidget);
    expect(await storage.read(key: 'fittrack.refresh'), isNull);
  });

  testWidgets('Perfil incompleto, conflicto y guardado actualizan Inicio', (
    tester,
  ) async {
    await tester.binding.setSurfaceSize(const Size(800, 1100));
    addTearDown(() => tester.binding.setSurfaceSize(null));
    await storage.write(key: 'fittrack.refresh', value: 'original');
    var data = profileData(complete: true)..['perfilCompleto'] = false;
    var attempts = 0;
    final client = MockClient((request) async {
      final path = request.url.path;
      switch (path) {
        case '/api/v1/usuarios/token/refresh':
          return session('access', 'refresh');
        case '/api/v1/usuarios/me':
          return jsonResponse(user);
        case '/api/v1/perfil':
        case '/api/v1/perfil/web':
          expect(request.headers['authorization'], 'Bearer access');
          if (request.method == 'PUT') {
            expect(path, '/api/v1/perfil/web');
            final body = jsonDecode(request.body) as Map<String, dynamic>;
            expect(body['genero'], 'MUJER');
            expect(body['idsObjetivos'], [1]);
            expect(body['pesoKg'], 65);
            expect(body['nombre'], 'Elena');
            attempts++;
            if (attempts == 1) return jsonResponse({}, 409);
            data = {...data, ...body, 'perfilCompleto': true};
          }
          return jsonResponse(data);
        case '/api/v1/objetivos':
          return jsonResponse([
            {'idObjetivo': 1, 'nombre': 'AUMENTAR_FUERZA'},
          ]);
        case '/api/v1/perfil/web/entrenamiento':
          return jsonResponse({
            'inicioGradual': false,
            'limitarEquipo': false,
            'equipos': [],
          });
        case '/api/v1/perfil/web/evaluacion':
          return jsonResponse({'ejercicios': [], 'catalogo': []});
        case '/api/v1/ejercicios/metadata':
          return jsonResponse({'equipamientos': []});
        case '/api/v1/entrenamiento-hoy':
          expect(request.url.queryParameters['zona'], 'America/La_Paz');
          return jsonResponse({
            'estado': 'RUTINA',
            'minutosEstimados': 20,
            'rutina': {
              'nombre': 'Rutina de prueba',
              'musculos': 'Pecho',
              'ejercicios': [
                {'nombre': 'Press banca'},
              ],
            },
          });
        case '/api/v1/sesiones/actual':
          return jsonResponse({});
        default:
          throw StateError(path);
      }
    });
    await tester.pumpWidget(FittrackApp(client: client, apiUrl: base));
    await tester.pumpAndSettle();
    final s = AppLocalizations.of(tester.element(find.byType(Scaffold)))!;
    expect(find.text(s.profileInviteTitle), findsOneWidget);
    expect(find.text(s.mobileTodayWorkout), findsOneWidget);
    expect(find.text(s.today_RUTINA), findsNothing);
    expect(find.text('Rutina de prueba'), findsOneWidget);
    expect(find.text(s.flowStart), findsOneWidget);
    expect(find.text(s.profileComplete), findsOneWidget);
    await tester.tap(find.text(s.profile).last);
    await tester.pumpAndSettle();
    expect(find.text(s.profileTitle), findsOneWidget);
    expect(find.text(s.trainingPreferencesTitle), findsNothing);
    await tester.tap(find.byIcon(Icons.menu));
    await tester.pumpAndSettle();
    await tester.tap(find.text(s.settings));
    await tester.pumpAndSettle();
    await tester.tap(find.text(s.trainingPreferencesTitle));
    await tester.pumpAndSettle();
    expect(find.text(s.trainingPreferencesTitle), findsOneWidget);
    await tester.binding.handlePopRoute();
    await tester.pumpAndSettle();
    expect(find.text(s.profileTitle), findsOneWidget);

    final gender = find.ancestor(
      of: find.text(s.profilefields_genero),
      matching: find.byType(DropdownButtonFormField<String>),
    );
    await tester.ensureVisible(gender);
    await tester.tap(gender);
    await tester.pumpAndSettle();
    expect(find.text(s.profilegenders_HOMBRE), findsOneWidget);
    expect(find.text(s.profilegenders_NO_ESPECIFICADO), findsNothing);
    expect(find.text(s.profilegenders_NO_BINARIO), findsNothing);
    expect(find.text(s.profilegenders_OTRO), findsNothing);
    await tester.tap(find.text(s.profilegenders_MUJER).last);
    await tester.pumpAndSettle();

    final field = find.byKey(ValueKey(s.profilefields_nombre));
    await tester.ensureVisible(field);
    await tester.enterText(field, 'Elena');
    final save = find.widgetWithText(FilledButton, s.profileSave);
    final scrollable = find
        .descendant(
          of: find.byType(ListView),
          matching: find.byType(Scrollable),
        )
        .first;
    FocusManager.instance.primaryFocus?.unfocus();
    await tester.pumpAndSettle();
    await tester.drag(scrollable, const Offset(0, -1800));
    await tester.pumpAndSettle();
    await tester.ensureVisible(save);
    await tester.pumpAndSettle();
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(find.text(s.profileAliasTaken), findsOneWidget);
    expect(tester.widget<TextFormField>(field).controller!.text, 'Elena');

    await tester.ensureVisible(save);
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(attempts, 2);
    expect(find.text(s.flowHello('Elena')), findsOneWidget);
    expect(find.text(s.profileSavedToast), findsOneWidget);
    expect(find.text(s.profileInviteTitle), findsNothing);
    expect(find.text(s.profileComplete), findsNothing);
    expect(find.text(s.flowEditProfile), findsNothing);
  });
  test(
    'Restaura, deduplica renovación y elimina credenciales al expirar',
    () async {
      await storage.write(key: 'fittrack.refresh', value: 'original');
      var rotations = 0;
      final repo = AuthRepository(
        FittrackApi(
          MockClient((request) async {
            if (request.url.path.endsWith('/token/refresh')) {
              rotations++;
              if (rotations == 3) return jsonResponse({}, 401);
              return session('access-$rotations', 'refresh-$rotations');
            }
            return jsonResponse(user);
          }),
          base,
        ),
      );
      final vm = SessionViewModel(repo, storage);
      addTearDown(vm.dispose);
      await vm.restore();
      expect(vm.user?.id, 1);
      Future<String> request(String token) async {
        if (token == 'access-1') throw const ApiFailure(401);
        return token;
      }

      expect(
        await Future.wait([vm.authorized(request), vm.authorized(request)]),
        ['access-2', 'access-2'],
      );
      expect(rotations, 2);
      await expectLater(
        vm.authorized<String>((_) async => throw const ApiFailure(401)),
        throwsA(isA<ApiFailure>()),
      );
      expect(vm.user, isNull);
      expect(vm.issue, LoginIssue.expired);
      expect(await storage.read(key: 'fittrack.refresh'), isNull);
    },
  );

  testWidgets('El tema y el idioma cambian y sobreviven al reinicio', (
    tester,
  ) async {
    final settings = SettingsViewModel(SharedPreferencesAsync());
    await settings.setLocale(const Locale('es'));
    await settings.setThemeMode(ThemeMode.light);
    settings.dispose();
    await tester.pumpWidget(const FittrackApp());
    await tester.pumpAndSettle();
    final s = AppLocalizations.of(tester.element(find.byType(Scaffold)))!;
    expect(s.localeName, 'es');
    await tester.tap(find.byTooltip(s.settings));
    await tester.pumpAndSettle();
    await tester.tap(find.text('EN'));
    await tester.pumpAndSettle();
    final english = AppLocalizations.of(
      tester.element(find.byType(AlertDialog)),
    )!;
    await tester.tap(find.text(english.dark));
    await tester.pumpAndSettle();
    expect(
      Theme.of(tester.element(find.byType(AlertDialog))).brightness,
      Brightness.dark,
    );
    await tester.pumpWidget(const SizedBox());
    await tester.pumpWidget(const FittrackApp());
    await tester.pumpAndSettle();
    final context = tester.element(find.byType(Scaffold));
    expect(AppLocalizations.of(context)!.localeName, 'en');
    expect(Theme.of(context).brightness, Brightness.dark);
  });
}
