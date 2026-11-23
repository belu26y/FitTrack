import 'package:fittrack_mobile/app/fittrack_app.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:fittrack_mobile/features/training/training_repository.dart'
    show week;
import 'package:flutter_test/flutter_test.dart';
import 'package:integration_test/integration_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  IntegrationTestWidgetsFlutterBinding.ensureInitialized();

  testWidgets(
    'Android authenticates against local Spring and opens progress and inbox',
    (tester) async {
      const url = String.fromEnvironment('FITTRACK_API_URL');
      const email = String.fromEnvironment('FITTRACK_TEST_EMAIL');
      const password = String.fromEnvironment('FITTRACK_TEST_PASSWORD');
      expect(url, 'http://10.0.2.2:18080');
      expect(email.endsWith('@example.test') && password.isNotEmpty, isTrue);

      // Pump with bounded waits so a network spinner cannot hang the scenario.
      Future<void> visible(Finder finder) async {
        for (var attempt = 0; attempt < 100; attempt++) {
          await tester.pump(const Duration(milliseconds: 150));
          if (finder.evaluate().isNotEmpty) return;
        }
        throw TestFailure('Screen did not settle: $finder');
      }

      await tester.pumpWidget(const FittrackApp());
      final emailField = find.byKey(const Key('email'));
      final passwordField = find.byKey(const Key('password'));
      await visible(emailField);
      final s = AppLocalizations.of(tester.element(emailField))!;

      await tester.enterText(emailField, email);
      await tester.enterText(passwordField, password);
      final submit = find.widgetWithText(FilledButton, s.submit);
      await tester.ensureVisible(submit);
      await tester.tap(submit);
      final logout = find.widgetWithText(OutlinedButton, s.logout);
      await visible(logout);

      // Recreate the app so secure storage restores the real refresh session.
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pump();
      await tester.pumpWidget(const FittrackApp());
      await visible(logout);

      Future<void> reveal(Finder target) async {
        await tester.pumpAndSettle();
        if (target.evaluate().isEmpty) {
          await tester.scrollUntilVisible(
            target,
            280,
            scrollable: find
                .descendant(
                  of: find.byType(ListView).last,
                  matching: find.byType(Scrollable),
                )
                .first,
            maxScrolls: 25,
          );
        }
        await Scrollable.ensureVisible(tester.element(target), alignment: 0.5);
        await tester.pumpAndSettle();
      }

      await tester.tap(find.text(s.routines).last);
      final openAi = find.widgetWithText(OutlinedButton, s.iaTitle);
      for (final multiple in [false, true]) {
        await visible(openAi);
        await tester.tap(openAi);
        final strength = find.widgetWithText(
          FilterChip,
          s.profilegoals_AUMENTAR_FUERZA,
        );
        final muscleMass = find.widgetWithText(
          FilterChip,
          s.profilegoals_GANAR_MASA_MUSCULAR,
        );
        await visible(strength);
        if (!tester.widget<FilterChip>(strength).selected)
          await tester.tap(strength);
        await tester.pump();
        if (tester.widget<FilterChip>(muscleMass).selected != multiple)
          await tester.tap(muscleMass);
        await tester.pump();
        final chest = find.widgetWithText(FilterChip, 'Pecho');
        await reveal(chest);
        await tester.tap(chest);
        await tester.pump();
        final generate = find.widgetWithText(FilledButton, s.iaGenerate);
        await reveal(generate);
        await tester.tap(generate);
        await visible(find.text(s.iaResult));
        debugPrint(
          multiple
              ? 'Android IA: propuesta de dos objetivos visible'
              : 'Android IA: propuesta de un objetivo visible',
        );
        final edit = find.widgetWithText(FilledButton, s.trainround_editSet);
        await reveal(edit);
        await tester.tap(edit);
        final name = multiple
            ? 'QA Android dos objetivos'
            : 'QA Android un objetivo';
        final nameFields = find.byType(TextFormField);
        await visible(nameFields);
        final nameField = nameFields.first;
        await tester.enterText(nameField, name);
        FocusManager.instance.primaryFocus?.unfocus();
        await tester.pumpAndSettle();
        final save = find.widgetWithText(FilledButton, s.trainSaveRoutine);
        await reveal(save);
        await tester.tap(save);
        await visible(openAi);
        await reveal(find.text(name));
        debugPrint('Android IA: rutina guardada: $name');
      }

      final day = week[DateTime.now().weekday - 1];
      final assignment = find.byWidgetPredicate((w) {
        final key = w.key;
        return w is DropdownButtonFormField<int> &&
            key is ValueKey<(String, int?)> &&
            key.value.$1 == day;
      });
      await reveal(assignment);
      await tester.tap(assignment);
      await tester.pumpAndSettle();
      await tester.tap(find.text('QA Android dos objetivos').last);
      await tester.pumpAndSettle();
      final savePlan = find.widgetWithText(FilledButton, s.trainflow_savePlan);
      await reveal(savePlan);
      await tester.tap(savePlan);
      await visible(find.text(s.trainflow_saved));
      await tester.tap(find.text(s.home).last);
      await visible(find.text('QA Android dos objetivos'));
      debugPrint('Android: rutina asignada al día local visible en Inicio');

      Future<void> tapButton(Type type, String label) async {
        final button = find.ancestor(
          of: find.text(label),
          matching: find.byType(type),
        );
        await visible(button);
        await reveal(button);
        await tester.tap(button);
      }

      // The shared browser fixture seeds a session. Close it via the app
      // before starting the routine that this test assigned.
      await tapButton(FilledButton, s.trainingContinue);
      await tapButton(TextButton, s.trainflow_cancelWorkout);
      await tapButton(FilledButton, s.trainflow_confirm);
      await tapButton(TextButton, s.trainfinal_goHome);
      await tapButton(FilledButton, s.flowStart);
      await tapButton(FilledButton, s.flowStart);
      await tapButton(OutlinedButton, s.trainround_defer);
      await tapButton(FilledButton, s.trainflow_confirm);
      final defer = find.widgetWithText(OutlinedButton, s.trainround_defer);
      for (
        var attempt = 0;
        attempt < 100 && defer.evaluate().isNotEmpty;
        attempt++
      ) {
        await tester.pump(const Duration(milliseconds: 150));
      }
      expect(defer, findsNothing);
      await tester.tap(find.text(s.home).last);
      await tapButton(FilledButton, s.trainingContinue);
      final firstSet = find.widgetWithText(ListTile, s.trainSetNumber(1));
      await visible(firstSet);
      await reveal(firstSet);
      await tester.tap(firstSet);
      final repsField = find.byWidgetPredicate(
        (widget) =>
            widget is TextField &&
            widget.decoration?.labelText == s.trainflow_reps,
      );
      await visible(repsField);
      await tester.enterText(repsField, '8');
      FocusManager.instance.primaryFocus?.unfocus();
      await tapButton(FilledButton, s.trainflow_completeSet);
      final finish = find.widgetWithText(FilledButton, s.trainflow_finish);
      await visible(finish);
      for (
        var attempt = 0;
        attempt < 100 && tester.widget<FilledButton>(finish).onPressed == null;
        attempt++
      ) {
        await tester.pump(const Duration(milliseconds: 150));
      }
      expect(tester.widget<FilledButton>(finish).onPressed, isNotNull);
      await tapButton(FilledButton, s.trainflow_finish);
      await tapButton(FilledButton, s.trainflow_confirm);
      await visible(find.text(s.trainfinal_summaryTitle));
      await visible(find.text(s.trainflow_done));
      debugPrint('Android: sesión parcial retomada y completada');

      await tester.tap(find.text(s.progress).last);
      await visible(find.text(s.periodWeekClosed));
      await visible(find.text(s.periodMonthClosed));
      await visible(find.widgetWithText(ListTile, 'QA Android dos objetivos'));
      debugPrint('Android: sesión guardada visible en historial');

      final inbox = find.widgetWithText(TextButton, s.notifications);
      await tester.tap(inbox);
      await visible(find.text(s.periodRecoveryPreference));
      await tester.tap(logout);
      await visible(emailField);
    },
  );
}
