import 'dart:async';

import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../core/muscle_icon.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../home/evolution_screen.dart';
import 'routines_screen.dart';
import '../catalog/exercises.dart';
import 'training_repository.dart';
import 'experience_feedback.dart';

class WorkoutScreen extends StatefulWidget {
  const WorkoutScreen(
    this.repository, {
    required this.onPlan,
    required this.onHome,
    this.resumeSessionId,
    this.athleteName,
    this.now = DateTime.now,
    super.key,
  });
  final TrainingRepository repository;
  final VoidCallback onPlan, onHome;
  final int? resumeSessionId;
  final String? athleteName;
  final DateTime Function() now;
  @override
  State<WorkoutScreen> createState() => _WorkoutScreenState();
}

class _WorkoutScreenState extends State<WorkoutScreen>
    with WidgetsBindingObserver {
  Json? session;
  TrainingToday? today;
  bool busy = false, failed = false;
  int exerciseIndex = 0;
  final exerciseContent = GlobalKey();
  Timer? timer;
  final restChanges = ValueNotifier(0);
  bool reloadOnResume = false;
  bool foreground = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    load();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    timer?.cancel();
    restChanges.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    foreground = state == AppLifecycleState.resumed;
    syncTicker();
    if (!foreground) return;
    updateRest(() {});
    if (busy) {
      reloadOnResume = true;
    } else {
      load();
    }
  }

  void syncTicker() {
    if (!foreground || rest?.deadline == null) {
      timer?.cancel();
      timer = null;
      return;
    }
    timer ??= Timer.periodic(const Duration(milliseconds: 250), (_) {
      final deadline = rest?.deadline;
      if (deadline != null && !deadline.isAfter(widget.now())) {
        widget.repository.rest = null;
        unawaited(HapticFeedback.mediumImpact());
      }
      syncTicker();
      updateRest(() {});
    });
  }

  Future<void> run(Future<void> Function() action) async {
    if (busy) return;
    setState(() {
      busy = true;
      failed = false;
    });
    try {
      await action();
    } catch (_) {
      if (mounted) setState(() => failed = true);
    } finally {
      if (mounted) {
        setState(() => busy = false);
        if (reloadOnResume) {
          reloadOnResume = false;
          load();
        }
      }
    }
  }

  Future<void> load() => run(() async {
    final previousId = session?['id'];
    final requested = widget.resumeSessionId;
    var current = requested == null
        ? await widget.repository.object('sesiones/actual')
        : await widget.repository.summary(requested);
    if (!mounted) return;
    if (current.isEmpty && previousId != null) {
      current = await widget.repository.summary(previousId as int);
      if (!mounted) return;
    }
    if (current.isNotEmpty) {
      if (current['id'] != previousId) {
        exerciseIndex = 0;
      }
      accept(current);
    } else {
      widget.repository.rest = null;
      syncTicker();
      final daily = await ProfileRepository(widget.repository.session).today();
      if (mounted) today = daily;
    }
  });
  Future<void> close(String state, {bool ask = true}) async {
    if ((ask &&
            !await confirm(
              context,
              AppLocalizations.of(context)!.trainflow_confirmClose,
            )) ||
        !mounted) {
      return;
    }
    if (state == 'COMPLETADO' && !allSetsRecorded(session!)) return;
    await run(() async {
      final result = await widget.repository.object(
        'sesiones/${session!['id']}/cierre',
        method: 'PUT',
        body: {'estado': state},
      );
      if (!mounted) return;
      accept(result);
      if (state == 'COMPLETADO')
        unawaited(celebrateRecords(result['id'] as int));
    });
  }

  Future<void> celebrateRecords(int sessionId) async {
    try {
      final records = await widget.repository.personalRecords();
      if (!mounted) return;
      final exercises = records
          .where(
            (record) =>
                record['sesion'] == sessionId && record['anterior'] != null,
          )
          .map((record) => record['nombre'] as String)
          .toSet();
      if (exercises.isEmpty) return;
      final s = AppLocalizations.of(context)!;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('${s.recordsCelebrate} ${exercises.join(', ')}'),
        ),
      );
    } catch (_) {
      // Session completion is independent of the records lookup.
    }
  }

  bool allSetsRecorded(Json current) {
    final exercises = (current['ejercicios'] as List).cast<Json>();
    return exercises.isNotEmpty && exercises.every(exerciseComplete);
  }

  bool exerciseComplete(Json exercise) {
    final records = (exercise['registros'] as List).cast<Json>();
    return records.length == exercise['series'] && records.every(setComplete);
  }

  bool setComplete(Json record) {
    final segments = (record['segmentos'] as List? ?? []).cast<Json>();
    return [
      record,
      ...segments,
    ].every((item) => item['carga'] != null && item['repeticiones'] != null);
  }

  int nextExercise(List<Json> exercises, int current) {
    for (var offset = 1; offset < exercises.length; offset++) {
      final index = (current + offset) % exercises.length;
      if (!exerciseComplete(exercises[index])) return index;
    }
    return current;
  }

  void revealExercise() {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final target = exerciseContent.currentContext;
      if (target != null && mounted) {
        unawaited(Scrollable.ensureVisible(target));
      }
    });
  }

  void accept(Json result) {
    final previous = session;
    if (previous != null &&
        previous['id'] == result['id'] &&
        ['EN_PROGRESO', 'PENDIENTE_COMPLETAR'].contains(result['estado'])) {
      final priorExercises = (previous['ejercicios'] as List? ?? [])
          .cast<Json>();
      for (final item in (result['ejercicios'] as List? ?? []).cast<Json>()) {
        final match = priorExercises
            .where(
              (e) =>
                  e['id'] == item['id'] && e['realizado'] == item['realizado'],
            )
            .firstOrNull;
        final records = match?['registrosAnteriores'];
        if (records != null) item['registrosAnteriores'] ??= records;
      }
    }
    session = result;
    if (result['estado'] != 'EN_PROGRESO' ||
        widget.repository.rest?.session != result['id']) {
      widget.repository.rest = null;
    }
    syncTicker();
  }

  ({int session, int seconds, DateTime? deadline, Duration paused})? get rest {
    final value = widget.repository.rest;
    return value?.session == session?['id'] ? value : null;
  }

  void startRest(int sessionId, int seconds) {
    final programmed = seconds < 180 ? 180 : seconds;
    widget.repository.rest = seconds < 0
        ? null
        : (
            session: sessionId,
            seconds: programmed,
            deadline: widget.now().add(Duration(seconds: programmed)),
            paused: Duration.zero,
          );
    syncTicker();
  }

  void adjustRest(int change) {
    final current = rest;
    if (current == null) return;
    final seconds = current.seconds + change;
    if (seconds < 180) return;
    final delta = Duration(seconds: change);
    final now = widget.now();
    final remaining =
        (current.deadline?.difference(now) ?? current.paused) + delta;
    updateRest(() {
      widget.repository.rest = remaining <= Duration.zero
          ? null
          : (
              session: current.session,
              seconds: seconds,
              deadline: current.deadline == null ? null : now.add(remaining),
              paused: current.deadline == null ? remaining : Duration.zero,
            );
      syncTicker();
    });
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final current = session;
    final daily = today;
    final state = current?['estado'];
    final exercises = (current?['ejercicios'] as List? ?? []).cast<Json>();
    final exercise = exercises.isEmpty
        ? null
        : exercises[exerciseIndex.clamp(0, exercises.length - 1)];
    final active = state == 'EN_PROGRESO' || state == 'PENDIENTE_COMPLETAR';
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(s.workoutTab, style: Theme.of(context).textTheme.headlineMedium),
        const SizedBox(height: 12),
        if (busy) const LinearProgressIndicator(),
        if (failed) ...[
          Text(
            current == null && daily == null
                ? s.trainflow_loadError
                : s.trainflow_saveError,
          ),

          TextButton(
            onPressed: busy ? null : load,
            child: Text(s.profileRetry),
          ),
        ],
        if (current == null && daily != null)
          FittrackPanel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(s.today, style: Theme.of(context).textTheme.titleLarge),
                Text(switch (daily.state) {
                  'COMPLETADO' => s.trainRoutineComplete,
                  'RUTINA' => s.today_RUTINA,
                  'DESCANSO' => s.today_DESCANSO,
                  _ => s.today_SIN_PLAN,
                }),
                if (daily.name case final name?) Text(name),
                for (final name in daily.exercises(s.localeName))
                  Text('• $name'),
                if (daily.state == 'COMPLETADO' &&
                    daily.muscleGroups.isNotEmpty)
                  Wrap(
                    spacing: 8,
                    children: [
                      for (final group in daily.muscleGroups)
                        Chip(
                          avatar: MuscleIcon(group['codigo']),
                          label: Text(group['nombre'] as String),
                        ),
                    ],
                  ),
                if (daily.state != 'COMPLETADO')
                  FilledButton(
                    onPressed: busy
                        ? null
                        : daily.state == 'RUTINA'
                        ? () => run(() async {
                            final result = await widget.repository.start(
                              s.localeName,
                            );
                            if (mounted) accept(result);
                          })
                        : widget.onPlan,
                    child: Text(
                      daily.state == 'RUTINA'
                          ? s.flowStart
                          : s.flowPlanTraining,
                    ),
                  ),
              ],
            ),
          ),
        if (current != null) ...[
          FittrackPanel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  current['nombre'] as String,
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                if (state == 'PENDIENTE_COMPLETAR')
                  Text(s.trainfinal_dataPending),
              ],
            ),
          ),
          const SizedBox(height: 12),
          if (active && exercise != null) ...[
            Wrap(
              spacing: 6,
              children: [
                for (var i = 0; i < exercises.length; i++)
                  ChoiceChip(
                    avatar: exerciseComplete(exercises[i])
                        ? const Icon(Icons.check, color: Colors.white)
                        : null,
                    showCheckmark: false,
                    backgroundColor: exerciseComplete(exercises[i])
                        ? Colors.green.shade800
                        : null,
                    selectedColor: exerciseComplete(exercises[i])
                        ? Colors.green.shade800
                        : Theme.of(context).colorScheme.primary,
                    labelStyle:
                        i == exerciseIndex || exerciseComplete(exercises[i])
                        ? TextStyle(
                            color: exerciseComplete(exercises[i])
                                ? Colors.white
                                : Theme.of(context).colorScheme.onPrimary,
                          )
                        : null,
                    label: Text(exercises[i]['nombre'] as String),
                    selected: i == exerciseIndex,
                    onSelected: busy
                        ? null
                        : (_) => setState(() => exerciseIndex = i),
                  ),
              ],
            ),
            const SizedBox(height: 8),
            FittrackPanel(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text(
                    exercise['nombre'] as String,
                    key: exerciseContent,
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  if (exercise['repsMin'] != null ||
                      exercise['repsMax'] != null)
                    Text(
                      '${exercise['repsMin'] ?? '—'}–${exercise['repsMax'] ?? '—'} ${s.trainflow_reps}',
                    ),
                  Text('${s.trainflow_restSeconds}: ${exercise['descanso']}'),
                  if (exercise['registrosAnteriores'] case final List previous)
                    ExpansionTile(
                      key: ValueKey((exercise['id'], exercise['realizado'])),
                      tilePadding: EdgeInsets.zero,
                      initiallyExpanded: true,
                      title: Text(s.previousWorkout),
                      expandedCrossAxisAlignment: CrossAxisAlignment.start,
                      expandedAlignment: AlignmentDirectional.centerStart,
                      children: [
                        if (previous.isEmpty) Text(s.noPreviousWorkout),
                        for (final record in previous.cast<Json>())
                          Text(
                            '${s.trainSetNumber(record['numero'])} · ${setDetails(record, s, lowercaseUnit: true)}',
                          ),
                      ],
                    ),
                  TextButton(
                    onPressed: busy
                        ? null
                        : () async {
                            final replacement = await pickExercise(
                              context,
                              widget.repository,
                            );
                            if (!mounted || replacement == null) return;
                            await run(() async {
                              final result = await widget.repository.object(
                                'sesiones/${current['id']}/ejercicios/${exercise['id']}/sustitucion',
                                method: 'PUT',
                                body: {'idEjercicio': replacement['id']},
                              );
                              if (mounted) accept(result);
                            });
                          },
                    child: Text(s.trainflow_substitute),
                  ),
                  for (
                    var number = 1;
                    number <= (exercise['series'] as int);
                    number++
                  )
                    setTile(current, exercise, number, s),
                  TextButton(
                    onPressed: busy
                        ? null
                        : () => run(() async {
                            final result = await widget.repository.object(
                              'sesiones/${current['id']}/ejercicios/${exercise['id']}/series',
                              method: 'POST',
                            );
                            if (mounted) accept(result);
                          }),
                    child: Text(s.trainround_addSet),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 12),
            Wrap(
              spacing: 8,
              children: [
                FilledButton(
                  onPressed: busy || !allSetsRecorded(current)
                      ? null
                      : () => close('COMPLETADO'),
                  child: Text(s.trainSaveRoutine),
                ),
                if (state != 'PENDIENTE_COMPLETAR')
                  OutlinedButton(
                    onPressed: busy ? null : () => close('PENDIENTE_COMPLETAR'),
                    child: Text(s.trainround_defer),
                  ),
                TextButton(
                  onPressed: busy ? null : () => close('CANCELADO'),
                  child: Text(s.trainflow_cancelWorkout),
                ),
              ],
            ),
          ] else ...[
            FittrackPanel(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    state == 'COMPLETADO'
                        ? s.trainRoutineComplete
                        : s.trainfinal_summaryTitle,
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  Text(
                    state == 'CANCELADO'
                        ? s.trainflow_cancelWorkout
                        : s.trainflow_done,
                  ),
                  if (current['duracion'] case final num seconds)
                    Text(
                      '${s.trainflow_elapsed}: ${Duration(seconds: seconds.toInt()).toString().split('.').first}',
                    ),
                  if (current['resumen'] case final Json summary) ...[
                    if (summary['grupos'] case final List groups)
                      Wrap(
                        spacing: 8,
                        children: [
                          for (final group in groups.cast<Json>())
                            Chip(
                              avatar: MuscleIcon(group['codigo']),
                              label: Text(group['nombre'] as String),
                            ),
                        ],
                      ),
                    Text(
                      '${s.trainflow_sets}: ${summary['series']} / ${summary['seriesObjetivo']}',
                    ),
                    Text('${s.trainflow_exercises}: ${summary['ejercicios']}'),
                  ],
                  for (final e in exercises) ...[
                    const SizedBox(height: 12),
                    Text(e['nombre'] as String),
                    Text(
                      '${(e['registros'] as List).length} / ${e['series']} ${s.trainflow_sets}',
                    ),
                    for (final record
                        in (e['registros'] as List).cast<Json>()) ...[
                      Text(
                        '${s.trainSetNumber(record['numero'])} · ${setDetails(record, s)}',
                      ),
                      for (final drop
                          in (record['segmentos'] as List? ?? []).cast<Json>())
                        Text('• ${setDetails(drop, s)}'),
                    ],
                  ],
                  TextButton(
                    onPressed: widget.onHome,
                    child: Text(s.trainfinal_goHome),
                  ),
                  if (current['evaluacionIaDisponible'] == true)
                    ExperienceFeedback(
                      widget.repository,
                      current['id'] as int,
                      key: ValueKey(current['id']),
                    ),
                  if (state == 'COMPLETADO' &&
                      widget.repository.session.user != null)
                    TextButton(
                      onPressed: () => Navigator.of(context).push<void>(
                        MaterialPageRoute(
                          builder: (_) => EvolutionScreen(
                            widget.repository.session,
                            sessionId: current['id'] as int,
                          ),
                        ),
                      ),
                      child: Text(s.albumTrainingMemory),
                    ),
                ],
              ),
            ),
          ],
        ],
      ],
    );
  }

  Widget setTile(Json current, Json exercise, int number, AppLocalizations s) {
    final records = (exercise['registros'] as List).cast<Json>();
    final record = records.where((r) => r['numero'] == number).firstOrNull;
    final path =
        'sesiones/${current['id']}/ejercicios/${exercise['id']}/series/$number';
    return ListTile(
      contentPadding: EdgeInsets.zero,
      leading: Icon(
        record == null ? Icons.circle_outlined : Icons.check_circle_outline,
      ),
      title: Text(s.trainSetNumber(number)),
      subtitle: Text(
        record == null ? s.trainflow_pending : setDetails(record, s),
      ),
      trailing: (exercise['series'] as int) > 1
          ? IconButton(
              tooltip: s.trainRemoveSet,
              icon: const Icon(Icons.remove_circle_outline),
              onPressed: busy
                  ? null
                  : () async {
                      if (record != null &&
                          !await confirm(context, s.trainConfirmRemoveSet)) {
                        return;
                      }
                      if (!mounted) return;
                      await run(() async {
                        final result = await widget.repository.object(
                          path,
                          method: 'DELETE',
                        );
                        if (mounted) accept(result);
                      });
                    },
            )
          : const Icon(Icons.edit_outlined),
      onTap: busy
          ? null
          : () async {
              final result = await showDialog<Json>(
                context: context,
                builder: (_) => SetEditor(record, exercise['unidad'] as String),
              );
              if (!mounted || result == null) return;
              final wasComplete = allSetsRecorded(current);
              var celebrate = false;
              var advanced = false;
              await run(() async {
                final updated = await widget.repository.object(
                  path,
                  method: 'PUT',
                  body: result,
                );
                if (!mounted) return;
                accept(updated);
                celebrate = !wasComplete && allSetsRecorded(updated);
                final exercises = (updated['ejercicios'] as List).cast<Json>();
                if (record == null &&
                    !exerciseComplete(exercise) &&
                    exerciseIndex < exercises.length &&
                    exerciseComplete(exercises[exerciseIndex])) {
                  final next = nextExercise(exercises, exerciseIndex);
                  advanced = next != exerciseIndex;
                  exerciseIndex = next;
                }
                if (celebrate ||
                    (record == null && updated['estado'] == 'EN_PROGRESO')) {
                  startRest(
                    current['id'] as int,
                    celebrate ? -1 : (exercise['descanso'] as int? ?? 0),
                  );
                }
              });
              if (!mounted) return;
              if (celebrate) {
                await showCelebration(s);
              } else if (record == null && rest != null) {
                await showRestDialog(s, exercise['nombre'] as String);
              }
              if (advanced && mounted) revealExercise();
            },
    );
  }

  void updateRest(VoidCallback action) {
    setState(action);
    restChanges.value++;
  }

  Future<void> showRestDialog(
    AppLocalizations s,
    String currentExercise,
  ) async {
    if (rest == null) return;
    final exercises = (session?['ejercicios'] as List? ?? []).cast<Json>();
    final next = [
      for (var offset = 0; offset < exercises.length; offset++)
        for (final exercise in [
          exercises[(exerciseIndex + offset) % exercises.length],
        ])
          for (var number = 1; number <= (exercise['series'] as int); number++)
            if (!(exercise['registros'] as List).cast<Json>().any(
              (record) => record['numero'] == number && setComplete(record),
            ))
              (exercise['nombre'] as String, number),
    ].firstOrNull;
    await showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (dialog) => ValueListenableBuilder<int>(
        valueListenable: restChanges,
        builder: (context, _, _) {
          final countdown = rest;
          final timeLeft =
              countdown?.deadline?.difference(widget.now()) ??
              countdown?.paused ??
              Duration.zero;
          final remaining = timeLeft.isNegative
              ? 0
              : (timeLeft.inMilliseconds / 1000).ceil();
          return AlertDialog(
            scrollable: true,
            title: Text(s.trainRestAfterSet),
            content: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(currentExercise),
                if (next != null)
                  Text(
                    '${s.trainRestNext}: ${next.$1} · ${s.trainSetNumber(next.$2)}',
                  ),
                const SizedBox(height: 16),
                if (countdown == null || remaining == 0) ...[
                  Text(s.trainRestDone),
                  FilledButton(
                    onPressed: () => Navigator.pop(dialog),
                    child: Text(s.skipRest),
                  ),
                ] else ...[
                  CircularProgressIndicator(
                    value: (remaining / countdown.seconds).clamp(0.0, 1.0),
                  ),
                  Text(
                    '${s.trainRestTimer} · ${remaining ~/ 60}:${(remaining % 60).toString().padLeft(2, '0')}',
                  ),
                  Wrap(
                    spacing: 8,
                    children: [
                      TextButton(
                        onPressed: () => adjustRest(60),
                        child: const Text('+1 min'),
                      ),
                      TextButton(
                        onPressed: countdown.seconds < 240
                            ? null
                            : () => adjustRest(-60),
                        child: const Text('−1 min'),
                      ),
                      OutlinedButton(
                        onPressed: () => updateRest(() {
                          final now = widget.now();
                          final deadline = countdown.deadline;
                          final paused =
                              deadline?.difference(now) ?? countdown.paused;
                          widget.repository.rest = (
                            session: countdown.session,
                            seconds: countdown.seconds,
                            deadline: deadline == null ? now.add(paused) : null,
                            paused: paused,
                          );
                          syncTicker();
                        }),
                        child: Text(
                          countdown.deadline == null
                              ? s.resumeRest
                              : s.pauseRest,
                        ),
                      ),
                      OutlinedButton(
                        onPressed: () => updateRest(
                          () => startRest(countdown.session, countdown.seconds),
                        ),
                        child: Text(s.restartRest),
                      ),
                      TextButton(
                        onPressed: () => Navigator.pop(dialog),
                        child: Text(s.skipRest),
                      ),
                    ],
                  ),
                ],
              ],
            ),
          );
        },
      ),
    );
    if (mounted) updateRest(() => startRest(0, -1));
  }

  Future<void> showCelebration(AppLocalizations s) async {
    final name = widget.athleteName?.trim() ?? '';
    var sending = false;
    var saveFailed = false;
    await showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) => StatefulBuilder(
        builder: (context, refresh) => PopScope(
          canPop: !sending,
          child: AlertDialog(
            icon: const Icon(Icons.celebration_outlined),
            title: Row(
              children: [
                Expanded(
                  child: Text(
                    name.isEmpty
                        ? s.trainRoutineComplete
                        : s.trainCelebrateName(name),
                  ),
                ),
                IconButton(
                  tooltip: MaterialLocalizations.of(dialogContext)
                      .closeButtonTooltip,
                  onPressed: sending
                      ? null
                      : () => Navigator.pop(dialogContext),
                  icon: const Icon(Icons.close),
                ),
              ],
            ),
            content: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(s.trainCelebrateMessage),
                if (sending) const LinearProgressIndicator(),
                if (saveFailed) Text(s.trainflow_saveError),
              ],
            ),
            actions: [
              TextButton(
                onPressed: sending ? null : () => Navigator.pop(dialogContext),
                child: Text(s.trainKeepEditing),
              ),
              FilledButton(
                onPressed: sending
                    ? null
                    : () async {
                        refresh(() {
                          sending = true;
                          saveFailed = false;
                        });
                        await close('COMPLETADO', ask: false);
                        if (!dialogContext.mounted) return;
                        refresh(() {
                          sending = false;
                          saveFailed = session?['estado'] != 'COMPLETADO';
                        });
                        if (!saveFailed) Navigator.pop(dialogContext);
                      },
                child: Text(s.trainSaveRoutine),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

String setDetails(
  Json record,
  AppLocalizations s, {
  bool lowercaseUnit = false,
}) => [
  if (record['repeticiones'] != null)
    '${record['repeticiones']} ${s.trainflow_reps}',
  if (record['carga'] != null)
    '${record['carga']} ${lowercaseUnit ? record['unidad'].toString().toLowerCase() : record['unidad']}',
  if (record['rir'] != null) 'RIR: ${record['rir']}',
  if (record['duracion'] != null) '${record['duracion']} s',
].join(' · ');

class SetEditor extends StatefulWidget {
  const SetEditor(this.initial, this.unit, {super.key});
  final Json? initial;
  final String unit;
  @override
  State<SetEditor> createState() => _SetEditorState();
}

class _SetEditorState extends State<SetEditor> {
  late final values = <Json>[
    {...?widget.initial, 'unidad': widget.initial?['unidad'] ?? widget.unit},
    for (final drop
        in (widget.initial?['segmentos'] as List? ?? []).cast<Json>())
      {...drop, 'unidad': drop['unidad'] ?? widget.unit},
  ];
  final form = GlobalKey<FormState>();

  void submit() {
    if (!form.currentState!.validate()) return;
    final payload = values
        .map(
          (item) => <String, dynamic>{
            for (final key in [
              'repeticiones',
              'carga',
              'unidad',
              'duracion',
              'notas',
              if (identical(item, values.first)) 'rir',
            ])
              key: key == 'unidad' && item['carga'] == null ? null : item[key],
          },
        )
        .toList();
    Navigator.pop(context, {
      ...payload.first,
      'segmentos': payload.skip(1).toList(),
    });
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return AlertDialog(
      title: Text(
        widget.initial == null ? s.trainflow_completeSet : s.trainround_editSet,
      ),
      scrollable: true,
      content: Form(
        key: form,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            for (var i = 0; i < values.length; i++)
              KeyedSubtree(
                key: ObjectKey(values[i]),
                child: Column(
                  children: [
                    if (i > 0)
                      ListTile(
                        title: Text('${s.trainround_addDrop} $i'),
                        trailing: IconButton(
                          tooltip: s.trainflow_remove,
                          onPressed: () => setState(() => values.removeAt(i)),
                          icon: const Icon(Icons.close),
                        ),
                      ),
                    for (final (key, label, max) in [
                      ('repeticiones', s.trainflow_reps, 50),
                      ('carga', s.trainflow_weight, 999999.99),
                      if (i == 0) ('rir', 'RIR', 10),
                      ('duracion', s.trainflow_durationSeconds, 86400),
                    ])
                      TextFormField(
                        initialValue: values[i][key]?.toString(),
                        keyboardType: TextInputType.numberWithOptions(
                          decimal: key == 'carga',
                        ),
                        decoration: InputDecoration(labelText: label),
                        validator: (text) {
                          final input = text!.trim();
                          if (input.isEmpty) {
                            return key == 'carga' || key == 'repeticiones'
                                ? s.trainflow_invalidSet
                                : null;
                          }
                          final pattern = key == 'carga'
                              ? RegExp(r'^\d+(?:[.,]\d{1,2})?$')
                              : RegExp(r'^\d+$');
                          final parsed = key == 'carga'
                              ? double.tryParse(input.replaceAll(',', '.'))
                              : int.tryParse(input);
                          final min = key == 'carga' || key == 'rir' ? 0 : 1;
                          if (pattern.hasMatch(input) &&
                              parsed != null &&
                              parsed >= min &&
                              parsed <= max) {
                            return null;
                          }
                          return key == 'repeticiones'
                              ? s.trainRepsRange
                              : s.trainInvalidNumber;
                        },
                        onChanged: (text) => values[i][key] = key == 'carga'
                            ? double.tryParse(text.trim().replaceAll(',', '.'))
                            : int.tryParse(text.trim()),
                      ),
                    DropdownButtonFormField<String>(
                      initialValue: values[i]['unidad'] as String,
                      decoration: InputDecoration(labelText: s.trainflow_unit),
                      items: const [
                        DropdownMenuItem(value: 'KG', child: Text('kg')),
                        DropdownMenuItem(value: 'LB', child: Text('lb')),
                      ],
                      onChanged: (value) => values[i]['unidad'] = value,
                    ),
                    TextFormField(
                      initialValue: values[i]['notas'] as String?,
                      maxLength: 300,
                      decoration: InputDecoration(labelText: s.trainflow_notes),
                      onChanged: (value) => values[i]['notas'] = value,
                    ),
                  ],
                ),
              ),
            TextButton(
              onPressed: values.length >= 64
                  ? null
                  : () => setState(() => values.add({'unidad': widget.unit})),
              child: Text(s.trainround_addDrop),
            ),
          ],
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: Text(s.trainex_cancel),
        ),
        FilledButton(
          onPressed: submit,
          child: Text(
            widget.initial == null
                ? s.trainflow_completeSet
                : s.trainround_saveChanges,
          ),
        ),
      ],
    );
  }
}
