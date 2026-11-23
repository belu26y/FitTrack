import 'dart:async';

import 'package:fittrack_mobile/features/catalog/inbox.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:material_ui/material_ui.dart';

import 'dart:convert';

import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:flutter/services.dart';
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
  testWidgets(
    'Analiza una vez, distingue datos insuficientes y recarga la bandeja',
    (tester) async {
      FlutterSecureStorage.setMockInitialValues({});
      const device = MethodChannel('fittrack/device');
      final messenger =
          TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
      messenger.setMockMethodCallHandler(device, (_) async => 'America/La_Paz');
      addTearDown(() => messenger.setMockMethodCallHandler(device, null));
      var analyses = 0, reloads = 0, badge = 0, summaries = 0;
      final response = Completer<http.Response>();
      final client = MockClient((request) async {
        switch (request.url.path) {
          case '/api/v1/usuarios/login':
            return http.Response(
              '{"accessToken":"test","refreshToken":"r","tipoToken":"Bearer"}',
              200,
            );
          case '/api/v1/usuarios/me':
            return http.Response(
              '{"idUsuario":1,"correo":"test@example.invalid","rol":"USUARIO"}',
              200,
            );
          case '/api/v1/notificaciones':
            reloads++;
            return http.Response('{"contenido":[],"total":0}', 200);
          case '/api/v1/notificaciones/preferencias/recuperacion':
            return http.Response('{"activa":true}', 200);
          case '/api/v1/progreso/tendencias/resumenes':
            expect(request.method, 'POST');
            expect(request.url.queryParameters['zona'], 'America/La_Paz');
            summaries++;
            return http.Response('', 204);
          case '/api/v1/progreso/tendencias':
            expect(request.method, 'POST');
            analyses++;
            if (analyses == 1) return response.future;
            return http.Response('{}', analyses == 2 ? 403 : 503);
          default:
            throw StateError(request.url.path);
        }
      });
      final session = SessionViewModel(
        AuthRepository(FittrackApi(client, 'https://fittrack.example.invalid')),
        const FlutterSecureStorage(),
      );
      addTearDown(session.dispose);
      await session.restore();
      await session.login('test@example.invalid', 'fake');
      await tester.pumpWidget(
        MaterialApp(
          localizationsDelegates: [
            ...GlobalMaterialLocalizations.delegates,
            ...AppLocalizations.localizationsDelegates,
          ],
          supportedLocales: AppLocalizations.supportedLocales,
          home: Scaffold(
            body: SingleChildScrollView(
              child: Inbox(
                TrainingRepository(session),
                onProgress: () {},
                onChanged: () => badge++,
              ),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      final s = AppLocalizations.of(tester.element(find.byType(Scaffold)))!;
      expect(find.text(s.catalogfinal_noNotifications), findsOneWidget);
      expect(analyses, 0);
      expect(summaries, 1);
      final button = find.widgetWithText(FilledButton, s.refreshAnalysis);
      await tester.tap(button);
      await tester.pump();
      expect(tester.widget<FilledButton>(button).onPressed, isNull);
      expect(analyses, 1);
      response.complete(
        http.Response('[{"estado":"DATOS_INSUFICIENTES"}]', 200),
      );
      await tester.pumpAndSettle();
      expect(find.text(s.analysisEmpty), findsOneWidget);
      expect(reloads, 2);
      expect(badge, 2);
      for (var i = 0; i < 2; i++) {
        await tester.tap(button);
        await tester.pumpAndSettle();
        expect(find.text(s.trainflow_loadError), findsOneWidget);
      }
      expect(analyses, 3);
      expect(reloads, 2);
    },
  );
}
