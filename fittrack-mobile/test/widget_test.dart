import 'dart:convert';

import 'package:fittrack_mobile/app/fittrack_app.dart';
import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/settings/settings_view_model.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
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

void main() {
  setUp(() {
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
    expect(requests, [
      '/api/v1/usuarios/login',
      '/api/v1/usuarios/login',
      '/api/v1/usuarios/me',
    ]);
    expect(
      find.text(s.today),
      findsOneWidget,
      reason: tester
          .widgetList<Text>(find.byType(Text))
          .map((text) => text.data)
          .join(' | '),
    );
    for (final tab in [s.routines, s.workoutTab, s.progress, s.profile]) {
      await tester.tap(find.text(tab).last);
      await tester.pumpAndSettle();
      expect(find.text(s.pending), findsOneWidget);
    }
    await tester.tap(find.text(s.logout));
    await tester.pumpAndSettle();
    expect(find.text(s.welcome), findsOneWidget);
    expect(await storage.read(key: 'fittrack.refresh'), isNull);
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
