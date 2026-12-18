import 'package:fittrack_mobile/app/fittrack_app.dart';
import 'package:fittrack_mobile/features/training/workout_screen.dart';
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
      FocusManager.instance.primaryFocus?.unfocus();
      await tester.pumpAndSettle();
      await Scrollable.ensureVisible(tester.element(submit), alignment: 0.5);
      await tester.pumpAndSettle();
      await tester.tap(submit);
      final shell = find.byType(DrawerButton);
      await visible(shell);

      // Recreate the app so secure storage restores the real refresh session.
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pump();
      await tester.pumpWidget(const FittrackApp());
      await visible(shell);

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
      for (final selectMass in [false, true]) {
        await visible(openAi);
        await reveal(openAi);
        await tester.tap(openAi);
        final strength = find.widgetWithText(
          ChoiceChip,
          s.profilegoals_AUMENTAR_FUERZA,
        );
        final muscleMass = find.widgetWithText(
          ChoiceChip,
          s.profilegoals_GANAR_MASA_MUSCULAR,
        );
        await visible(strength);
        if (!tester.widget<ChoiceChip>(strength).selected) {
          await reveal(strength);
          await tester.tap(strength);
        }
        await tester.pump();
        if (selectMass) {
          await reveal(muscleMass);
          await tester.tap(muscleMass);
        }
        await tester.pump();
        expect(tester.widget<ChoiceChip>(muscleMass).selected, selectMass);
        expect(tester.widget<ChoiceChip>(strength).selected, !selectMass);
        final chest = find.widgetWithText(FilterChip, 'Pecho');
        await reveal(chest);
        await tester.tap(chest);
        await tester.pump();
        final generate = find.widgetWithText(FilledButton, s.iaGenerate);
        await reveal(generate);
        await tester.tap(generate);
        await visible(find.text(s.iaResult));
        await visible(find.text(s.iaUsedHeightRange));
        debugPrint('Android IA: propuesta de un único objetivo visible');
        final edit = find.widgetWithText(FilledButton, s.iaReviewAndSave);
        await reveal(edit);
        await tester.tap(edit);
        final name = selectMass
            ? 'QA Android masa muscular'
            : 'QA Android fuerza';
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
        final savedRoutine = find.byWidgetPredicate(
          (widget) =>
              widget is DropdownButton<int> &&
              widget.items?.any(
                    (item) =>
                        item.child is Text && (item.child as Text).data == name,
                  ) ==
                  true,
        );
        await visible(savedRoutine);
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
      await tester.tap(find.text('QA Android masa muscular').last);
      await tester.pumpAndSettle();
      final savePlan = find.widgetWithText(FilledButton, s.trainflow_savePlan);
      await reveal(savePlan);
      await tester.tap(savePlan);
      await visible(find.text(s.trainflow_saved));
      await tester.tap(find.text(s.home).last);
      await visible(find.text('QA Android masa muscular'));
      debugPrint('Android: rutina asignada al día local visible en Inicio');

      Future<void> tapButton(Type type, String label) async {
        final button = find.ancestor(
          of: find.text(label),
          matching: find.byType(type),
        );
        await visible(button);
        if (find.byType(AlertDialog).evaluate().isNotEmpty) {
          // A generation indicator can keep animating behind an open dialog.
          await tester.pump(const Duration(milliseconds: 350));
          await tester.ensureVisible(button);
        } else {
          await reveal(button);
        }
        if (button.hitTestable().evaluate().isEmpty) {
          await Scrollable.ensureVisible(tester.element(button), alignment: 0);
          await tester.pump(const Duration(milliseconds: 350));
        }
        await visible(button.hitTestable());
        await tester.tap(button.hitTestable());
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
      final exercises = find.descendant(
        of: find.byType(WorkoutScreen),
        matching: find.byType(ChoiceChip),
      );
      await visible(exercises);
      final exerciseCount = exercises.evaluate().length;
      for (var index = 0; index < exerciseCount; index++) {
        final chip = exercises.at(index);
        await reveal(chip);
        await tester.tap(chip);
        await tester.pumpAndSettle();
        for (var number = 1; ; number++) {
          final row = find.widgetWithText(ListTile, s.trainSetNumber(number));
          if (row.evaluate().isEmpty) break;
          await reveal(row);
          await tester.tap(row);
          await tester.pumpAndSettle();
          final inputs = find.descendant(
            of: find.byType(SetEditor),
            matching: find.byType(TextFormField),
          );
          await visible(inputs);
          await tester.enterText(inputs.at(0), '8');
          await tester.enterText(inputs.at(1), '0');
          FocusManager.instance.primaryFocus?.unfocus();
          await tapButton(FilledButton, s.trainflow_completeSet);
          await tester.pumpAndSettle();
          if (find.text(s.skipRest).evaluate().isNotEmpty) {
            await tapButton(TextButton, s.skipRest);
            await tester.pumpAndSettle();
          }
        }
      }
      final keepEditing = find.widgetWithText(TextButton, s.trainKeepEditing);
      await visible(keepEditing);
      await tester.tap(keepEditing);
      await tester.pumpAndSettle();
      await tapButton(FilledButton, s.trainSaveRoutine);
      await tapButton(FilledButton, s.trainflow_confirm);
      await visible(find.text(s.trainRoutineComplete));
      await visible(find.text(s.trainflow_done));
      debugPrint('Android: sesión parcial retomada y completada');

      await tapButton(TextButton, 'Rate routine (optional)');
      final stars = find.byTooltip('4 out of 5 stars');
      await visible(stars);
      await reveal(stars);
      await tester.tap(stars);
      final consent = find.widgetWithText(
        CheckboxListTile,
        'I agree to let FITTRACK use this experience without direct identifiers to improve future models.',
      );
      await reveal(consent);
      expect(tester.widget<CheckboxListTile>(consent).value, isFalse);
      await tester.tap(consent);
      await tapButton(FilledButton, 'Send feedback');
      await visible(find.text('Thank you for your feedback.'));

      await tester.tap(find.text(s.progress).last);
      await visible(find.text(s.progressLatest));
      debugPrint('Android: sesión guardada visible en historial');
      if (const bool.fromEnvironment('FITTRACK_TEST_EXPERIENCE_ONLY')) return;

      final screen = find.byType(AlertDialog);
      Future<AppLocalizations> setPreferences(String language) async {
        final labelsBefore = AppLocalizations.of(
          tester.element(find.byType(Scaffold).first),
        )!;
        await tester.tap(shell);
        final preferences = find.widgetWithText(
          ListTile,
          labelsBefore.settings,
        );
        await visible(preferences);
        await tester.tap(preferences);
        await tester.pumpAndSettle();
        await tester.tap(find.text(language.toUpperCase()));
        await tester.pumpAndSettle();
        final labels = AppLocalizations.of(tester.element(screen))!;
        expect(labels.localeName, language);
        final theme = language == 'es' ? labels.dark : labels.light;
        await tester.tap(find.text(theme));
        await tester.pumpAndSettle();
        expect(
          Theme.of(tester.element(screen)).brightness,
          language == 'es' ? Brightness.dark : Brightness.light,
        );
        Navigator.of(tester.element(screen)).pop();
        await tester.pumpAndSettle();
        return labels;
      }

      final inbox = find.byTooltip(s.notifications);
      await tester.tap(inbox);
      await visible(find.text(s.periodRecoveryPreference));

      Future<void> summaries(AppLocalizations labels) async {
        await visible(find.text(labels.periodWeeklyNotice));
        await visible(find.text(labels.periodMonthlyNotice));
        expect(find.text(labels.periodWeeklyNotice), findsOneWidget);
        expect(find.text(labels.periodMonthlyNotice), findsOneWidget);
      }

      await summaries(s);
      await visible(find.text(s.periodRecoveryTitle));
      expect(find.text(s.periodRecoveryTitle), findsOneWidget);
      final spanish = await setPreferences('es');
      await summaries(spanish);
      expect(find.text(spanish.periodRecoveryTitle), findsOneWidget);
      await summaries(await setPreferences('en'));
      final recovery = find.widgetWithText(
        SwitchListTile,
        s.periodRecoveryPreference,
      );
      expect(tester.widget<SwitchListTile>(recovery).value, isTrue);
      await reveal(recovery);
      await tester.tap(recovery);
      for (
        var attempt = 0;
        attempt < 100 && tester.widget<SwitchListTile>(recovery).value;
        attempt++
      ) {
        await tester.pump(const Duration(milliseconds: 150));
      }
      expect(tester.widget<SwitchListTile>(recovery).value, isFalse);
      await tapButton(TextButton, s.catalogfinal_readAll);
      final zeroUnread = find.descendant(
        of: inbox,
        matching: find.byType(Badge),
      );
      await visible(zeroUnread);
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pump();
      await tester.pumpWidget(const FittrackApp());
      await visible(shell);
      await tester.tap(inbox);
      await summaries(s);
      await visible(recovery);
      expect(find.text(s.periodRecoveryTitle), findsOneWidget);
      expect(tester.widget<SwitchListTile>(recovery).value, isFalse);
      expect(tester.widget<Badge>(zeroUnread).isLabelVisible, isFalse);
      debugPrint(
        'Android: resúmenes ES/EN, lectura y recuperación persistidos',
      );
      await tester.tap(find.text(s.home).last);
      await tapButton(TextButton, s.flowEditProfile);
      Finder profileField(String label) => find.byKey(ValueKey(label));
      for (final (label, value) in [
        (s.profilefields_nombre, 'QA Perfil'),
        (s.profilefields_apellidos, 'Android'),
        (s.profilefields_nombreUsuario, 'qa_perfil_android'),
        (s.profilefields_pesoKg, '72'),
        (s.profilefields_estaturaCm, '167'),
      ]) {
        final field = profileField(label);
        await visible(field);
        await reveal(field);
        await tester.enterText(field, value);
      }
      FocusManager.instance.primaryFocus?.unfocus();
      final profileGoal = find.widgetWithText(
        FilterChip,
        s.profilegoals_AUMENTAR_FUERZA,
      );
      await reveal(profileGoal);
      if (!tester.widget<FilterChip>(profileGoal).selected) {
        await tester.tap(profileGoal);
      }
      await tapButton(FilledButton, s.profileSave);
      await visible(find.text(s.profileSavedToast));
      await tester.pumpWidget(const SizedBox.shrink());
      await tester.pump();
      await tester.pumpWidget(const FittrackApp());
      await visible(shell);
      await tapButton(TextButton, s.flowEditProfile);
      for (final (label, value) in [
        (s.profilefields_nombre, 'QA Perfil'),
        (s.profilefields_fechaNacimiento, '1995-06-15'),
        (s.profilefields_pesoKg, '72.0'),
        (s.profilefields_estaturaCm, '167.0'),
      ]) {
        final field = profileField(label);
        await visible(field);
        expect(tester.widget<TextFormField>(field).controller!.text, value);
      }
      expect(find.text(s.profilegenders_MUJER), findsWidgets);
      expect(find.text(s.profilelevels_INTERMEDIO), findsWidgets);
      debugPrint('Android: perfil guardado y verificado al reabrir');
      await tapButton(TextButton, s.trainingPreferencesTitle);
      final limitEquipment = find.widgetWithText(
        SwitchListTile,
        s.trainingLimitEquipment,
      );
      await visible(limitEquipment);
      await reveal(limitEquipment);
      await tester.tap(limitEquipment.hitTestable());
      await tester.pumpAndSettle();
      await reveal(find.widgetWithText(FilledButton, s.trainingSaveEquipment));
      await tapButton(FilledButton, s.trainingSaveEquipment);
      await tester.pumpAndSettle();
      await reveal(find.text(s.profileSavedToast));
      await visible(find.text(s.profileSavedToast));
      Navigator.of(tester.element(find.text(s.trainingPreferencesTitle).last))
          .pop();
      await tester.pumpAndSettle();
      await tapButton(TextButton, s.trainingPreferencesTitle);
      await visible(limitEquipment);
      expect(tester.widget<SwitchListTile>(limitEquipment).value, isTrue);
      Navigator.of(tester.element(find.text(s.trainingPreferencesTitle).last))
          .pop();
      await tester.pumpAndSettle();
      debugPrint(
        'Android: preferencia de equipo guardada en Spring y recuperada al reabrir',
      );
      await tester.tap(shell);
      final logout = find.widgetWithText(ListTile, s.logout);
      await visible(logout);
      await tester.tap(logout);
      await visible(emailField);

      const noticeEmail = String.fromEnvironment('FITTRACK_TEST_NOTICE_EMAIL');
      expect(noticeEmail.endsWith('@example.test'), isTrue);
      await visible(submit);
      await tester.enterText(emailField, noticeEmail);
      await tester.enterText(passwordField, password);
      FocusManager.instance.primaryFocus?.unfocus();
      await tester.pumpAndSettle();
      await tapButton(FilledButton, s.submit);
      await visible(shell);

      for (final language in ['en', 'es']) {
        final labels = await setPreferences(language);

        await tester.tap(find.text(labels.routines).last);
        await tapButton(OutlinedButton, labels.iaTitle);
        if (language == 'en') {
          await visible(find.text(labels.iaProfileRequired));
          await visible(find.text(labels.profilefields_pesoKg));
          expect(
            find.widgetWithText(FilledButton, labels.iaGenerate),
            findsNothing,
          );
          await tapButton(TextButton, labels.iaGoProfile);
          final weight = profileField(labels.profilefields_pesoKg);
          await visible(weight);
          await reveal(weight);
          await tester.enterText(weight, '70');
          FocusManager.instance.primaryFocus?.unfocus();
          await tapButton(FilledButton, labels.profileSave);
          await visible(find.widgetWithText(FilledButton, labels.iaGenerate));
          debugPrint(
            'Android: IA identifica el peso faltante y regresa al generador',
          );
        }
        final strength = find.widgetWithText(
          FilterChip,
          labels.profilegoals_AUMENTAR_FUERZA,
        );
        await visible(strength);
        if (!tester.widget<ChoiceChip>(strength).selected) {
          await reveal(strength);
          await tester.tap(strength);
          await tester.pump();
        }
        for (final muscle in [
          'Cuádriceps',
          'Glúteos',
          'Espalda',
          'Antebrazos',
        ]) {
          final chip = find.widgetWithText(FilterChip, muscle);
          await reveal(chip);
          await tester.tap(chip);
          await tester.pump();
        }

        Future<void> notice(String message, String muscles) async {
          await visible(find.text(message));
          expect(
            find.descendant(of: screen, matching: find.text(muscles)),
            findsOneWidget,
          );
        }

        for (final resume in [true, false]) {
          await tapButton(FilledButton, labels.iaGenerate);
          await notice(labels.iaYesterdayCompleted, 'Cuádriceps, Glúteos');
          debugPrint(
            'Android $language: aviso A con músculos principal y secundario',
          );
          await tapButton(TextButton, labels.iaContinue);
          await notice(labels.iaYesterdayIncomplete, 'Antebrazos');
          if (resume) {
            await tapButton(TextButton, labels.iaResumeYesterday);
            await visible(
              find.text('13 ${labels.trainflow_reps}', findRichText: true),
            );
            debugPrint(
              'Android $language: aviso C abre la sesión con su serie',
            );
            Navigator.of(tester.element(find.text(labels.workoutTab).last))
                .pop();
            await tester.pumpAndSettle();
          } else {
            await tapButton(TextButton, labels.iaSkipYesterday);
            await notice(labels.iaYesterdayPlanned, 'Espalda');
            await tapButton(TextButton, labels.iaContinue);
            await visible(find.text(labels.iaResult));
            debugPrint('Android $language: avisos B y C permiten generar');
          }
        }
        debugPrint('Android: avisos A/B/C recorridos en $language');
        Navigator.of(tester.element(find.text(labels.iaResult))).pop();
        await tester.pumpAndSettle();
      }
    },
  );
}
