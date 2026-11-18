import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:timezone/data/latest_all.dart' as zones;
import 'package:timezone/timezone.dart' as tz;

import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';

class ReminderScheduler {
  final plugin = FlutterLocalNotificationsPlugin();

  Future<bool> apply(Set<int> days, TimeOfDay time, AppLocalizations s) async {
    await plugin.initialize(
      settings: const InitializationSettings(
        android: AndroidInitializationSettings('@mipmap/ic_launcher'),
      ),
    );
    final android = plugin
        .resolvePlatformSpecificImplementation<
          AndroidFlutterLocalNotificationsPlugin
        >()!;
    if (days.isNotEmpty &&
        !(await android.requestNotificationsPermission() ?? false)) {
      return false;
    }
    tz.Location? location;
    if (days.isNotEmpty) {
      final zone = await deviceTimeZone();
      if (zone == null) throw StateError('Device time zone unavailable');
      zones.initializeTimeZones();
      location = tz.getLocation(zone);
    }
    for (var day = 1; day <= 7; day++) {
      final id = 8100 + day;
      if (!days.contains(day)) {
        await plugin.cancel(id: id);
      } else {
        final now = tz.TZDateTime.now(location!);
        await plugin.zonedSchedule(
          id: id,
          title: 'FITTRACK',
          body: s.reminderText,
          scheduledDate: nextReminder(now, day, time),
          notificationDetails: NotificationDetails(
            android: AndroidNotificationDetails(
              'workout_reminders',
              s.reminders,
            ),
          ),
          androidScheduleMode: AndroidScheduleMode.inexactAllowWhileIdle,
          matchDateTimeComponents: DateTimeComponents.dayOfWeekAndTime,
        );
      }
    }
    return true;
  }
}

tz.TZDateTime nextReminder(tz.TZDateTime now, int day, TimeOfDay time) {
  final offset = (day - now.weekday) % 7;
  final candidate = tz.TZDateTime(
    now.location,
    now.year,
    now.month,
    now.day + offset,
    time.hour,
    time.minute,
  );
  if (candidate.isAfter(now)) return candidate;
  return tz.TZDateTime(
    now.location,
    now.year,
    now.month,
    now.day + offset + 7,
    time.hour,
    time.minute,
  );
}

class ReminderScreen extends StatefulWidget {
  const ReminderScreen({this.scheduler, super.key});
  final ReminderScheduler? scheduler;

  @override
  State<ReminderScreen> createState() => _ReminderScreenState();
}

class _ReminderScreenState extends State<ReminderScreen> {
  final preferences = SharedPreferencesAsync();
  late final scheduler = widget.scheduler ?? ReminderScheduler();
  static const key = 'fittrack.workoutReminders';
  final days = <int>{};
  bool enabled = false, busy = true;
  TimeOfDay time = const TimeOfDay(hour: 18, minute: 0);
  String? message;

  @override
  void initState() {
    super.initState();
    restore();
  }

  Future<void> restore() async {
    try {
      final stored = await preferences.getStringList(key);
      if (!mounted || stored == null || stored.length < 2) return;
      enabled = stored[0] == 'on';
      final total = int.parse(stored[1]);
      time = TimeOfDay(hour: total ~/ 60, minute: total % 60);
      days.addAll(stored.skip(2).map(int.parse));
    } catch (_) {
      if (mounted) message = AppLocalizations.of(context)?.trainflow_loadError;
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> save(AppLocalizations s) async {
    if (busy) return;
    if (enabled && days.isEmpty) {
      setState(() => message = s.reminderDays);
      return;
    }
    setState(() {
      busy = true;
      message = null;
    });
    try {
      final applied = await scheduler.apply(
        enabled ? Set.of(days) : {},
        time,
        s,
      );
      if (!applied) {
        if (mounted) message = s.reminderDenied;
        return;
      }
      await preferences.setStringList(key, [
        enabled ? 'on' : 'off',
        '${time.hour * 60 + time.minute}',
        ...days.map((day) => '$day'),
      ]);
      if (mounted) message = s.trainflow_saved;
    } catch (_) {
      if (mounted) message = s.trainflow_saveError;
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return PopScope(
      canPop: !busy,
      child: Scaffold(
        appBar: AppBar(title: Text(s.reminders)),
        body: SafeArea(
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              SwitchListTile(
                title: Text(s.reminders),
                value: enabled,
                onChanged: busy
                    ? null
                    : (value) => setState(() => enabled = value),
              ),
              Wrap(
                spacing: 8,
                children: [
                  for (var day = 1; day <= 7; day++)
                    FilterChip(
                      label: Text(
                        DateFormat.EEEE(s.localeName)
                            .format(DateTime(2024, 1, day)),
                      ),
                      selected: days.contains(day),
                      onSelected: busy
                          ? null
                          : (checked) => setState(() {
                              if (checked) {
                                days.add(day);
                              } else {
                                days.remove(day);
                              }
                            }),
                    ),
                ],
              ),
              OutlinedButton(
                onPressed: busy
                    ? null
                    : () async {
                        final result = await showTimePicker(
                          context: context,
                          initialTime: time,
                        );
                        if (mounted && result != null) {
                          setState(() => time = result);
                        }
                      },
                child: Text(time.format(context)),
              ),
              if (busy) const LinearProgressIndicator(),
              FilledButton(
                onPressed: busy ? null : () => save(s),
                child: Text(s.reminderSave),
              ),
              if (message case final text?)
                Semantics(liveRegion: true, child: Text(text)),
            ],
          ),
        ),
      ),
    );
  }
}
