import 'dart:convert';

import 'package:flutter/services.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../training/training_repository.dart';

class ReminderScheduler {
  ReminderScheduler([this.repository])
    : account = repository?.session.user?.id.toString();

  static const device = MethodChannel('fittrack/device');
  final TrainingRepository? repository;
  final String? account;
  final plugin = FlutterLocalNotificationsPlugin();
  final preferences = SharedPreferencesAsync();
  VoidCallback? openWorkout;
  Future<void>? _initialization;
  int _revision = 0;
  bool _closed = false;
  bool _saving = false;

  String get settingsKey => 'fittrack.workoutReminders.${account ?? 0}';

  static Future<void> keepAccount(String? account) async {
    try {
      await device.invokeMethod<void>('reminderAccount', account);
    } on MissingPluginException {
      // Local reminders are available only on Android.
    }
  }

  Future<bool> enabled() async =>
      (await preferences.getStringList(settingsKey))?.firstOrNull == 'on';

  AndroidFlutterLocalNotificationsPlugin? get _android => plugin
      .resolvePlatformSpecificImplementation<
        AndroidFlutterLocalNotificationsPlugin
      >();

  Future<bool> permitted() async =>
      await _android?.areNotificationsEnabled() ?? false;

  Future<bool> requestPermission() async =>
      await _android?.requestNotificationsPermission() ?? false;

  Future<void> initialize() => _initialization ??= _initialize();

  Future<void> _initialize() async {
    await plugin.initialize(
      settings: const InitializationSettings(
        android: AndroidInitializationSettings('@mipmap/ic_launcher'),
      ),
    );
    for (var id = 8101; id <= 8107; id++) {
      await plugin.cancel(id: id);
    }
  }

  Future<void> checkNotificationTap() async {
    try {
      if (await device.invokeMethod<bool>('consumeReminderTap') == true) {
        openWorkout?.call();
      }
    } on MissingPluginException {
      // Local reminders are available only on Android.
    }
  }

  void close() {
    _closed = true;
    _revision++;
  }

  Future<void> clear() async {
    close();
    await keepAccount(null);
  }

  Future<bool> apply(bool value, AppLocalizations strings) async {
    _saving = true;
    _revision++;
    try {
      if (value && !await permitted() && !await requestPermission()) {
        return false;
      }
      if (_closed) return false;
      if (!value) await keepAccount(null);
      await preferences.setStringList(settingsKey, [value ? 'on' : 'off']);
      if (value) await _sync(strings);
      return true;
    } finally {
      _saving = false;
    }
  }

  Future<void> sync(AppLocalizations strings) async {
    if (!_saving) await _sync(strings);
  }

  Future<void> _sync(AppLocalizations strings) async {
    final training = repository;
    final owner = account;
    if (_closed || training == null || owner == null) return;
    final revision = ++_revision;
    bool isCurrent() =>
        !_closed &&
        revision == _revision &&
        training.session.user?.id.toString() == owner;

    final on = await enabled();
    if (!isCurrent()) return;
    if (!on || !await permitted()) {
      if (isCurrent()) await keepAccount(null);
      return;
    }

    final profile = ProfileRepository(training.session);
    final data = await (
      profile
          .load()
          .then<String?>((value) => value.name)
          .onError((_, _) => null),
      training.plan().onError((_, _) => <String, dynamic>{}),
      training.routines().onError((_, _) => <Json>[]),
      profile.trainingProfile().onError((_, _) => <String, dynamic>{}),
    ).wait;
    if (!isCurrent()) return;
    final name = data.$1?.trim();
    final muscles = {
      for (final routine in data.$3)
        routine['id']: (routine['musculos'] as String?)?.trim(),
    };
    final preferences = data.$4['configuracion'] as Json?;
    final now = DateTime.now();
    final monday = now
        .subtract(Duration(days: now.weekday - 1))
        .toIso8601String()
        .substring(0, 10);
    final availability = preferences == null
        ? null
        : preferences['flexible'] == true
        ? ((preferences['semanas'] as Json)[monday] as Json? ??
              <String, dynamic>{})
        : preferences['habitual'] as Json;
    const weekdays = [
      'MONDAY',
      'TUESDAY',
      'WEDNESDAY',
      'THURSDAY',
      'FRIDAY',
      'SATURDAY',
      'SUNDAY',
    ];
    final bodies = <String, String>{};
    for (final day in (data.$2['dias'] as List? ?? []).whereType<Json>()) {
      if (day['dia'] is! String) continue;
      final weekday = week.indexOf(day['dia'] as String) + 1;
      if (weekday == 0) continue;
      bodies['$weekday'] = reminderBody(
        strings,
        rest:
            day['descanso'] == true ||
            (availability != null &&
                !availability.containsKey(weekdays[weekday - 1])),
        planned:
            day['idRutina'] != null &&
            (availability == null ||
                availability.containsKey(weekdays[weekday - 1])),
        muscles: muscles[day['idRutina']],
      );
    }
    await device.invokeMethod<void>('setDailyReminder', {
      'account': owner,
      'channel': strings.reminders,
      'title': name == null || name.isEmpty
          ? 'FITTRACK'
          : strings.reminderGreeting(name),
      'fallback': strings.reminderText,
      'bodies': jsonEncode(bodies),
    });
  }
}

String reminderBody(
  AppLocalizations strings, {
  required bool rest,
  required bool planned,
  String? muscles,
}) {
  if (rest) return strings.reminderRest;
  if (planned && muscles != null && muscles.isNotEmpty) {
    const english = {
      'Pecho': 'chest',
      'Espalda': 'back',
      'Hombros': 'shoulders',
      'Bíceps': 'biceps',
      'Tríceps': 'triceps',
      'Antebrazos': 'forearms',
      'Cuádriceps': 'quadriceps',
      'Isquiotibiales': 'hamstrings',
      'Glúteos': 'glutes',
      'Pantorrillas': 'calves',
      'Abdomen/Core': 'core',
      'Aductores': 'adductors',
      'Abductores': 'abductors',
    };
    final groups = muscles
        .split(', ')
        .map(
          (group) =>
              strings.localeName == 'en' ? english[group] ?? group : group,
        );
    final names = groups.toList();
    final conjunction = strings.localeName == 'en' ? ' and ' : ' y ';
    final label = names.length == 1
        ? names.single
        : '${names.take(names.length - 1).join(', ')}$conjunction${names.last}';
    return strings.reminderPlanned(label);
  }
  return planned ? strings.reminderTraining : strings.reminderText;
}

class ReminderScreen extends StatefulWidget {
  const ReminderScreen({this.scheduler, super.key});
  final ReminderScheduler? scheduler;

  @override
  State<ReminderScreen> createState() => _ReminderScreenState();
}

class _ReminderScreenState extends State<ReminderScreen> {
  late final scheduler = widget.scheduler ?? ReminderScheduler();
  bool enabled = false, busy = true;
  bool? permissionGranted;
  String? message;

  @override
  void initState() {
    super.initState();
    restore();
  }

  Future<void> restore() async {
    try {
      if (scheduler.repository != null) {
        await scheduler.initialize();
        permissionGranted = await scheduler.permitted();
      }
      enabled = await scheduler.enabled();
    } catch (_) {
      if (mounted) message = AppLocalizations.of(context)?.trainflow_loadError;
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> save(AppLocalizations strings) async {
    if (busy) return;
    setState(() {
      busy = true;
      message = null;
    });
    try {
      if (!await scheduler.apply(enabled, strings)) {
        permissionGranted = false;
        if (mounted) message = strings.reminderDenied;
        return;
      }
      if (scheduler.repository != null) {
        permissionGranted = await scheduler.permitted();
      }
      if (mounted) message = strings.trainflow_saved;
    } catch (_) {
      if (mounted) message = strings.trainflow_saveError;
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final strings = AppLocalizations.of(context)!;
    return PopScope(
      canPop: !busy,
      child: Scaffold(
        appBar: AppBar(title: Text(strings.reminders)),
        body: SafeArea(
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              SwitchListTile(
                title: Text(strings.reminders),
                subtitle: Text(strings.reminderDaily),
                value: enabled,
                onChanged: busy
                    ? null
                    : (value) => setState(() => enabled = value),
              ),
              if (permissionGranted == false &&
                  message != strings.reminderDenied)
                Text(strings.reminderDenied),
              if (busy) const LinearProgressIndicator(),
              FilledButton(
                onPressed: busy ? null : () => save(strings),
                child: Text(strings.reminderSave),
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
