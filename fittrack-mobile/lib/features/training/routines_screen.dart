import '../../core/muscle_icon.dart';
import '../auth/auth_repository.dart';

import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../catalog/exercises.dart';
import 'training_repository.dart';

class RoutinesScreen extends StatefulWidget {
  const RoutinesScreen(this.repository, {required this.onAi, super.key});
  final Future<bool?> Function(BuildContext) onAi;
  final TrainingRepository repository;

  @override
  State<RoutinesScreen> createState() => _RoutinesScreenState();
}

class _RoutinesScreenState extends State<RoutinesScreen> {
  List<Json>? routines;
  Json plan = {};
  final assignments = <String, int?>{};
  bool busy = false, failed = false;

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() {
      busy = true;
      failed = false;
    });
    try {
      final (list, active) = await (
        widget.repository.routines(),
        widget.repository.plan(),
      ).wait;
      if (!mounted) return;
      routines = list;
      acceptPlan(active);
    } catch (_) {
      failed = true;
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  void acceptPlan(Json active) {
    plan = active;
    assignments.clear();
    for (final day in (active['dias'] as List).cast<Json>()) {
      assignments[day['dia'] as String] = day['idRutina'] as int?;
    }
  }

  Future<void> act(Future<void> Function() action) async {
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
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> edit(int? id) async {
    final changed = await Navigator.of(context).push<bool>(
      MaterialPageRoute(builder: (_) => RoutineEditor(widget.repository, id)),
    );
    if (mounted && changed == true) await load();
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final list = routines;
    final weekday = List.generate(
      7,
      (i) => DateFormat.EEEE(s.localeName).format(DateTime(2024, 1, i + 1)),
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(s.routines, style: Theme.of(context).textTheme.headlineMedium),
        Text(s.trainflow_routinesIntro),
        if (busy) const LinearProgressIndicator(),
        if (failed) ...[
          Text(s.trainflow_saveError),
          TextButton(
            onPressed: busy ? null : load,
            child: Text(s.profileRetry),
          ),
        ],
        if (list != null) ...[
          const SizedBox(height: 12),
          FittrackPanel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  s.trainflow_weeklyPlan,
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                for (var i = 0; i < week.length; i++)
                  Padding(
                    padding: const EdgeInsets.only(top: 8),
                    child: DropdownButtonFormField<int>(
                      key: ValueKey((week[i], assignments[week[i]])),
                      decoration: InputDecoration(labelText: weekday[i]),
                      isExpanded: true,
                      initialValue:
                          list.any((r) => r['id'] == assignments[week[i]])
                          ? assignments[week[i]]
                          : 0,
                      items: [
                        DropdownMenuItem(
                          value: 0,
                          child: Text(s.trainflow_rest),
                        ),
                        for (final r in list)
                          DropdownMenuItem(
                            value: r['id'] as int,
                            child: Text(
                              r['nombre'] as String,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                      ],
                      onChanged: busy || plan['diaBloqueado'] == week[i]
                          ? null
                          : (id) => setState(
                              () => assignments[week[i]] = id == 0 ? null : id,
                            ),
                    ),
                  ),
                const SizedBox(height: 12),
                FilledButton(
                  onPressed: busy
                      ? null
                      : () => act(() async {
                          final result = await widget.repository.savePlan(
                            plan['nombre'] as String? ?? s.trainflow_weeklyPlan,
                            assignments,
                          );
                          if (!mounted) return;
                          acceptPlan(result);
                          ScaffoldMessenger.of(this.context).showSnackBar(
                            SnackBar(content: Text(s.trainflow_saved)),
                          );
                        }),
                  child: Text(s.trainflow_savePlan),
                ),
              ],
            ),
          ),
          const SizedBox(height: 16),
          OutlinedButton.icon(
            icon: const Icon(Icons.list),
            label: Text(s.mobileAllRoutines),
            onPressed: busy
                ? null
                : () async {
                    await Navigator.of(context).push<void>(
                      MaterialPageRoute(
                        builder: (_) => _RoutineList(widget.repository, list),
                      ),
                    );
                    if (mounted) await load();
                  },
          ),
          FilledButton(
            onPressed: busy ? null : () => edit(null),
            child: Text(s.trainflow_newRoutine),
          ),
          const SizedBox(height: 12),
          OutlinedButton(
            onPressed: busy
                ? null
                : () async {
                    final changed = await widget.onAi(context);
                    if (mounted && changed == true) await load();
                  },
            child: Text(s.iaTitle),
          ),
          const SizedBox(height: 12),
        ],
      ],
    );
  }
}

String _fold(String value) {
  const accented = 'áéíóúüñ';
  const plain = 'aeiouun';
  return value.toLowerCase().replaceAllMapped(
    RegExp('[áéíóúüñ]'),
    (match) => plain[accented.indexOf(match[0]!)],
  );
}

class _RoutineList extends StatefulWidget {
  const _RoutineList(this.repository, this.initial);
  final TrainingRepository repository;
  final List<Json> initial;
  @override
  State<_RoutineList> createState() => _RoutineListState();
}

class _RoutineListState extends State<_RoutineList> {
  late List<Json> rows = widget.initial;
  String query = '';
  bool failed = false;

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final matches = rows.where(
      (row) => _fold(
        '${row['nombre']} ${row['musculos']} ${row['musculosEjercicios'] ?? ''}',
      ).contains(query),
    );
    return Scaffold(
      appBar: AppBar(title: Text(s.mobileAllRoutines)),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          TextField(
            onChanged: (value) => setState(() => query = _fold(value.trim())),
            decoration: InputDecoration(
              prefixIcon: const Icon(Icons.search),
              labelText: s.mobileRoutineSearch,
            ),
          ),
          if (failed) Text(s.trainflow_loadError),
          if (matches.isEmpty) Text(s.mobileRoutineEmpty),
          for (final row in matches)
            Card(
              child: ListTile(
                leading: MuscleIcon(row['codigoMusculo']),
                title: Text(row['nombre'] as String),
                subtitle: Text(
                  '${row['musculos'] ?? ''} · ${s.flowExerciseCount('${row['cantidad']}')}',
                ),
                trailing: const Icon(Icons.chevron_right),
                onTap: () async {
                  final changed = await Navigator.of(context).push<bool>(
                    MaterialPageRoute(
                      builder: (_) =>
                          RoutineEditor(widget.repository, row['id'] as int),
                    ),
                  );
                  if (changed != true || !mounted) return;
                  try {
                    final updated = await widget.repository.routines();
                    if (mounted)
                      setState(() {
                        rows = updated;
                        failed = false;
                      });
                  } catch (_) {
                    if (mounted) setState(() => failed = true);
                  }
                },
              ),
            ),
        ],
      ),
    );
  }
}

Future<bool> confirm(
  BuildContext context,
  String message, {
  String? action,
}) async {
  final s = AppLocalizations.of(context)!;
  return await showDialog<bool>(
        context: context,
        builder: (context) => AlertDialog(
          content: Text(message),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: Text(s.trainex_cancel),
            ),
            FilledButton(
              onPressed: () => Navigator.pop(context, true),
              child: Text(action ?? s.trainflow_confirm),
            ),
          ],
        ),
      ) ??
      false;
}

class RoutineEditor extends StatefulWidget {
  const RoutineEditor(
    this.repository,
    this.id, {
    this.proposal,
    this.saveProposal,
    super.key,
  });
  final Json? proposal;
  final Future<Json> Function(Json)? saveProposal;
  final TrainingRepository repository;
  final int? id;
  @override
  State<RoutineEditor> createState() => _RoutineEditorState();
}

class _RoutineEditorState extends State<RoutineEditor> {
  final form = GlobalKey<FormState>();
  final name = TextEditingController();
  final description = TextEditingController();
  final groups = <int>{};
  final exercises = <Json>[];
  List<Json>? metadata;
  bool busy = false, failed = false, invalid = false;

  @override
  void initState() {
    super.initState();
    load();
  }

  @override
  void dispose() {
    name.dispose();
    description.dispose();
    super.dispose();
  }

  Future<void> load() async {
    setState(() => failed = false);
    try {
      final id = widget.id;
      final (catalog, routine) = await (
        widget.repository.object('ejercicios/metadata'),
        id == null
            ? Future.value(widget.proposal ?? <String, dynamic>{})
            : widget.repository.object('rutinas/$id'),
      ).wait;
      if (!mounted) return;
      name.text = routine['nombre'] as String? ?? '';
      description.text = routine['descripcion'] as String? ?? '';
      groups.addAll((routine['grupos'] as List? ?? []).cast<int>());
      exercises.addAll(
        (routine['ejercicios'] as List? ?? []).cast<Json>().map(Json.of),
      );
      setState(() => metadata = (catalog['grupos'] as List).cast<Json>());
    } catch (_) {
      if (mounted) setState(() => failed = true);
    }
  }

  Future<void> save() async {
    if (busy) return;
    final valid = form.currentState!.validate();
    setState(
      () => invalid =
          !valid ||
          groups.isEmpty ||
          exercises.isEmpty ||
          exercises.any(
            (e) =>
                e['repsMin'] != null &&
                e['repsMax'] != null &&
                (e['repsMin'] as int) > (e['repsMax'] as int),
          ),
    );
    if (invalid) return;
    setState(() {
      busy = true;
      failed = false;
    });
    try {
      final body = <String, dynamic>{
        'nombre': name.text.trim(),
        'descripcion': description.text.trim(),
        'grupos': groups.toList(),
        'ejercicios': [
          for (final exercise in exercises)
            {
              for (final key in [
                'idEjercicio',
                'series',
                'repsMin',
                'repsMax',
                'descanso',
                'unidad',
                'notas',
              ])
                key: exercise[key],
            },
        ],
      };
      final save = widget.saveProposal;
      if (save == null) {
        await widget.repository.saveRoutine(widget.id, body);
      } else {
        await save(body);
      }
      if (mounted) Navigator.pop(context, true);
    } catch (_) {
      if (mounted) {
        setState(() {
          busy = false;
          failed = true;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final catalog = metadata;
    return Scaffold(
      appBar: AppBar(
        title: Text(
          widget.id == null ? s.trainflow_newRoutine : s.trainex_edit,
        ),
      ),
      body: SafeArea(
        child: Form(
          key: form,
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              if (catalog == null)
                failed
                    ? TextButton(onPressed: load, child: Text(s.profileRetry))
                    : Text(s.loadingToday)
              else ...[
                TextFormField(
                  controller: name,
                  enabled: !busy,
                  maxLength: 150,
                  decoration: InputDecoration(labelText: s.trainex_nombre),
                  validator: (value) =>
                      value!.trim().isEmpty ? s.profileRequired : null,
                ),
                TextFormField(
                  controller: description,
                  enabled: !busy,
                  maxLength: 300,
                  decoration: InputDecoration(labelText: s.trainex_descripcion),
                ),
                Text(s.trainex_group),
                Wrap(
                  spacing: 6,
                  children: [
                    for (final group in catalog)
                      FilterChip(
                        avatar: MuscleIcon(group['codigo'], size: 25),
                        label: Text(group['nombre'] as String),
                        selected: groups.contains(group['id']),
                        onSelected: busy
                            ? null
                            : (value) => setState(() {
                                final id = group['id'] as int;
                                if (value) {
                                  groups.add(id);
                                } else {
                                  groups.remove(id);
                                }
                              }),
                      ),
                  ],
                ),
                for (var i = 0; i < exercises.length; i++)
                  Padding(
                    padding: const EdgeInsets.only(top: 12),
                    child: exerciseCard(exercises[i], i, s),
                  ),
                TextButton(
                  onPressed: busy || exercises.length >= 40
                      ? null
                      : () async {
                          final item = await pickExercise(
                            context,
                            widget.repository,
                          );
                          if (!mounted ||
                              item == null ||
                              exercises.any(
                                (e) => e['idEjercicio'] == item['id'],
                              )) {
                            return;
                          }
                          setState(() {
                            final ids = (item['principales'] as List? ?? [])
                                .whereType<Json>()
                                .map((group) => group['id'])
                                .whereType<int>();
                            groups.addAll(
                              ids.where(
                                (id) =>
                                    catalog.any((group) => group['id'] == id),
                              ),
                            );
                            exercises.add({
                              'idEjercicio': item['id'],
                              'nombre': item['nombre'],
                              'series': 3,
                              'repsMin': null,
                              'repsMax': null,
                              'descanso': 60,
                              'unidad': 'KG',
                              'notas': '',
                            });
                          });
                        },
                  child: Text(s.trainflow_addExercise),
                ),
                if (widget.id != null)
                  OutlinedButton.icon(
                    onPressed: busy ? null : archive,
                    icon: const Icon(Icons.archive_outlined),
                    label: Text(s.mobileArchiveRoutine),
                  ),
                if (invalid) Text(s.profileInvalid),
                if (failed) Text(s.trainflow_saveError),
                if (busy) const LinearProgressIndicator(),
                FilledButton(
                  onPressed: busy ? null : save,
                  child: Text(s.trainSaveRoutine),
                ),
              ],
            ],
          ),
        ),
      ),
    );
  }

  Future<void> archive() async {
    final s = AppLocalizations.of(context)!;
    if (widget.id == null ||
        busy ||
        !await confirm(
          context,
          s.mobileArchivePrompt,
          action: s.trainex_archive,
        ) ||
        !mounted)
      return;
    setState(() => busy = true);
    try {
      await widget.repository.request(
        'rutinas/${widget.id}/archivar',
        method: 'PUT',
      );
      widget.repository.onPlanChanged?.call();
      if (mounted) Navigator.pop(context, true);
    } on ApiFailure catch (error) {
      if (mounted)
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(
              error.status == 409
                  ? s.mobileArchiveConflict
                  : s.trainflow_saveError,
            ),
          ),
        );
    } catch (_) {
      if (mounted) setState(() => failed = true);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Widget exerciseCard(Json exercise, int index, AppLocalizations s) =>
      KeyedSubtree(
        key: ObjectKey(exercise),
        child: FittrackPanel(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text('${s.mobileExerciseLabel} ${index + 1}'),
              Text(
                (s.localeName == 'en'
                        ? exercise['nombreEn'] ?? exercise['nombre']
                        : exercise['nombre'])
                    as String,
              ),
              Wrap(
                children: [
                  IconButton(
                    tooltip: s.trainflow_up,
                    onPressed: busy || index == 0
                        ? null
                        : () => setState(
                            () => exercises.insert(
                              index - 1,
                              exercises.removeAt(index),
                            ),
                          ),
                    icon: const Icon(Icons.arrow_upward),
                  ),
                  IconButton(
                    tooltip: s.trainflow_down,
                    onPressed: busy || index == exercises.length - 1
                        ? null
                        : () => setState(
                            () => exercises.insert(
                              index + 1,
                              exercises.removeAt(index),
                            ),
                          ),
                    icon: const Icon(Icons.arrow_downward),
                  ),
                  IconButton(
                    tooltip: s.trainflow_remove,
                    onPressed: busy
                        ? null
                        : () => setState(() => exercises.removeAt(index)),
                    icon: const Icon(Icons.close),
                  ),
                ],
              ),
              TextFormField(
                initialValue: '${exercise['series']}',
                enabled: !busy,
                keyboardType: TextInputType.number,
                decoration: InputDecoration(labelText: s.trainflow_sets),
                validator: (value) {
                  final n = int.tryParse(value?.trim() ?? '');
                  return n != null && n >= 1 && n <= 50
                      ? null
                      : s.trainInvalidNumber;
                },
                onChanged: (value) =>
                    exercise['series'] = int.tryParse(value.trim()),
              ),
              TextFormField(
                initialValue: _repsLabel(exercise),
                enabled: !busy,
                decoration: InputDecoration(labelText: s.trainflow_reps),
                validator: (value) =>
                    _reps(value ?? '') == null ? s.trainRepsRange : null,
                onChanged: (value) {
                  if (_reps(value) case (final low, final high)) {
                    exercise['repsMin'] = low;
                    exercise['repsMax'] = high;
                  }
                },
              ),
              TextFormField(
                initialValue: ((exercise['descanso'] as num) / 60)
                    .toStringAsFixed(4)
                    .replaceFirst(RegExp(r'\.?0+$'), ''),
                enabled: !busy,
                keyboardType: const TextInputType.numberWithOptions(
                  decimal: true,
                ),
                decoration: InputDecoration(labelText: s.mobileRestMinutes),
                validator: (value) =>
                    _seconds(value ?? '') == null ? s.trainInvalidNumber : null,
                onChanged: (value) {
                  if (_seconds(value) case final seconds?)
                    exercise['descanso'] = seconds;
                },
              ),
              DropdownButtonFormField<String>(
                initialValue: exercise['unidad'] as String,
                decoration: InputDecoration(labelText: s.trainflow_unit),
                items: const [
                  DropdownMenuItem(value: 'KG', child: Text('kg')),
                  DropdownMenuItem(value: 'LB', child: Text('lb')),
                ],
                onChanged: busy ? null : (value) => exercise['unidad'] = value,
              ),
              TextFormField(
                initialValue: exercise['notas'] as String?,
                enabled: !busy,
                maxLength: 1000,
                decoration: InputDecoration(labelText: s.mobileObservations),
                onChanged: (value) => exercise['notas'] = value,
              ),
            ],
          ),
        ),
      );
}

String _repsLabel(Json exercise) {
  final low = exercise['repsMin'];
  final high = exercise['repsMax'];
  if (low == null && high == null) return '';
  if (low == high) return '$low';
  return '${low ?? ''}–${high ?? ''}';
}

(int?, int?)? _reps(String text) {
  final value = text.trim();
  if (value.isEmpty) return (null, null);
  final match = RegExp(r'^(\d{1,2})?\s*[-–]\s*(\d{1,2})?$').firstMatch(value);
  final single = RegExp(r'^\d{1,2}$').hasMatch(value) ? int.parse(value) : null;
  final low = single ?? int.tryParse(match?.group(1) ?? '');
  final high = single ?? int.tryParse(match?.group(2) ?? '');
  if ((low == null && high == null) ||
      (low != null && (low < 1 || low > 50)) ||
      (high != null && (high < 1 || high > 50)) ||
      (low != null && high != null && low > high))
    return null;
  return (low, high);
}

int? _seconds(String text) {
  final value = text.trim().replaceAll(',', '.');
  if (!RegExp(r'^\d+(\.\d{1,4})?$').hasMatch(value)) return null;
  final minutes = double.tryParse(value);
  if (minutes == null || minutes > 60) return null;
  return (minutes * 60).round();
}
