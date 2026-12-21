import 'package:material_ui/material_ui.dart';

import 'profile_repository.dart';

class TrainingProfileScreen extends StatefulWidget {
  const TrainingProfileScreen(this.repository, {super.key});

  final ProfileRepository repository;
  @override
  State<TrainingProfileScreen> createState() => _TrainingProfileScreenState();
}

class _TrainingProfileScreenState extends State<TrainingProfileScreen> {
  static const days = [
    'MONDAY',
    'TUESDAY',
    'WEDNESDAY',
    'THURSDAY',
    'FRIDAY',
    'SATURDAY',
    'SUNDAY',
  ];
  static const groups = {
    'antiguedad': [
      ('MENOS_6', 'Menos de 6 meses', 'Under 6 months'),
      ('DE_6_A_12', 'De 6 a 12 meses', '6 to 12 months'),
      ('DE_1_A_2', 'De 1 a 2 años', '1 to 2 years'),
      ('MAS_2', 'Más de 2 años', 'Over 2 years'),
    ],
    'constancia': [
      ('CONSTANTE', 'Constante', 'Consistent'),
      ('INTERMITENTE', 'Intermitente', 'Intermittent'),
      ('RETOMANDO', 'Retomando', 'Returning'),
      ('COMENZANDO', 'Comenzando', 'Starting'),
    ],
    'lugar': [
      ('CASA', 'Casa', 'Home'),
      ('GIMNASIO', 'Gimnasio', 'Gym'),
      ('AMBOS', 'Ambos lugares', 'Both'),
    ],
    'modalidad': [
      ('SIN_PREFERENCIA', 'Sin preferencia', 'No preference'),
      ('MAQUINAS', 'Máquinas', 'Machines'),
      ('LIBRES', 'Pesos libres', 'Free weights'),
      ('AMBOS', 'Ambos', 'Both'),
    ],
    'variedad': [
      ('EQUILIBRIO', 'Equilibrio', 'Balance'),
      ('HABITUALES', 'Habituales', 'Familiar exercises'),
      ('VARIEDAD', 'Variedad', 'Variety'),
    ],
    'organizacion': [
      ('AUTOMATICA', 'Dejar que FITTRACK decida', 'Let FITTRACK decide'),
      ('COMPLETO', 'Cuerpo completo', 'Full body'),
      ('SUPERIOR_INFERIOR', 'Superior e inferior', 'Upper and lower'),
      ('ESPECIFICO', 'Músculos específicos', 'Specific muscles'),
    ],
  };
  final form = GlobalKey<FormState>();
  Json? config, catalog;
  List<Json> exercises = [];
  bool error = false, working = false, saved = false, sameTime = true;
  int usual = 45;
  DateTime monday = DateTime.now().subtract(
    Duration(days: DateTime.now().weekday - 1),
  );

  String get week => monday.toIso8601String().substring(0, 10);
  String text(String es, String en) =>
      Localizations.localeOf(context).languageCode == 'en' ? en : es;

  Json defaults() => {
    'antiguedad': null,
    'constancia': null,
    'lugar': null,
    'habitual': <String, dynamic>{},
    'flexible': false,
    'semanas': <String, dynamic>{},
    'casa': {'ids': <int>[], 'otro': ''},
    'gimnasio': {'ids': <int>[], 'otro': ''},
    'prioridades': <int>[],
    'modalidad': 'SIN_PREFERENCIA',
    'variedad': 'EQUILIBRIO',
    'organizacion': 'AUTOMATICA',
    'favoritos': <int>[],
    'evitar': <int>[],
    'desconocidos': <int>[],
  };

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() {
      working = true;
      error = false;
    });
    try {
      final (profile, metadata, items) = await (
        widget.repository.trainingProfile(),
        widget.repository.trainingCatalog(),
        widget.repository.trainingExercises(),
      ).wait;
      if (!mounted) return;
      final value = {...defaults(), ...?(profile['configuracion'] as Json?)};
      final durations = (value['habitual'] as Json).values
          .whereType<int>()
          .toList();
      setState(() {
        config = value;
        catalog = metadata;
        exercises = items;
        sameTime = durations.toSet().length <= 1;
        usual = durations.firstOrNull ?? 45;
      });
    } catch (_) {
      if (mounted) setState(() => error = true);
    } finally {
      if (mounted) setState(() => working = false);
    }
  }

  Future<void> save() async {
    if (!form.currentState!.validate() || working) return;
    final configuration = config!;
    final usualDays = configuration['habitual'] as Json;
    if (sameTime)
      for (final day in usualDays.keys.toList()) {
        usualDays[day] = usual;
      }
    setState(() {
      working = true;
      saved = false;
      error = false;
    });
    try {
      await widget.repository.trainingProfile(input: configuration);
      if (mounted) setState(() => saved = true);
    } catch (_) {
      if (mounted) setState(() => error = true);
    } finally {
      if (mounted) setState(() => working = false);
    }
  }

  Widget select(String key, String caption, {bool required = false}) =>
      DropdownButtonFormField<String>(
        initialValue: config![key] as String?,
        decoration: InputDecoration(labelText: caption),
        isExpanded: true,
        items: [
          for (final (id, es, en) in groups[key]!)
            DropdownMenuItem(value: id, child: Text(text(es, en))),
        ],
        onChanged: working
            ? null
            : (value) => setState(() => config![key] = value),
        validator: required
            ? (value) => value == null
                  ? text('Selecciona una opción', 'Select an option')
                  : null
            : null,
      );

  Widget minutes(int initial, ValueChanged<int> change, {Key? key}) =>
      TextFormField(
        key: key,
        initialValue: '$initial',
        keyboardType: TextInputType.number,
        enabled: !working,
        decoration: InputDecoration(labelText: text('Minutos', 'Minutes')),
        validator: (raw) {
          final value = int.tryParse(raw ?? '');
          return value == null || value < 20 || value > 180
              ? text('Entre 20 y 180 minutos', 'Between 20 and 180 minutes')
              : null;
        },
        onChanged: (raw) {
          final value = int.tryParse(raw);
          if (value != null) change(value);
        },
      );

  List<Widget> weekFields(Json fields, {required bool individual}) {
    const es = [
      'Lunes',
      'Martes',
      'Miércoles',
      'Jueves',
      'Viernes',
      'Sábado',
      'Domingo',
    ];
    const en = [
      'Monday',
      'Tuesday',
      'Wednesday',
      'Thursday',
      'Friday',
      'Saturday',
      'Sunday',
    ];
    return [
      for (var i = 0; i < days.length; i++) ...[
        CheckboxListTile(
          value: fields.containsKey(days[i]),
          title: Text(text(es[i], en[i])),
          onChanged: working
              ? null
              : (checked) => setState(() {
                  if (checked == true) {
                    fields[days[i]] = usual;
                  } else {
                    fields.remove(days[i]);
                  }
                }),
        ),
        if (individual && fields.containsKey(days[i]))
          minutes(
            fields[days[i]] as int,
            (value) => fields[days[i]] = value,
            key: ValueKey((fields, days[i])),
          ),
      ],
    ];
  }

  Widget choices(String title, List<Json> choices, Json target, String key) =>
      ExpansionTile(
        title: Text(title),
        subtitle: Text('${(target[key] as List).length}'),
        children: [
          for (final item in choices)
            CheckboxListTile(
              value: (target[key] as List).contains(item['id']),
              title: Text(item['nombre'] as String),
              onChanged: working
                  ? null
                  : (checked) => setState(() {
                      final ids = target[key] as List;
                      if (checked == true) {
                        ids.add(item['id']);
                      } else {
                        ids.remove(item['id']);
                      }
                    }),
            ),
        ],
      );
  @override
  Widget build(BuildContext context) {
    final current = config;
    final weekly = current?['habitual'] as Json?;
    final flexible = current?['flexible'] == true;
    final weeks = current?['semanas'] as Json?;
    final active = weeks?[week] as Json?;
    return Scaffold(
      appBar: AppBar(
        title: Text(text('Perfil de entrenamiento', 'Training profile')),
      ),
      body: SafeArea(
        child: Form(
          key: form,
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              if (working) const LinearProgressIndicator(),
              if (error)
                Text(
                  text(
                    'Revisa los campos o vuelve a intentar.',
                    'Check the fields or try again.',
                  ),
                ),
              if (error && current == null)
                TextButton(
                  onPressed: load,
                  child: Text(text('Reintentar', 'Try again')),
                ),
              if (current != null && weekly != null && catalog != null) ...[
                select(
                  'antiguedad',
                  text(
                    'Tiempo entrenando fuerza',
                    'Strength training experience',
                  ),
                  required: true,
                ),
                select(
                  'constancia',
                  text(
                    'Constancia en los últimos tres meses',
                    'Consistency over the past three months',
                  ),
                  required: true,
                ),
                choices(
                  text(
                    'Músculos prioritarios (opcional)',
                    'Muscle priorities (optional)',
                  ),
                  (catalog!['grupos'] as List).cast<Json>(),
                  current,
                  'prioridades',
                ),
                Text(
                  text('Disponibilidad habitual', 'Usual availability'),
                  style: Theme.of(context).textTheme.titleLarge,
                ),
                SwitchListTile(
                  value: sameTime,
                  title: Text(
                    text('Misma duración diaria', 'Same duration each day'),
                  ),
                  onChanged: (v) => setState(() => sameTime = v),
                ),
                if (sameTime) minutes(usual, (value) => usual = value),
                ...weekFields(weekly, individual: !sameTime),
                SwitchListTile(
                  value: flexible,
                  title: Text(
                    text(
                      'Disponibilidad semanal flexible',
                      'Flexible weekly availability',
                    ),
                  ),
                  onChanged: (v) => setState(() => current['flexible'] = v),
                ),
                if (flexible) ...[
                  OutlinedButton(
                    onPressed: () async {
                      final date = await showDatePicker(
                        context: context,
                        initialDate: monday,
                        firstDate: DateTime(2024),
                        lastDate: DateTime.now().add(const Duration(days: 365)),
                      );
                      if (date != null && mounted)
                        setState(
                          () => monday = date.subtract(
                            Duration(days: date.weekday - 1),
                          ),
                        );
                    },
                    child: Text('${text('Semana del', 'Week of')} $week'),
                  ),
                  if (active == null)
                    TextButton(
                      onPressed: () =>
                          setState(() => weeks![week] = <String, dynamic>{}),
                      child: Text(
                        text(
                          'Confirmar días de esta semana',
                          'Confirm this week’s days',
                        ),
                      ),
                    ),
                  if (active != null) ...weekFields(active, individual: true),
                ],
                select(
                  'lugar',
                  text('Lugar de entrenamiento', 'Training location'),
                  required: true,
                ),
                for (final place in ['casa', 'gimnasio'])
                  if (current['lugar'] == 'AMBOS' ||
                      current['lugar'] == place.toUpperCase()) ...[
                    choices(
                      place == 'casa'
                          ? text('Equipo en casa', 'Equipment at home')
                          : text('Equipo en gimnasio', 'Equipment at the gym'),
                      (catalog!['equipamientos'] as List)
                          .cast<Json>()
                          .where((item) => item['codigo'] != 'OTRO')
                          .toList(),
                      current[place] as Json,
                      'ids',
                    ),
                    TextFormField(
                      key: ValueKey(place),
                      initialValue: (current[place] as Json)['otro'] as String?,
                      decoration: InputDecoration(
                        labelText: text('Otro equipamiento', 'Other equipment'),
                      ),
                      maxLength: 160,
                      onChanged: (v) => (current[place] as Json)['otro'] = v,
                    ),
                  ],
                select('modalidad', text('Tipo de ejercicio', 'Exercise type')),
                select(
                  'variedad',
                  text('Variedad de ejercicios', 'Exercise variety'),
                ),
                select('organizacion', text('Organización', 'Training split')),
                choices(
                  text('Ejercicios que disfruto', 'Exercises I enjoy'),
                  exercises,
                  current,
                  'favoritos',
                ),
                choices(
                  text('Ejercicios que evito', 'Exercises I avoid'),
                  exercises,
                  current,
                  'evitar',
                ),
                choices(
                  text(
                    'Ejercicios que no conozco',
                    'Exercises I have not learned',
                  ),
                  exercises,
                  current,
                  'desconocidos',
                ),
                FilledButton(
                  onPressed: working || weekly.isEmpty ? null : save,
                  child: Text(
                    text(
                      'Guardar perfil de entrenamiento',
                      'Save training profile',
                    ),
                  ),
                ),
                if (saved)
                  Text(text('Preferencias guardadas', 'Preferences saved')),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
