import 'dart:async';

import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import 'routines_screen.dart';
import '../catalog/exercises.dart';
import 'training_repository.dart';

class WorkoutScreen extends StatefulWidget {
  const WorkoutScreen(
    this.repository, {
    required this.onPlan,
    required this.onHome,
    this.resumeSessionId,
    super.key,
  });
  final TrainingRepository repository;
  final VoidCallback onPlan, onHome;
  final int? resumeSessionId;
  @override
  State<WorkoutScreen> createState() => _WorkoutScreenState();
}

class _WorkoutScreenState extends State<WorkoutScreen>
    with WidgetsBindingObserver {
  Json? session;
  TrainingToday? today;
  bool busy = false, failed = false;
  int exerciseIndex = 0;
  DateTime? restUntil;
  Timer? timer;
  bool reloadOnResume = false;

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
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state != AppLifecycleState.resumed) return;
    if (busy) {
      reloadOnResume = true;
    } else {
      load();
    }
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
        timer?.cancel();
        restUntil = null;
      }
      session = current;
    } else {
      final daily = await ProfileRepository(widget.repository.session).today();
      if (mounted) today = daily;
    }
  });
  Future<void> close(String state) async {
    if (!await confirm(
          context,
          AppLocalizations.of(context)!.trainflow_confirmClose,
        ) ||
        !mounted) {
      return;
    }
    await run(() async {
      final result = await widget.repository.object(
        'sesiones/${session!['id']}/cierre',
        method: 'PUT',
        body: {'estado': state},
      );
      if (!mounted) return;
      session = result;
      timer?.cancel();
      restUntil = null;
    });
  }

  void startRest(int seconds) {
    timer?.cancel();
    restUntil = DateTime.now().add(Duration(seconds: seconds));
    if (seconds == 0) return;
    timer = Timer.periodic(const Duration(seconds: 1), (timer) {
      if (!mounted) {
        timer.cancel();
        return;
      }
      setState(() {
        if (!DateTime.now().isBefore(restUntil!)) {
          restUntil = null;
          timer.cancel();
        }
      });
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
    final remaining = restUntil?.difference(DateTime.now()).inSeconds ?? 0;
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
                  'RUTINA' => s.today_RUTINA,
                  'DESCANSO' => s.today_DESCANSO,
                  _ => s.today_SIN_PLAN,
                }),
                if (daily.name case final name?) Text(name),
                for (final name in daily.exercises(s.localeName))
                  Text('• $name'),
                FilledButton(
                  onPressed: busy
                      ? null
                      : daily.state == 'RUTINA'
                      ? () => run(() async {
                          final result = await widget.repository.start(
                            s.localeName,
                          );
                          if (mounted) session = result;
                        })
                      : widget.onPlan,
                  child: Text(
                    daily.state == 'RUTINA' ? s.flowStart : s.flowPlanTraining,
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
                if (restUntil != null && remaining >= 0)
                  Text('${s.trainRestTimer} · ${remaining + 1} s'),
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
                    style: Theme.of(context).textTheme.titleLarge,
                  ),
                  if (exercise['repsMin'] != null ||
                      exercise['repsMax'] != null)
                    Text(
                      '${exercise['repsMin'] ?? '—'}–${exercise['repsMax'] ?? '—'} ${s.trainflow_reps}',
                    ),
                  Text('${s.trainflow_restSeconds}: ${exercise['descanso']}'),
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
                              if (mounted) session = result;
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
                            if (mounted) session = result;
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
                  onPressed:
                      busy ||
                          !exercises.any(
                            (e) => (e['registros'] as List).isNotEmpty,
                          )
                      ? null
                      : () => close('COMPLETADO'),
                  child: Text(s.trainflow_finish),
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
                    s.trainfinal_summaryTitle,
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
                    Text(
                      '${s.trainflow_sets}: ${summary['series']} / ${summary['seriesObjetivo']}',
                    ),
                    Text('${s.trainflow_exercises}: ${summary['ejercicios']}'),
                  ],
                  for (final e in exercises) ...[
                    const SizedBox(height: 12),
                    Text(e['nombre'] as String),
                    for (final record in (e['registros'] as List).cast<Json>())
                      Text(
                        '${s.trainSetNumber(record['numero'])} · ${setDetails(record, s)}',
                      ),
                  ],
                  TextButton(
                    onPressed: widget.onHome,
                    child: Text(s.trainfinal_goHome),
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
    return ListTile(
      contentPadding: EdgeInsets.zero,
      leading: Icon(
        record == null ? Icons.circle_outlined : Icons.check_circle_outline,
      ),
      title: Text(s.trainSetNumber(number)),
      subtitle: Text(
        record == null ? s.trainflow_pending : setDetails(record, s),
      ),
      trailing: const Icon(Icons.edit_outlined),
      onTap: busy
          ? null
          : () async {
              final result = await showDialog<Json>(
                context: context,
                builder: (_) => SetEditor(record, exercise['unidad'] as String),
              );
              if (!mounted || result == null) return;
              await run(() async {
                final updated = await widget.repository.object(
                  'sesiones/${current['id']}/ejercicios/${exercise['id']}/series/$number',
                  method: 'PUT',
                  body: result,
                );
                if (!mounted) return;
                session = updated;
                startRest(exercise['descanso'] as int);
              });
            },
    );
  }
}

String setDetails(Json record, AppLocalizations s) => [
  if (record['repeticiones'] != null)
    '${record['repeticiones']} ${s.trainflow_reps}',
  if (record['carga'] != null) '${record['carga']} ${record['unidad']}',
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
  bool invalid = false;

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
            ])
              key: key == 'unidad' && item['carga'] == null ? null : item[key],
          },
        )
        .toList();
    if (payload.any(
      (v) =>
          v['repeticiones'] == null &&
          v['duracion'] == null &&
          ((v['carga'] as num?) ?? 0) <= 0,
    )) {
      setState(() => invalid = true);
      return;
    }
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
                      ('repeticiones', s.trainflow_reps, 1000),
                      ('carga', s.trainflow_weight, 999999.99),
                      ('duracion', s.trainflow_durationSeconds, 86400),
                    ])
                      TextFormField(
                        initialValue: values[i][key]?.toString(),
                        keyboardType: const TextInputType.numberWithOptions(
                          decimal: true,
                        ),
                        decoration: InputDecoration(labelText: label),
                        validator: (text) {
                          if (text!.trim().isEmpty) return null;
                          final parsed = key == 'carga'
                              ? double.tryParse(
                                  text.trim().replaceAll(',', '.'),
                                )
                              : int.tryParse(text.trim());
                          return parsed == null ||
                                  !parsed.isFinite ||
                                  parsed < (key == 'carga' ? 0 : 1) ||
                                  parsed > max ||
                                  (key == 'carga' &&
                                      (parsed * 100 - (parsed * 100).round())
                                              .abs() >
                                          0.000001)
                              ? s.profileRequired
                              : null;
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
            if (invalid) Text(s.trainflow_invalidSet),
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
