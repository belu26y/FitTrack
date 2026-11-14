import 'dart:convert';

import 'package:fittrack_mobile/features/auth/auth_repository.dart';
import 'package:fittrack_mobile/features/auth/session_view_model.dart';
import 'package:fittrack_mobile/features/catalog/exercises.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  for (final status in [201, 400, 204]) {
    testWidgets('Catálogo y creación con HTTP $status', (tester) async {
      FlutterSecureStorage.setMockInitialValues({});
      final queries = <Map<String, String>>[];
      var posts = 0;
      final api = FittrackApi(
        MockClient((request) async {
          final path = request.url.path;
          Object body;
          var code = 200;
          switch (path) {
            case '/api/v1/usuarios/login':
              body = {
                'accessToken': 'a',
                'refreshToken': 'r',
                'tipoToken': 'Bearer',
              };
            case '/api/v1/usuarios/me':
              body = {
                'idUsuario': 1,
                'correo': 'test@example.invalid',
                'rol': 'USUARIO',
              };
            case '/api/v1/ejercicios/metadata':
              body = {
                'grupos': [
                  {'id': 2, 'nombre': 'Espalda'},
                ],
                'equipamientos': [
                  {'id': 3, 'nombre': 'Banda'},
                ],
              };
            case '/api/v1/ejercicios':
              if (request.method == 'POST') {
                posts++;
                final payload = jsonDecode(request.body) as Map;
                expect(payload['nombre'], 'Ejercicio Z');
                expect(payload['principales'], [2]);
                expect(payload['equipamientos'], [3]);
                expect(payload['secundarios'], isEmpty);
                expect(payload['multimedia'], isEmpty);
                expect(payload['dificultad'], 'PRINCIPIANTE');
                code = status;
                body = status == 201 ? {'id': 50, 'nombre': 'Ejercicio Z'} : {};
              } else {
                queries.add(request.url.queryParameters);
                final rows = request.url.queryParameters.containsKey('texto')
                    ? []
                    : [
                        {'id': 2, 'nombre': 'Remo'},
                      ];
                body = {'contenido': rows, 'total': rows.length};
              }
            default:
              throw StateError(path);
          }
          return http.Response(code == 204 ? '' : jsonEncode(body), code);
        }),
        'https://fittrack.example.invalid',
      );
      final session = SessionViewModel(
        AuthRepository(api),
        const FlutterSecureStorage(),
      );
      addTearDown(session.dispose);
      await session.restore();
      await session.login('test@example.invalid', 'fake');
      await tester.pumpWidget(
        MaterialApp(
          locale: const Locale('es'),
          localizationsDelegates: [
            ...GlobalMaterialLocalizations.delegates,
            ...AppLocalizations.localizationsDelegates,
          ],
          supportedLocales: AppLocalizations.supportedLocales,
          home: Scaffold(
            body: SingleChildScrollView(
              child: Exercises(TrainingRepository(session)),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      final s = AppLocalizations.of(tester.element(find.byType(Scaffold)))!;
      Future<void> tap(Finder target) async {
        await tester.ensureVisible(target);
        await tester.pumpAndSettle();
        await tester.tap(target);
        await tester.pumpAndSettle();
      }

      expect(find.byType(DropdownButtonFormField<String>), findsNothing);
      expect(
        queries.last.keys,
        unorderedEquals(['pagina', 'tamano', 'idioma']),
      );
      await tester.enterText(find.byType(TextField).first, 'sin coincidencias');
      await tap(find.byTooltip(s.catalogex_search));
      expect(queries.last, containsPair('texto', 'sin coincidencias'));
      expect(
        queries.last.keys,
        unorderedEquals(['texto', 'pagina', 'tamano', 'idioma']),
      );
      expect(find.text(s.catalogex_empty), findsOneWidget);
      await tester.enterText(find.byType(TextField).first, '');
      await tap(find.byTooltip(s.catalogex_search));
      expect(
        queries.last.keys,
        unorderedEquals(['pagina', 'tamano', 'idioma']),
      );
      expect(find.text('Remo'), findsOneWidget);
      await tap(find.text(s.catalogex_create));
      await tester.enterText(find.byType(TextFormField).first, 'Ejercicio Z');
      await tap(find.byType(DropdownButtonFormField<String>));
      await tap(find.text(s.profilelevels_PRINCIPIANTE).last);
      await tap(find.widgetWithText(FilterChip, 'Espalda').first);
      await tap(find.widgetWithText(FilterChip, 'Banda'));
      final before = queries.length;
      await tap(find.text(s.trainround_saveChanges));
      expect(posts, 1);
      if (status == 201) {
        expect(find.text(s.catalogSaved), findsOneWidget);
        expect(find.text('Ejercicio Z'), findsOneWidget);
        expect(queries.length, before + 1);
      } else {
        expect(find.byType(ExerciseForm), findsOneWidget);
        expect(
          find.text(status == 400 ? s.profileInvalid : s.catalogUnconfirmed),
          findsOneWidget,
        );
        expect(
          tester
              .widget<FilledButton>(
                find.widgetWithText(FilledButton, s.trainround_saveChanges),
              )
              .onPressed,
          status == 204 ? isNull : isNotNull,
        );
      }
    });
  }
}
