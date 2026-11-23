import 'package:material_ui/material_ui.dart';

import '../../l10n/generated/app_localizations.dart';
import 'profile_repository.dart';

class TrainingPreferencesScreen extends StatefulWidget {
  const TrainingPreferencesScreen(this.repository, {super.key});

  final ProfileRepository repository;

  @override
  State<TrainingPreferencesScreen> createState() =>
      _TrainingPreferencesScreenState();
}

class _TrainingPreferencesScreenState extends State<TrainingPreferencesScreen> {
  Json? preferences;
  List<Json> equipment = [], exercises = [], declarations = [];
  bool busy = true;
  String? status;

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() => busy = true);
    try {
      final (saved, assessment, catalog) = await (
        widget.repository.trainingPreferences(),
        widget.repository.trainingAssessment(),
        widget.repository.equipment(),
      ).wait;
      if (!mounted) return;
      preferences = saved;
      equipment = catalog
          .where((item) => item['codigo'] != 'CORPORAL')
          .toList();
      exercises = (assessment['catalogo'] as List).cast<Json>();
      declarations = (assessment['ejercicios'] as List).cast<Json>();
    } catch (_) {
      if (mounted) status = AppLocalizations.of(context)?.profileLoadError;
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> save(bool restrictions) async {
    if (busy) return;
    final labels = AppLocalizations.of(context)!;
    setState(() {
      busy = true;
      status = null;
    });
    try {
      if (restrictions) {
        final updated = await widget.repository.trainingAssessment(
          input: {
            'ejercicios': [
              for (final row in declarations)
                {
                  'idEjercicio': row['idEjercicio'],
                  'experiencia': row['experiencia'],
                  'evitar': row['evitar'],
                  'equipo': row['equipo'],
                },
            ],
          },
        );
        if (mounted)
          declarations = (updated['ejercicios'] as List).cast<Json>();
      } else {
        final saved = await widget.repository.trainingPreferences(
          input: preferences,
        );
        if (mounted) preferences = saved;
      }
      if (mounted) status = labels.profileSavedToast;
    } catch (_) {
      if (mounted) status = labels.profileSaveError;
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final draft = preferences;
    return Scaffold(
      appBar: AppBar(title: Text(s.trainingPreferencesTitle)),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            if (busy) const LinearProgressIndicator(),
            if (draft == null && !busy) ...[
              Text(s.profileLoadError),
              TextButton(onPressed: load, child: Text(s.profileRetry)),
            ],
            if (draft != null) ...[
              SwitchListTile(
                title: Text(s.trainingGradual),
                value: draft['inicioGradual'] == true,
                onChanged: busy
                    ? null
                    : (value) => setState(() => draft['inicioGradual'] = value),
              ),
              SwitchListTile(
                title: Text(s.trainingLimitEquipment),
                value: draft['limitarEquipo'] == true,
                onChanged: busy
                    ? null
                    : (value) => setState(() => draft['limitarEquipo'] = value),
              ),
              if (draft['limitarEquipo'] == true)
                for (final item in equipment)
                  CheckboxListTile(
                    title: Text(item['nombre'] as String),
                    value: (draft['equipos'] as List).contains(item['id']),
                    onChanged: busy
                        ? null
                        : (checked) => setState(() {
                            final ids = {...(draft['equipos'] as List)};
                            if (checked == true) {
                              ids.add(item['id']);
                            } else {
                              ids.remove(item['id']);
                            }
                            draft['equipos'] = ids.toList();
                          }),
                  ),
              FilledButton(
                onPressed: busy ? null : () => save(false),
                child: Text(s.trainingSaveEquipment),
              ),
              ExpansionTile(
                title: Text(s.trainingRestrictions),
                children: [
                  for (final exercise in exercises)
                    CheckboxListTile(
                      title: Text(
                        (s.localeName == 'en'
                                ? exercise['nombreEn'] ?? exercise['nombre']
                                : exercise['nombre'])
                            as String,
                      ),
                      value: declarations.any(
                        (row) =>
                            row['idEjercicio'] == exercise['id'] &&
                            row['evitar'] == true,
                      ),
                      onChanged: busy
                          ? null
                          : (checked) => setState(() {
                              final id = exercise['id'];
                              final row = declarations.firstWhere(
                                (entry) => entry['idEjercicio'] == id,
                                orElse: () => {'idEjercicio': id},
                              );
                              if (checked != true &&
                                  row['experiencia'] == null &&
                                  row['equipo'] == null) {
                                declarations.remove(row);
                              } else if (declarations.contains(row)) {
                                row['evitar'] = checked == true;
                              } else if (declarations.length < 150) {
                                declarations.add({...row, 'evitar': true});
                              }
                            }),
                    ),
                  FilledButton(
                    onPressed: busy ? null : () => save(true),
                    child: Text(s.trainingSaveRestrictions),
                  ),
                ],
              ),
            ],
            if (status case final message?)
              Semantics(liveRegion: true, child: Text(message)),
          ],
        ),
      ),
    );
  }
}
