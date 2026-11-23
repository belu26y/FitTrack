import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../l10n/generated/app_localizations.dart';
import '../auth/auth_repository.dart';
import 'profile_repository.dart';
import 'profile_view_model.dart';
import 'training_preferences_screen.dart';

class ProfileScreen extends StatefulWidget {
  const ProfileScreen(
    this.model, {
    required this.onBack,
    required this.onSaved,
    super.key,
  });

  final ProfileViewModel model;
  final VoidCallback onBack;
  final ValueChanged<Profile> onSaved;

  @override
  State<ProfileScreen> createState() => _ProfileScreenState();
}

class _ProfileScreenState extends State<ProfileScreen> {
  final form = GlobalKey<FormState>();
  final name = TextEditingController();
  final surname = TextEditingController();
  final alias = TextEditingController();
  final birth = TextEditingController();
  final height = TextEditingController();
  final weight = TextEditingController();
  final selected = <int>{};
  List<Goal>? goals;
  Profile? profile;
  String? level, gender;
  int? days;
  bool failed = false;
  bool saving = false;
  int? saveError;

  @override
  void initState() {
    super.initState();
    load();
  }

  @override
  void dispose() {
    for (final controller in [name, surname, alias, birth, height, weight]) {
      controller.dispose();
    }
    super.dispose();
  }

  Future<void> load() async {
    setState(() {
      failed = false;
    });
    try {
      final (data, catalog) = await (
        widget.model.repository.load(),
        widget.model.repository.goals(),
      ).wait;
      if (!mounted) return;
      name.text = data.name ?? '';
      surname.text = data.surname ?? '';
      alias.text = data.alias ?? '';
      birth.text = data.birth ?? '';
      height.text = data.height?.toString() ?? '';
      weight.text = data.weight?.toString() ?? '';
      level = data.level;
      gender = data.gender;
      days = data.days;
      selected
        ..clear()
        ..addAll(data.goals.map((goal) => goal.id));
      setState(() {
        profile = data;
        goals = catalog;
      });
    } catch (_) {
      if (mounted) setState(() => failed = true);
    }
  }

  double? decimal(String value) =>
      double.tryParse(value.trim().replaceAll(',', '.'));

  bool validDecimal(String value, int min, int max) {
    final parsed = decimal(value);
    return parsed != null &&
        parsed.isFinite &&
        parsed >= min &&
        parsed <= max &&
        (parsed * 100 - (parsed * 100).round()).abs() < 0.000001;
  }

  Future<void> save() async {
    if (saving || !form.currentState!.validate()) return;
    setState(() {
      saving = true;
      saveError = null;
    });
    try {
      final result = await widget.model.save({
        'nombre': name.text.trim(),
        'apellidos': surname.text.trim(),
        'nombreUsuario': alias.text.trim(),
        'fechaNacimiento': birth.text,
        'pesoKg': decimal(weight.text),
        'estaturaCm': decimal(height.text),
        'nivelExperiencia': level,
        'genero': gender,
        'disponibilidadSemanal': days,
        'idsObjetivos': selected.toList(),
      });
      if (mounted) widget.onSaved(result);
    } on ApiFailure catch (error) {
      if (mounted) setState(() => saveError = error.status);
    } catch (_) {
      if (mounted) setState(() => saveError = 0);
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  String goalName(AppLocalizations s, Goal goal) => switch (goal.name) {
    'GANAR_MASA_MUSCULAR' => s.profilegoals_GANAR_MASA_MUSCULAR,
    'AUMENTAR_FUERZA' => s.profilegoals_AUMENTAR_FUERZA,
    'PERDER_PESO' => s.profilegoals_PERDER_PESO,
    'MEJORAR_CONDICION' => s.profilegoals_MEJORAR_CONDICION,
    'MANTENER_ACTIVIDAD' => s.profilegoals_MANTENER_ACTIVIDAD,
    _ => goal.name,
  };

  Widget field(
    TextEditingController controller,
    String label, {
    String? Function(String)? validate,
    String? help,
    bool number = false,
    VoidCallback? onTap,
    int? maxLength,
  }) => TextFormField(
    key: ValueKey(label),
    controller: controller,
    enabled: !saving,
    readOnly: onTap != null,
    onTap: onTap,
    maxLength: maxLength,
    keyboardType: number
        ? const TextInputType.numberWithOptions(decimal: true)
        : TextInputType.text,
    decoration: InputDecoration(
      labelText: label,
      helperText: help,
      helperMaxLines: 4,
      counterText: '',
    ),
    validator: validate == null ? null : (value) => validate(value ?? ''),
  );

  Widget choice<T>(
    String label,
    T? value,
    Map<T, String> options,
    ValueChanged<T?> change, {
    String? requiredError,
    String? help,
  }) => DropdownButtonFormField<T>(
    initialValue: value,
    isExpanded: true,
    decoration: InputDecoration(
      labelText: label,
      helperText: help,
      helperMaxLines: 4,
    ),
    onChanged: saving ? null : change,
    validator: (value) => value == null ? requiredError : null,
    items: [
      for (final item in options.entries)
        DropdownMenuItem(
          value: item.key,
          child: Text(item.value, overflow: TextOverflow.ellipsis),
        ),
    ],
  );

  Widget group(BuildContext context, String title, List<Widget> content) =>
      FittrackPanel(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(title, style: Theme.of(context).textTheme.titleLarge),
            for (final child in content) ...[const SizedBox(height: 16), child],
          ],
        ),
      );

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    final now = DateUtils.dateOnly(DateTime.now());
    final minimum = DateTime(now.year - 120, now.month, now.day);
    String? requiredText(String value) =>
        value.trim().isEmpty || value.trim().length > 100
        ? s.profileRequired
        : null;
    final current = profile;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          s.profileEyebrow,
          style: theme.textTheme.labelLarge?.copyWith(
            color: theme.colorScheme.primary,
          ),
        ),
        Text(
          s.profileTitle,
          style: theme.textTheme.headlineMedium?.copyWith(
            fontWeight: FontWeight.w800,
          ),
        ),
        Text(s.profileIntro),
        TextButton(
          onPressed: () => Navigator.of(context).push<void>(
            MaterialPageRoute(
              builder: (_) =>
                  TrainingPreferencesScreen(widget.model.repository),
            ),
          ),
          child: Text(s.trainingPreferencesTitle),
        ),
        const SizedBox(height: 20),
        if (failed) ...[
          Text(s.profileLoadError),
          TextButton(onPressed: load, child: Text(s.profileRetry)),
        ] else if (current == null)
          Semantics(liveRegion: true, child: Text(s.profileLoading))
        else
          Form(
            key: form,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(s.profileRequiredNote),
                const SizedBox(height: 12),
                group(context, s.profilePersonal, [
                  field(
                    name,
                    s.profilefields_nombre,
                    validate: requiredText,
                    maxLength: 100,
                  ),
                  field(
                    surname,
                    s.profilefields_apellidos,
                    validate: requiredText,
                    maxLength: 100,
                  ),
                  field(
                    alias,
                    s.profilefields_nombreUsuario,
                    help: s.profileAliasHelp,
                    maxLength: 30,
                    validate: (value) =>
                        RegExp(r'^[A-Za-z0-9_]{3,30}$').hasMatch(value.trim())
                        ? null
                        : s.profileAliasHelp,
                  ),
                  field(
                    birth,
                    s.profilefields_fechaNacimiento,
                    validate: (value) {
                      final date = DateTime.tryParse(value);
                      return date == null ||
                              date.isBefore(minimum) ||
                              date.isAfter(now)
                          ? s.profileDateError
                          : null;
                    },
                    onTap: () async {
                      final initial = DateTime.tryParse(birth.text);
                      final selected = await showDatePicker(
                        context: context,
                        firstDate: minimum,
                        lastDate: now,
                        initialDate:
                            initial != null &&
                                !initial.isBefore(minimum) &&
                                !initial.isAfter(now)
                            ? initial
                            : now,
                      );
                      if (mounted && selected != null) {
                        birth.text = selected
                            .toIso8601String()
                            .split('T')
                            .first;
                      }
                    },
                  ),
                  choice<String>(
                    s.profilefields_genero,
                    gender ?? '',
                    {
                      '': s.profileOptional,
                      'NO_ESPECIFICADO': s.profilegenders_NO_ESPECIFICADO,
                      'MUJER': s.profilegenders_MUJER,
                      'HOMBRE': s.profilegenders_HOMBRE,
                      'NO_BINARIO': s.profilegenders_NO_BINARIO,
                      'OTRO': s.profilegenders_OTRO,
                    },
                    (value) =>
                        setState(() => gender = value == '' ? null : value),
                    help: s.profileGenderHelp,
                  ),
                  TextFormField(
                    initialValue: current.email,
                    readOnly: true,
                    decoration: InputDecoration(
                      labelText: s.profileEmail,
                      helperText: s.profileEmailHelp,
                      helperMaxLines: 3,
                    ),
                  ),
                ]),
                const SizedBox(height: 20),
                group(context, s.profilePhysical, [
                  field(
                    weight,
                    s.profilefields_pesoKg,
                    number: true,
                    validate: (value) => validDecimal(value, 1, 500)
                        ? null
                        : s.profileWeightError,
                  ),
                  field(
                    height,
                    s.profilefields_estaturaCm,
                    number: true,
                    validate: (value) => validDecimal(value, 50, 300)
                        ? null
                        : s.profileHeightError,
                  ),
                  choice<String>(
                    s.profilefields_nivelExperiencia,
                    level,
                    {
                      'PRINCIPIANTE': s.profilelevels_PRINCIPIANTE,
                      'INTERMEDIO': s.profilelevels_INTERMEDIO,
                      'AVANZADO': s.profilelevels_AVANZADO,
                    },
                    (value) => setState(() => level = value),
                    requiredError: s.profileRequired,
                  ),
                ]),
                const SizedBox(height: 20),
                group(context, s.profileObjectives, [
                  Text(s.profilefields_idsObjetivos),
                  Text(s.profileGoalsHelp),
                  FormField<Set<int>>(
                    initialValue: selected,
                    validator: (_) =>
                        selected.isEmpty ? s.profileGoalsRequired : null,
                    builder: (field) => Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Wrap(
                          spacing: 8,
                          runSpacing: 4,
                          children: [
                            for (final goal in goals!)
                              FilterChip(
                                label: Text(goalName(s, goal)),
                                selected: selected.contains(goal.id),
                                onSelected: saving
                                    ? null
                                    : (checked) {
                                        setState(() {
                                          if (checked) {
                                            selected.add(goal.id);
                                          } else {
                                            selected.remove(goal.id);
                                          }
                                        });
                                        field.didChange(selected);
                                      },
                              ),
                          ],
                        ),
                        if (field.errorText != null)
                          Text(
                            field.errorText!,
                            style: TextStyle(color: theme.colorScheme.error),
                          ),
                      ],
                    ),
                  ),
                  choice<int>(
                    s.profilefields_disponibilidadSemanal,
                    days,
                    {
                      for (var day = 1; day <= 7; day++)
                        day: s.profileDays(day.toString()),
                    },
                    (value) => setState(() => days = value),
                    requiredError: s.profileRequired,
                  ),
                ]),
                const SizedBox(height: 16),
                if (saveError != null)
                  Semantics(
                    liveRegion: true,
                    child: Text(switch (saveError) {
                      400 => s.profileInvalid,
                      409 => s.profileAliasTaken,
                      _ => s.profileSaveError,
                    }, style: TextStyle(color: theme.colorScheme.error)),
                  ),
                Wrap(
                  spacing: 8,
                  children: [
                    FilledButton(
                      onPressed: saving ? null : save,
                      child: Text(saving ? s.profileSaving : s.profileSave),
                    ),
                    TextButton(
                      onPressed: saving ? null : widget.onBack,
                      child: Text(
                        current.complete ? s.profileBack : s.profileLater,
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
      ],
    );
  }
}
