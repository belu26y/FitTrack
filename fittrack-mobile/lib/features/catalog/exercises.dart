import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../core/muscle_icon.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../auth/auth_repository.dart';
import '../training/training_repository.dart';

Future<Json?> pickExercise(
  BuildContext context,
  TrainingRepository repository,
) => Navigator.of(context).push<Json>(
  MaterialPageRoute(
    builder: (_) => Scaffold(
      appBar: AppBar(
        title: Text(AppLocalizations.of(context)!.trainflow_chooseExercises),
      ),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [Exercises(repository, selecting: true)],
        ),
      ),
    ),
  ),
);

const levels = ['PRINCIPIANTE', 'INTERMEDIO', 'AVANZADO'];
String levelLabel(AppLocalizations s, Object? level) => switch (level) {
  'PRINCIPIANTE' => s.profilelevels_PRINCIPIANTE,
  'INTERMEDIO' => s.profilelevels_INTERMEDIO,
  'AVANZADO' => s.profilelevels_AVANZADO,
  _ => '',
};

class Exercises extends StatefulWidget {
  const Exercises(this.repository, {this.selecting = false, super.key});
  final TrainingRepository repository;
  final bool selecting;
  @override
  State<Exercises> createState() => _ExercisesState();
}

class _ExercisesState extends State<Exercises> {
  late Future<Json> metadata = widget.repository.object('ejercicios/metadata');
  Future<Json>? pending;
  final filters = <String, String>{};
  String? language;
  int page = 0;
  final search = TextEditingController();
  int filterVersion = 0;
  Json? saved;

  @override
  void dispose() {
    search.dispose();
    super.dispose();
  }

  void clearFilters() {
    search.clear();
    setState(() {
      filters.clear();
      filterVersion++;
      page = 0;
      saved = null;
      pending = query();
    });
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final locale = Localizations.localeOf(context).languageCode;
    if (locale == language) return;
    language = locale;
    pending = query();
  }

  Future<Json> query() => widget.repository.object(
    'ejercicios',
    query: {
      if (widget.selecting) ...filters else 'texto': ?filters['texto'],
      'pagina': '$page',
      'tamano': '12',
      'idioma': language!,
    },
  );

  void filter(String key, String value) => setState(() {
    if (value.trim().isEmpty) {
      filters.remove(key);
    } else {
      filters[key] = value.trim();
    }
    page = 0;
    saved = null;
    pending = query();
  });

  Future<void> open(int? id) async {
    final changed = await Navigator.of(context).push<Object>(
      MaterialPageRoute(builder: (_) => ExerciseDetails(widget.repository, id)),
    );
    if (mounted && changed != null) {
      setState(() {
        saved = changed is Json ? changed : null;
        page = 0;
        pending = query();
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (!widget.selecting) ...[
          Text(s.exercises, style: Theme.of(context).textTheme.headlineMedium),
          FilledButton(
            onPressed: () => open(null),
            child: Text(s.catalogex_create),
          ),
        ],
        TextField(
          controller: search,
          maxLength: 150,
          decoration: InputDecoration(
            labelText: s.catalogex_search,
            suffixIcon: IconButton(
              tooltip: s.catalogex_search,
              icon: const Icon(Icons.search),
              onPressed: () {
                FocusScope.of(context).unfocus();
                filter('texto', search.text);
              },
            ),
          ),
          textInputAction: TextInputAction.search,
          onSubmitted: (text) => filter('texto', text),
        ),
        if (widget.selecting)
          TextButton(onPressed: clearFilters, child: Text(s.catalogClear)),
        if (saved case final item?)
          Card(
            child: ListTile(
              title: Text(s.catalogSaved),
              subtitle: Text(item['nombre'] as String),
              onTap: () => open(item['id'] as int),
            ),
          ),
        if (widget.selecting)
          FutureBuilder(
            future: metadata,
            builder: (context, snapshot) {
              if (snapshot.hasError) {
                return TextButton(
                  onPressed: () => setState(() {
                    metadata = widget.repository.object('ejercicios/metadata');
                  }),
                  child: Text(s.profileRetry),
                );
              }
              final data = snapshot.data;
              if (data == null) return const LinearProgressIndicator();
              return Column(
                children: [
                  dropdown(
                    s.catalogex_group,
                    'grupo',
                    optionLabels(data['grupos']),
                    s,
                  ),
                  dropdown(
                    s.catalogex_equipamientos,
                    'equipamiento',
                    optionLabels(data['equipamientos']),
                    s,
                  ),
                  dropdown(s.catalogex_difficulty, 'dificultad', {
                    for (final level in levels) level: levelLabel(s, level),
                  }, s),
                  dropdown(s.catalogex_origin, 'origen', {
                    'SISTEMA': s.catalogOfficial,
                    'PERSONALIZADO': s.catalogCustom,
                  }, s),
                ],
              );
            },
          ),
        FutureBuilder(
          future: pending,
          builder: (context, snapshot) {
            if (snapshot.connectionState != ConnectionState.done) {
              return const LinearProgressIndicator();
            }
            if (snapshot.hasError) {
              return Column(
                children: [
                  Text(s.trainflow_loadError),
                  TextButton(
                    onPressed: () => setState(() {
                      pending = query();
                    }),
                    child: Text(s.profileRetry),
                  ),
                ],
              );
            }
            final result = snapshot.data!;
            final rows = (result['contenido'] as List).cast<Json>();
            return Column(
              children: [
                if (rows.isEmpty) Text(s.catalogex_empty),
                for (final item in rows)
                  Card(
                    child: ListTile(
                      leading: MuscleIcon(item['icono']),
                      title: Text(item['nombre'] as String),
                      subtitle: Text(
                        [
                          levelLabel(s, item['dificultad']),
                          ...optionLabels(item['principales']).values,
                        ].join(' · '),
                      ),
                      onTap: () => widget.selecting
                          ? Navigator.pop(context, item)
                          : open(item['id'] as int),
                    ),
                  ),
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    IconButton(
                      tooltip: s.catalogex_previous,
                      onPressed: page == 0
                          ? null
                          : () => setState(() {
                              page--;
                              pending = query();
                            }),
                      icon: const Icon(Icons.chevron_left),
                    ),
                    IconButton(
                      tooltip: s.catalogex_next,
                      onPressed: (page + 1) * 12 >= (result['total'] as int)
                          ? null
                          : () => setState(() {
                              page++;
                              pending = query();
                            }),
                      icon: const Icon(Icons.chevron_right),
                    ),
                  ],
                ),
              ],
            );
          },
        ),
      ],
    );
  }

  Widget dropdown(
    String label,
    String key,
    Map<String, String> options,
    AppLocalizations s,
  ) => Padding(
    padding: const EdgeInsets.only(top: 8),
    child: DropdownButtonFormField<String>(
      key: ValueKey((key, filterVersion)),
      initialValue: filters[key] ?? '',
      isExpanded: true,
      decoration: InputDecoration(labelText: label),
      items: [
        DropdownMenuItem(value: '', child: Text(s.catalogex_all)),
        for (final item in options.entries)
          DropdownMenuItem(
            value: item.key,
            child: Text(item.value, overflow: TextOverflow.ellipsis),
          ),
      ],
      onChanged: (value) => filter(key, value!),
    ),
  );
}

Map<String, String> optionLabels(Object? rows) => {
  for (final row in (rows as List? ?? []).cast<Json>())
    row['id'].toString(): row['nombre'] as String,
};

class ExerciseDetails extends StatefulWidget {
  const ExerciseDetails(
    this.repository,
    this.id, {
    this.global = false,
    this.archived = false,
    super.key,
  });
  final TrainingRepository repository;
  final int? id;
  final bool global, archived;
  @override
  State<ExerciseDetails> createState() => _ExerciseDetailsState();
}

class _ExerciseDetailsState extends State<ExerciseDetails> {
  Future<Json>? data;
  String? language;
  bool editing = false, busy = false, failed = false;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final next = Localizations.localeOf(context).languageCode;
    if (next == language) return;
    language = next;
    load();
  }

  void load() {
    final id = widget.id;
    if (id != null) {
      data = widget.repository.object(
        '${widget.global ? 'admin/' : ''}ejercicios/$id',
        query: {'idioma': language!},
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return Scaffold(
      appBar: AppBar(title: Text(s.exercises)),
      body: SafeArea(
        child: widget.id == null
            ? ExerciseForm(widget.repository, null, {}, global: widget.global)
            : FutureBuilder(
                future: data,
                builder: (context, snapshot) {
                  if (snapshot.connectionState != ConnectionState.done) {
                    return const Center(child: CircularProgressIndicator());
                  }
                  if (snapshot.hasError) {
                    return Center(
                      child: TextButton(
                        onPressed: () => setState(load),
                        child: Text(s.profileRetry),
                      ),
                    );
                  }
                  final item = snapshot.data!;
                  if (editing) {
                    return ExerciseForm(
                      widget.repository,
                      widget.id,
                      item,
                      global: widget.global,
                    );
                  }
                  return ListView(
                    padding: const EdgeInsets.all(16),
                    children: [
                      FittrackPanel(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const Icon(Icons.fitness_center, size: 42),
                            Text(
                              item['nombre'] as String,
                              style: Theme.of(context).textTheme.headlineMedium,
                            ),
                            Text(levelLabel(s, item['dificultad'])),
                            for (final media
                                in (item['multimedia'] as List? ?? [])
                                    .cast<Json>())
                              if (Uri.tryParse(media['recursoUrl'] as String)
                                          ?.scheme ==
                                      'https' &&
                                  media['tipo'] != 'VIDEO')
                                Image.network(
                                  media['recursoUrl'] as String,
                                  height: 180,
                                  errorBuilder: (_, _, _) => const Icon(
                                    Icons.image_not_supported_outlined,
                                  ),
                                )
                              else
                                SelectableText(media['recursoUrl'] as String),
                            Text(
                              s.catalogex_descripcion,
                              style: Theme.of(context).textTheme.titleMedium,
                            ),
                            Text(
                              item['descripcion'] as String? ??
                                  s.catalogex_noDescription,
                            ),
                            Text(
                              s.catalogex_instrucciones,
                              style: Theme.of(context).textTheme.titleMedium,
                            ),
                            Text(
                              item['instrucciones'] as String? ??
                                  s.catalogex_noInstructions,
                            ),
                            for (final (key, label) in [
                              ('principales', s.catalogex_group),
                              ('secundarios', s.catalogSecondary),
                              ('equipamientos', s.catalogex_equipamientos),
                            ])
                              if (optionLabels(item[key]).isNotEmpty)
                                Text('$label · ${displayOptions(item, key)}'),
                          ],
                        ),
                      ),
                      if (widget.global || item['editable'] == true)
                        Wrap(
                          children: [
                            if (!widget.archived)
                              TextButton(
                                onPressed: busy
                                    ? null
                                    : () => setState(() => editing = true),
                                child: Text(s.catalogex_edit),
                              ),
                            TextButton(
                              onPressed: busy ? null : () => archive(s),
                              child: Text(
                                widget.archived
                                    ? s.catalogRestore
                                    : s.catalogex_archive,
                              ),
                            ),
                          ],
                        ),
                      if (failed) Text(s.trainflow_saveError),
                    ],
                  );
                },
              ),
      ),
    );
  }

  String displayOptions(Json item, String key) {
    final custom = item['otroEquipamiento'] as String?;
    return ((item[key] as List?) ?? [])
        .whereType<Json>()
        .map((option) {
          final name = option['nombre'];
          return key == 'equipamientos' &&
                  option['codigo'] == 'OTRO' &&
                  custom != null &&
                  custom.isNotEmpty
              ? '$name ($custom)'
              : '$name';
        })
        .join(', ');
  }

  Future<void> archive(AppLocalizations s) async {
    final accepted = await showDialog<bool>(
      context: context,
      builder: (dialog) => AlertDialog(
        content: Text(
          widget.archived ? s.catalogRestore : s.catalogex_confirmArchive,
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog, false),
            child: Text(s.catalogex_cancel),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialog, true),
            child: Text(s.catalogex_confirm),
          ),
        ],
      ),
    );
    if (!mounted || accepted != true || busy) return;
    setState(() {
      busy = true;
      failed = false;
    });
    try {
      await widget.repository.request(
        widget.global
            ? 'admin/ejercicios/${widget.id}/estado'
            : 'ejercicios/${widget.id}',
        method: widget.global ? 'PATCH' : 'DELETE',
        body: widget.global ? {'activo': widget.archived} : null,
      );
      if (mounted) Navigator.pop(context, true);
    } catch (_) {
      if (mounted) {
        setState(() {
          failed = true;
          busy = false;
        });
      }
    }
  }
}

class ExerciseForm extends StatefulWidget {
  const ExerciseForm(
    this.repository,
    this.id,
    this.item, {
    this.global = false,
    super.key,
  });
  final TrainingRepository repository;
  final int? id;
  final Json item;
  final bool global;
  @override
  State<ExerciseForm> createState() => _ExerciseFormState();
}

class _ExerciseFormState extends State<ExerciseForm> {
  final form = GlobalKey<FormState>();
  late final metadata = widget.repository.object('ejercicios/metadata');
  late final body = <String, dynamic>{
    for (final key in ['nombre', 'descripcion', 'instrucciones', 'dificultad'])
      key: widget.item[key],
    for (final key in ['principales', 'secundarios', 'equipamientos'])
      key: optionLabels(widget.item[key]).keys.map(int.parse).toSet(),
    'multimedia': [
      for (final media
          in (widget.item['multimedia'] as List? ?? []).cast<Json>())
        {
          for (final key in ['tipo', 'recursoUrl', 'descripcion'])
            key: media[key],
        },
    ],
    'icono': widget.item['iconoElegido'],
  };
  bool busy = false, invalid = false;
  int? status;
  bool unconfirmedCreation = false;
  late String otherName = widget.item['otroEquipamiento'] as String? ?? '';
  int? otherId;

  Future<void> save() async {
    if (busy || unconfirmedCreation || !form.currentState!.validate()) return;
    final primary = body['principales'] as Set<int>;
    final secondary = body['secundarios'] as Set<int>;
    final equipment = body['equipamientos'] as Set<int>;
    setState(
      () => invalid =
          primary.isEmpty ||
          primary.length > 30 ||
          secondary.length > 30 ||
          primary.intersection(secondary).isNotEmpty ||
          equipment.isEmpty ||
          equipment.length > 20 ||
          body['dificultad'] == null,
    );
    if (invalid) return;
    setState(() {
      busy = true;
      status = null;
    });
    try {
      final prefix = widget.global ? 'admin/ejercicios' : 'ejercicios';
      final result = await widget.repository.session.authorized(
        (token) => widget.repository.session.repository.api.requestJson(
          widget.id == null ? prefix : '$prefix/${widget.id}',
          method: widget.id == null ? 'POST' : 'PUT',
          expectedStatus: widget.id == null ? 201 : 200,
          accessToken: token,
          body: {
            for (final entry in body.entries)
              entry.key: entry.value is Set
                  ? (entry.value as Set).toList()
                  : entry.value,
            if (equipment.contains(otherId))
              'otroEquipamiento': otherName.trim().replaceAll(
                RegExp(r'\s+'),
                ' ',
              ),
          },
        ),
      );
      if (result is! Json ||
          result['id'] is! int ||
          (result['id'] as int) <= 0 ||
          result['nombre'] is! String ||
          (result['nombre'] as String).trim().isEmpty ||
          (widget.id != null && result['id'] != widget.id)) {
        throw const FormatException('Invalid saved exercise');
      }
      if (mounted) Navigator.pop(context, result);
    } on ApiFailure catch (error) {
      if (mounted) {
        setState(() {
          busy = false;
          status = error.status;
          unconfirmedCreation = widget.id == null && error.status >= 500;
        });
      }
    } catch (_) {
      if (mounted) {
        setState(() {
          busy = false;
          status = 0;
          unconfirmedCreation = widget.id == null;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return FutureBuilder(
      future: metadata,
      builder: (context, snapshot) {
        if (snapshot.hasError) {
          return Center(child: Text(s.trainflow_loadError));
        }
        if (!snapshot.hasData) {
          return const Center(child: CircularProgressIndicator());
        }
        final data = snapshot.data!;
        final equipment = (data['equipamientos'] as List).whereType<Json>();
        otherId =
            equipment.where((row) => row['codigo'] == 'OTRO').firstOrNull?['id']
                as int?;
        final equipmentOptions = [
          ...equipment.where((row) => row['codigo'] != 'OTRO'),
          ...equipment.where((row) => row['codigo'] == 'OTRO'),
        ];
        return Form(
          key: form,
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              for (final (key, label, length) in [
                ('nombre', s.catalogex_nombre, 150),
                ('descripcion', s.catalogex_descripcion, 4000),
                ('instrucciones', s.catalogex_instrucciones, 8000),
              ])
                TextFormField(
                  initialValue: body[key] as String?,
                  maxLength: length,
                  maxLines: key == 'nombre' ? 1 : 3,
                  enabled: !busy,
                  decoration: InputDecoration(labelText: label),
                  validator: (value) => key == 'nombre' && value!.trim().isEmpty
                      ? s.profileRequired
                      : null,
                  onChanged: (value) => body[key] = value.trim(),
                ),
              DropdownButtonFormField<String>(
                initialValue: body['dificultad'] as String?,
                decoration: InputDecoration(labelText: s.catalogex_difficulty),
                items: [
                  for (final level in levels)
                    DropdownMenuItem(
                      value: level,
                      child: Text(levelLabel(s, level)),
                    ),
                ],
                onChanged: busy ? null : (value) => body['dificultad'] = value,
              ),
              for (final (key, label, options) in [
                ('principales', s.catalogex_group, data['grupos']),
                ('secundarios', s.catalogSecondary, data['grupos']),
                ('equipamientos', s.catalogex_equipamientos, equipmentOptions),
              ]) ...[
                const SizedBox(height: 12),
                Text(label),
                Wrap(
                  spacing: 8,
                  children: [
                    for (final option in optionLabels(options).entries)
                      FilterChip(
                        label: Text(option.value),
                        selected: (body[key] as Set<int>).contains(
                          int.parse(option.key),
                        ),
                        onSelected: busy
                            ? null
                            : (value) => setState(() {
                                final selected = body[key] as Set<int>;
                                if (value) {
                                  selected.add(int.parse(option.key));
                                } else {
                                  selected.remove(int.parse(option.key));
                                }
                              }),
                      ),
                  ],
                ),
              ],
              if ((body['equipamientos'] as Set<int>).contains(otherId))
                TextFormField(
                  initialValue: otherName,
                  enabled: !busy,
                  maxLength: 100,
                  decoration: InputDecoration(
                    labelText: s.catalogOtherEquipment,
                  ),
                  onChanged: (value) => otherName = value,
                  validator: (value) {
                    final name = value!.trim().replaceAll(RegExp(r'\s+'), ' ');
                    return name.isEmpty ||
                            RegExp(r'[\x00-\x1f\x7f-\x9f]').hasMatch(name) ||
                            equipment.any(
                              (row) =>
                                  (row['nombre'] as String)
                                      .trim()
                                      .toLowerCase() ==
                                  name.toLowerCase(),
                            )
                        ? s.profileInvalid
                        : null;
                  },
                ),
              if (invalid) Text(s.profileInvalid),
              if (status != null)
                Semantics(
                  liveRegion: true,
                  child: Text(
                    unconfirmedCreation
                        ? s.catalogUnconfirmed
                        : switch (status) {
                            400 => s.profileInvalid,
                            401 => s.sessionExpired,
                            403 => s.catalogForbidden,
                            409 => s.catalogDuplicate,
                            _ => s.trainflow_saveError,
                          },
                  ),
                ),
              if (busy) const LinearProgressIndicator(),
              FilledButton(
                onPressed: busy || unconfirmedCreation ? null : save,
                child: Text(s.trainround_saveChanges),
              ),
            ],
          ),
        );
      },
    );
  }
}
