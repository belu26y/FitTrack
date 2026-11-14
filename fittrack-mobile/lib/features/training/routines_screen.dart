import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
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
                      onChanged: busy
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
          if (list.isEmpty) Text(s.trainflow_noRoutines),
          for (final r in list)
            Card(
              child: ListTile(
                title: Text(r['nombre'] as String),
                subtitle: Text(
                  [
                    r['descripcion'],
                    r['musculos'],
                    r['dias'],
                  ].whereType<String>().where((v) => v.isNotEmpty).join(' · '),
                ),
                onTap: busy ? null : () => edit(r['id'] as int),
                trailing: IconButton(
                  tooltip: s.trainex_archive,
                  icon: const Icon(Icons.archive_outlined),
                  onPressed: busy
                      ? null
                      : () async {
                          if (!await confirm(
                                context,
                                s.trainflow_archiveWarning,
                              ) ||
                              !mounted) {
                            return;
                          }
                          await act(() async {
                            await widget.repository.request(
                              'rutinas/${r['id']}',
                              method: 'DELETE',
                            );
                            if (mounted) await load();
                          });
                        },
                ),
              ),
            ),
        ],
      ],
    );
  }
}

Future<bool> confirm(BuildContext context, String message) async {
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
              child: Text(s.trainflow_confirm),
            ),
          ],
        ),
      ) ??
      false;
}

Future<Json?> pickExercise(
  BuildContext context,
  TrainingRepository repository,
) {
  final s = AppLocalizations.of(context)!;
  return showDialog<Json>(
    context: context,
    builder: (_) => _Catalog(repository, s.localeName),
  );
}

class _Catalog extends StatefulWidget {
  const _Catalog(this.repository, this.language);
  final TrainingRepository repository;
  final String language;
  @override
  State<_Catalog> createState() => _CatalogState();
}

class _CatalogState extends State<_Catalog> {
  late Future<Json> page;
  int index = 0;
  String filter = '';

  @override
  void initState() {
    super.initState();
    page = load();
  }

  Future<Json> load() => widget.repository.object(
    'ejercicios',
    query: {
      'idioma': widget.language,
      'pagina': '$index',
      'tamano': '8',
      if (filter.isNotEmpty) 'texto': filter,
    },
  );

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return AlertDialog(
      title: Text(s.trainflow_chooseExercises),
      content: SizedBox(
        width: 420,
        height: 420,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              decoration: InputDecoration(
                labelText: s.trainex_search,
                prefixIcon: const Icon(Icons.search),
              ),
              onSubmitted: (value) => setState(() {
                filter = value.trim();
                index = 0;
                page = load();
              }),
            ),
            Flexible(
              child: FutureBuilder<Json>(
                future: page,
                builder: (context, snapshot) {
                  if (snapshot.hasError) {
                    return TextButton(
                      onPressed: () => setState(() => page = load()),
                      child: Text(s.profileRetry),
                    );
                  }
                  if (snapshot.connectionState != ConnectionState.done) {
                    return Text(s.loadingToday);
                  }
                  final result = snapshot.data!;
                  final items = (result['contenido'] as List).cast<Json>();
                  return ListView(
                    shrinkWrap: true,
                    children: [
                      if (items.isEmpty) Text(s.trainex_empty),
                      for (final item in items)
                        ListTile(
                          title: Text(item['nombre'] as String),
                          onTap: () => Navigator.pop(context, item),
                        ),
                      Row(
                        mainAxisAlignment: MainAxisAlignment.spaceBetween,
                        children: [
                          IconButton(
                            tooltip: s.trainex_previous,
                            onPressed: index == 0
                                ? null
                                : () => setState(() {
                                    index--;
                                    page = load();
                                  }),
                            icon: const Icon(Icons.chevron_left),
                          ),
                          IconButton(
                            tooltip: s.trainex_next,
                            onPressed:
                                (index + 1) * 8 >= (result['total'] as int)
                                ? null
                                : () => setState(() {
                                    index++;
                                    page = load();
                                  }),
                            icon: const Icon(Icons.chevron_right),
                          ),
                        ],
                      ),
                    ],
                  );
                },
              ),
            ),
          ],
        ),
      ),
    );
  }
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
                (e['repsMin'] == null) != (e['repsMax'] == null) ||
                (e['repsMin'] != null &&
                    (e['repsMin'] as int) > (e['repsMax'] as int)),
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
                          setState(
                            () => exercises.add({
                              'idEjercicio': item['id'],
                              'nombre': item['nombre'],
                              'series': 3,
                              'repsMin': 8,
                              'repsMax': 12,
                              'descanso': 60,
                              'unidad': 'KG',
                              'notas': '',
                            }),
                          );
                        },
                  child: Text(s.trainflow_addExercise),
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

  Widget exerciseCard(Json exercise, int index, AppLocalizations s) =>
      KeyedSubtree(
        key: ObjectKey(exercise),
        child: FittrackPanel(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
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
              for (final (key, label, min, max, optional) in [
                ('series', s.trainflow_sets, 1, 50, false),
                ('repsMin', s.trainflow_repsMin, 1, 1000, true),
                ('repsMax', s.trainflow_repsMax, 1, 1000, true),
                ('descanso', s.trainflow_restSeconds, 0, 3600, false),
              ])
                TextFormField(
                  initialValue: exercise[key]?.toString(),
                  enabled: !busy,
                  keyboardType: TextInputType.number,
                  decoration: InputDecoration(labelText: label),
                  validator: (value) {
                    if (optional && value!.trim().isEmpty) return null;
                    final number = int.tryParse(value!.trim());
                    return number == null || number < min || number > max
                        ? s.profileRequired
                        : null;
                  },
                  onChanged: (value) =>
                      exercise[key] = int.tryParse(value.trim()),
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
                decoration: InputDecoration(labelText: s.trainflow_notes),
                onChanged: (value) => exercise['notas'] = value,
              ),
            ],
          ),
        ),
      );
}
