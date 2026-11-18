import 'package:fittrack_mobile/features/catalog/reminders.dart';
import 'package:fittrack_mobile/l10n/generated/app_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences_platform_interface/in_memory_shared_preferences_async.dart';
import 'package:shared_preferences_platform_interface/shared_preferences_async_platform_interface.dart';
import 'package:timezone/data/latest_all.dart' as zones;
import 'package:timezone/timezone.dart' as tz;

class FakeScheduler extends ReminderScheduler {
  bool allowed = false;
  final calls = <Set<int>>[];

  @override
  Future<bool> apply(Set<int> days, TimeOfDay time, AppLocalizations s) async {
    calls.add(days);
    return allowed || days.isEmpty;
  }
}

void main() {
  test('Próximo día a la hora local y salto semanal', () {
    zones.initializeTimeZones();
    final zone = tz.getLocation('America/La_Paz');
    final now = tz.TZDateTime(zone, 2026, 11, 16, 18);
    expect(
      nextReminder(now, DateTime.monday, const TimeOfDay(hour: 18, minute: 0)),
      tz.TZDateTime(zone, 2026, 11, 23, 18),
    );
    expect(
      nextReminder(now, DateTime.tuesday, const TimeOfDay(hour: 8, minute: 30)),
      tz.TZDateTime(zone, 2026, 11, 17, 8, 30),
    );
  });

  testWidgets('Permiso denegado, activación persistida y cancelación', (
    tester,
  ) async {
    SharedPreferencesAsyncPlatform.instance =
        InMemorySharedPreferencesAsync.empty();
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
    expect(scheduler.calls, isEmpty);
    await tester.tap(toggle);
    await tester.pumpAndSettle();
    await tester.tap(find.byType(FilterChip).first);
    await tester.pumpAndSettle();
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(find.text(s.reminderDenied), findsOneWidget);
    scheduler.allowed = true;
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(scheduler.calls.last, {1});
    await tester.pumpWidget(const SizedBox());
    await open();
    expect(tester.widget<SwitchListTile>(toggle).value, true);
    await tester.tap(toggle);
    await tester.pumpAndSettle();
    await tester.tap(save);
    await tester.pumpAndSettle();
    expect(scheduler.calls.last, isEmpty);
  });
}
