import 'dart:async';

import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../l10n/generated/app_localizations.dart';
import '../auth/auth_repository.dart';
import '../profile/profile_repository.dart';
import 'routines_screen.dart';
import 'training_repository.dart';
import 'workout_screen.dart';

class AiRoutineScreen extends StatefulWidget {
  const AiRoutineScreen(this.repository, {required this.onProfile, super.key});

  final TrainingRepository repository;
  final Future<void> Function() onProfile;

  @override
  State<AiRoutineScreen> createState() => _AiRoutineScreenState();
}

class _AiRoutineScreenState extends State<AiRoutineScreen> {
  Json? profile, proposal;
  List<Json> catalog = [], objectives = [];
  final groups = <int>{};
  int? goal;
  List<String> missingProfile = [];
  bool busy = false, ready = false, loading = true, blocked = false;
  bool generationError = false;
  bool preparing = false;
  int preparation = 0;
  int? error;
  int minutes = 45;
  String? habitualPlace, place, energy;
  bool profilePending = false;

  String text(String es, String en) =>
      Localizations.localeOf(context).languageCode == 'en' ? en : es;

  Future<Json?> optionalTrainingProfile() async {
    try {
      return await ProfileRepository(widget.repository.session)
          .trainingProfile();
    } on ApiFailure {
      return null;
    }
  }

  String? requestedLevel;

  @override
  void initState() {
    super.initState();
    load();
  }

  Future<void> load() async {
    setState(() {
      loading = true;
      error = null;
      blocked = false;
      ready = false;
    });
    try {
      final (context, metadata, activeGoals, advancedProfile) = await (
        widget.repository.aiContext(),
        widget.repository.object('ejercicios/metadata'),
        ProfileRepository(widget.repository.session).goals(),
        optionalTrainingProfile(),
      ).wait;
      if (!mounted) return;
      profile = context;
      profilePending = advancedProfile?['pendiente'] == true;
      final trainingProfile = advancedProfile?['configuracion'] as Json?;
      if (trainingProfile != null) {
        habitualPlace = trainingProfile['lugar'] as String?;
        place = habitualPlace == 'AMBOS' ? null : habitualPlace;
        final today = DateTime.now();
        final monday = today
            .subtract(Duration(days: today.weekday - 1))
            .toIso8601String()
            .substring(0, 10);
        const days = [
          'MONDAY',
          'TUESDAY',
          'WEDNESDAY',
          'THURSDAY',
          'FRIDAY',
          'SATURDAY',
          'SUNDAY',
        ];
        final schedule = trainingProfile['flexible'] == true
            ? (trainingProfile['semanas'] as Json)[monday] as Json?
            : trainingProfile['habitual'] as Json?;
        minutes = schedule?[days[today.weekday - 1]] as int? ?? minutes;
      }
      catalog = (metadata['grupos'] as List).cast<Json>();
      objectives = [
        for (final goal in activeGoals) {'id': goal.id, 'nombre': goal.name},
      ];
      final initial = (context['objetivos'] as List).cast<Json>();
      missingProfile = (context['faltantes'] as List? ?? [])
          .whereType<String>()
          .toList();
      goal ??= initial
          .map((g) => g['idObjetivo'] as int)
          .where((id) => objectives.any((g) => g['id'] == id))
          .firstOrNull;
      blocked =
          profilePending ||
          missingProfile.isNotEmpty ||
          context['experiencia'] == null;
      if (!blocked) unawaited(prepare());
    } on ParallelWaitError catch (failure) {
      final errors =
          failure.errors
              as (AsyncError?, AsyncError?, AsyncError?, AsyncError?);
      final cause =
          errors.$1?.error ??
          errors.$2?.error ??
          errors.$3?.error ??
          errors.$4?.error;
      blocked = cause is ApiFailure && cause.status == 409;
      error = blocked ? null : 0;
    } catch (_) {
      error = 0;
    } finally {
      if (mounted) setState(() => loading = false);
    }
  }

  Future<void> prepare() async {
    if (preparing || !mounted) return;
    final run = ++preparation;
    setState(() {
      preparing = true;
      ready = false;
      error = null;
    });
    unawaited(widget.repository.wakeAi());
    try {
      await (() async {
        while (mounted && preparing && run == preparation) {
          try {
            final health = await widget.repository.aiHealth();
            if (!mounted || !preparing || run != preparation) return;
            if (health['estado'] != 'OK') throw const ApiFailure(502);
            setState(() => ready = true);
            return;
          } on ApiFailure catch (failure) {
            if (!const {0, 429, 503, 504}.contains(failure.status)) rethrow;
          } on TimeoutException {
            // Spring may still be starting.
          }
          await Future<void>.delayed(const Duration(seconds: 4));
        }
      })().timeout(const Duration(minutes: 2));
    } on ApiFailure catch (failure) {
      if (mounted) setState(() => error = failure.status);
    } on TimeoutException {
      if (mounted) setState(() => error = 503);
    } catch (_) {
      if (mounted) setState(() => error = 0);
    } finally {
      if (mounted) setState(() => preparing = false);
    }
  }

  Future<void> perform(
    Future<void> Function() action, {
    bool generating = false,
  }) async {
    if (busy) return;
    setState(() {
      busy = true;
      error = null;
      generationError = generating;
    });
    try {
      await action();
    } on ApiFailure catch (failure) {
      if (mounted) setState(() => error = failure.status);
    } catch (_) {
      if (mounted) setState(() => error = 0);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> edit(Json result, Json routine) async {
    final saved = await Navigator.of(context).push<bool>(
      MaterialPageRoute(
        builder: (_) => RoutineEditor(
          widget.repository,
          null,
          proposal: routine,
          saveProposal: (body) =>
              widget.repository.saveProposal(result['id'] as int, body),
        ),
      ),
    );
    if (!mounted || saved != true) return;
    final s = AppLocalizations.of(context)!;
    ScaffoldMessenger.of(context)
        .showSnackBar(SnackBar(content: Text(s.iaSaved)));
    Navigator.pop(context, true);
  }

  Future<void> generate() => perform(() async {
    final s = AppLocalizations.of(context)!;
    final acknowledged = <int>[];
    if (groups.isNotEmpty) {
      final notices = await widget.repository.yesterdayNotices(groups.toList());
      for (final notice in notices) {
        if (!mounted) return;
        final sessionId = notice['sesion'] as int?;
        final message = switch (notice['estado']) {
          'COMPLETADO' => s.iaYesterdayCompleted,
          'PROGRAMADO' => s.iaYesterdayPlanned,
          'INCOMPLETO' => s.iaYesterdayIncomplete,
          _ => null,
        };
        if (message == null) continue;
        final groupIds = (notice['grupos'] as List? ?? []).toSet();
        final muscles = catalog
            .where((item) => groupIds.contains(item['id']))
            .map((item) => item['nombre'])
            .whereType<String>()
            .join(', ');
        final choice = await showDialog<bool>(
          context: context,
          builder: (dialog) => AlertDialog(
            content: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [Text(message), if (muscles.isNotEmpty) Text(muscles)],
            ),
            actions: [
              if (sessionId != null)
                TextButton(
                  onPressed: () => Navigator.pop(dialog, false),
                  child: Text(s.iaResumeYesterday),
                ),
              TextButton(
                onPressed: () => Navigator.pop(dialog, true),
                child: Text(
                  sessionId == null ? s.iaContinue : s.iaSkipYesterday,
                ),
              ),
            ],
          ),
        );
        if (!mounted || choice == null) return;
        if (sessionId != null && !choice) {
          await Navigator.of(context).push<void>(
            MaterialPageRoute(
              builder: (route) => Scaffold(
                appBar: AppBar(),
                body: SafeArea(
                  child: ListView(
                    padding: const EdgeInsets.all(16),
                    children: [
                      WorkoutScreen(
                        widget.repository,
                        resumeSessionId: sessionId,
                        onPlan: () => Navigator.pop(route),
                        onHome: () => Navigator.pop(route),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          );
          return;
        }
        if (sessionId != null) acknowledged.add(sessionId);
      }
    }
    final value = await widget.repository.generateAutomatic(
      goal!,
      groups.toList(),
      minutes,
      requestedLevel ?? profile!['experiencia'] as String,
      acknowledged,
      place: place,
      energy: energy,
    );
    final days = value['dias'];
    if (days is! List || days.isEmpty || days.first is! Json)
      throw const ApiFailure(502);
    if (mounted) proposal = value;
  }, generating: true);

  String goalName(AppLocalizations s, Object? value) => switch (value) {
    'GANAR_MASA_MUSCULAR' => s.profilegoals_GANAR_MASA_MUSCULAR,
    'AUMENTAR_FUERZA' => s.profilegoals_AUMENTAR_FUERZA,
    'PERDER_PESO' => s.profilegoals_PERDER_PESO,
    'MEJORAR_CONDICION' => s.profilegoals_MEJORAR_CONDICION,
    'MANTENER_ACTIVIDAD' => s.profilegoals_MANTENER_ACTIVIDAD,
    _ => value as String,
  };

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final result = proposal;
    final routine = result == null
        ? null
        : (result['dias'] as List).first as Json;
    final dosage = result?['dosificacion'] as Map? ?? const {};
    final exerciseReasons =
        result?['explicacionesEjercicios'] as Map? ?? const {};
    final reasonLabels = {
      'NIVEL_GRUPOS_COMPATIBLES': s.iaExerciseWhyCompatible,
      'EQUIPO_DISPONIBLE': s.iaExerciseWhyEquipment,
      'DECLARACION_O_VARIANTE': s.iaExerciseWhyDeclaration,
      'PRIORIDAD_MODELO': s.iaExerciseWhyPriority,
      'DESEMPENO_COMPARABLE_SIN_SUBIR_KG': s.iaExerciseWhyComparable,
      'PUNTO_INICIAL_SIN_EVIDENCIA_SUFICIENTE': s.iaExerciseWhyStartingPoint,
      'EJERCICIO_NO_PROBADO': s.iaExerciseWhyUntried,
      'EXPOSICION_RECIENTE': s.iaExerciseWhyRecent,
      'INICIO_GRADUAL': s.iaExerciseWhyGradual,
    };
    List<String> reasonsFor(Object? id) {
      final codes = exerciseReasons[id.toString()];
      if (codes is! List) return const [];
      return codes
          .map((code) => reasonLabels[code])
          .whereType<String>()
          .toList();
    }

    final evaluation = result?['evaluacionFisica'] as Map?;
    final hasHistory =
        (evaluation?['seriesHistoricasConsultadas'] as int? ?? 0) > 0 ||
        (evaluation?['exposicionesConsultadas'] as int? ?? 0) > 0;
    final english = Localizations.localeOf(context).languageCode == 'en';
    final reasons = {
      for (final entry in dosage.values.whereType<Json>())
        ...(entry['motivos'] as List? ?? const []),
      ...(result?['motivos'] as List? ?? const []),
    };
    String levelLabel(Object? level) => switch (level) {
      'PRINCIPIANTE' => s.profilelevels_PRINCIPIANTE,
      'INTERMEDIO' => s.profilelevels_INTERMEDIO,
      'AVANZADO' => s.profilelevels_AVANZADO,
      _ => '',
    };
    return PopScope(
      canPop: !busy,
      child: Scaffold(
        appBar: AppBar(title: Text(s.iaTitle)),
        body: SafeArea(
          child: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              if (routine == null) ...[
                Text(s.iaSubtitle),
                const SizedBox(height: 16),
              ],
              if (loading || busy) const LinearProgressIndicator(),
              if (blocked)
                FittrackPanel(
                  child: Column(
                    children: [
                      Text(
                        missingProfile.isEmpty
                            ? s.iaGoalsRequired
                            : s.iaProfileRequired,
                      ),
                      for (final field in missingProfile)
                        Text(switch (field) {
                          'fechaNacimiento' => s.profilefields_fechaNacimiento,
                          'pesoKg' => s.profilefields_pesoKg,
                          'estaturaCm' => s.profilefields_estaturaCm,
                          'genero' => s.iaDeclaredGender,
                          'nivelExperiencia' =>
                            s.profilefields_nivelExperiencia,
                          _ => '',
                        }),
                      TextButton(
                        onPressed: () async {
                          await widget.onProfile();
                          if (mounted) await load();
                        },
                        child: Text(s.iaGoProfile),
                      ),
                    ],
                  ),
                )
              else if (!loading && profile == null)
                loadFailure(s)
              else if (!loading && routine == null) ...[
                FittrackPanel(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        s.iaProfile,
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      DropdownButtonFormField<String>(
                        key: const ValueKey("ia-level"),
                        initialValue:
                            requestedLevel ??
                            profile?['experiencia'] as String?,
                        decoration: InputDecoration(labelText: s.iaLevel),
                        items: [
                          for (final level in [
                            'PRINCIPIANTE',
                            'INTERMEDIO',
                            'AVANZADO',
                          ])
                            DropdownMenuItem(
                              value: level,
                              child: Text(levelLabel(level)),
                            ),
                        ],
                        onChanged: busy
                            ? null
                            : (level) => setState(() => requestedLevel = level),
                      ),
                      if (profile?['disponibilidad'] case final int days)
                        Text('${s.iaAvailability}: ${s.profileDays(days)}'),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                FittrackPanel(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(
                        s.iaPreferences,
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      Text(s.iaGoal),
                      Wrap(
                        spacing: 8,
                        children: [
                          for (final item in objectives)
                            ChoiceChip(
                              label: Text(goalName(s, item['nombre'])),
                              selected: goal == item['id'],
                              onSelected: busy
                                  ? null
                                  : (selected) {
                                      setState(() {
                                        if (selected) goal = item['id'] as int;
                                      });
                                    },
                            ),
                        ],
                      ),
                      Text(s.iaGroups),
                      chips(
                        catalog,
                        groups,
                        15,
                        (item) => item['nombre'] as String,
                      ),
                      DropdownButtonFormField<int>(
                        initialValue: minutes,
                        decoration: InputDecoration(labelText: s.iaDuration),
                        items: [
                          for (final option in {
                            20,
                            30,
                            45,
                            60,
                            75,
                            90,
                            120,
                            180,
                            minutes,
                          }.toList()..sort())
                            DropdownMenuItem(
                              value: option,
                              child: Text('$option min'),
                            ),
                        ],
                        onChanged: busy
                            ? null
                            : (value) => setState(() => minutes = value!),
                      ),
                      if (habitualPlace != null)
                        DropdownButtonFormField<String>(
                          initialValue: place,
                          decoration: InputDecoration(
                            labelText: text(
                              'Lugar de esta sesión',
                              'Location for this session',
                            ),
                          ),
                          items: [
                            if (habitualPlace != 'GIMNASIO')
                              DropdownMenuItem(
                                value: 'CASA',
                                child: Text(text('Casa', 'Home')),
                              ),
                            if (habitualPlace != 'CASA')
                              DropdownMenuItem(
                                value: 'GIMNASIO',
                                child: Text(text('Gimnasio', 'Gym')),
                              ),
                          ],
                          onChanged: busy
                              ? null
                              : (value) => setState(() => place = value),
                        ),
                      DropdownButtonFormField<String>(
                        initialValue: energy,
                        decoration: InputDecoration(
                          labelText: text(
                            'Energía de hoy (opcional)',
                            'Energy today (optional)',
                          ),
                        ),
                        items: [
                          DropdownMenuItem(
                            value: '',
                            child: Text(text('Sin respuesta', 'No answer')),
                          ),
                          DropdownMenuItem(
                            value: 'CON_ENERGIA',
                            child: Text(text('Con energía', 'Energized')),
                          ),
                          DropdownMenuItem(
                            value: 'NORMAL',
                            child: Text(text('Normal', 'Normal')),
                          ),
                          DropdownMenuItem(
                            value: 'MENOS_ENERGIA',
                            child: Text(text('Menos energía', 'Lower energy')),
                          ),
                        ],
                        onChanged: busy
                            ? null
                            : (value) => setState(
                                () => energy = value == '' ? null : value,
                              ),
                      ),
                      const SizedBox(height: 12),
                      FilledButton(
                        onPressed:
                            busy ||
                                !ready ||
                                goal == null ||
                                (habitualPlace != null && place == null)
                            ? null
                            : generate,
                        child: Text(busy ? s.iaGenerating : s.iaGenerate),
                      ),
                    ],
                  ),
                ),
                if (preparing)
                  Semantics(liveRegion: true, child: Text(s.iaPreparing))
                else if (!ready)
                  loadFailure(s, onRetry: prepare),
              ] else if (routine != null && result != null)
                FittrackPanel(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Text(
                        s.iaResult,
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      Text(routine['nombre'] as String),
                      Text(
                        s.iaEstimated(
                          result['minutosEstimados'],
                          (result['perfilAplicado'] as Json?)?['minutos']
                                  as int? ??
                              minutes,
                        ),
                      ),
                      if (result['perfilAplicado'] != null)
                        Text(
                          text(
                            'Usamos el tiempo y el equipamiento del lugar elegido.',
                            'We used the available time and equipment at your selected location.',
                          ),
                        ),
                      for (final exercise
                          in (routine['ejercicios'] as List).cast<Json>())
                        FittrackPanel(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                (english
                                        ? exercise['nombreEn'] ??
                                              exercise['nombre']
                                        : exercise['nombre'])
                                    as String,
                                style: Theme.of(context).textTheme.titleMedium,
                              ),
                              Text(
                                s.iaExerciseDose(
                                  exercise['series'],
                                  exercise['repsMin'],
                                  exercise['repsMax'],
                                  exercise['descanso'],
                                ),
                              ),
                              if (reasonsFor(exercise['idEjercicio'])
                                  case final labels when labels.isNotEmpty)
                                ExpansionTile(
                                  tilePadding: EdgeInsets.zero,
                                  title: Text(s.iaExerciseWhyTitle),
                                  expandedCrossAxisAlignment:
                                      CrossAxisAlignment.start,
                                  children: [
                                    for (final label in labels)
                                      Padding(
                                        padding: const EdgeInsets.only(
                                          bottom: 8,
                                        ),
                                        child: Text(label),
                                      ),
                                  ],
                                ),
                              if ((result['ajustesEstatura']
                                      as Map?)?[exercise['idEjercicio']
                                      .toString()]
                                  case final Map adjustment) ...[
                                Text(
                                  adjustment[english ? 'en' : 'es'] as String,
                                ),
                                TextButton(
                                  onPressed: busy
                                      ? null
                                      : () => edit(result, routine),
                                  child: Text(s.iaHeightAlternative),
                                ),
                              ],
                            ],
                          ),
                        ),
                      const SizedBox(height: 16),
                      Text(
                        s.iaContextTitle,
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                      Text(
                        s.iaPersonalization(
                          objectives
                              .where((item) => goal == item['id'])
                              .map((item) => goalName(s, item['nombre']))
                              .join(', '),
                          levelLabel(
                            evaluation?['nivelAplicado'] ??
                                requestedLevel ??
                                profile?['experiencia'],
                          ),
                          minutes,
                        ),
                      ),
                      if (evaluation != null) ...[
                        Text(s.iaReviewedMeasurements),
                        Text(hasHistory ? s.iaHistoryReviewed : s.iaNoHistory),
                      ],
                      if (evaluation?['equipoLimitado'] == true ||
                          reasons.contains('EQUIPO_DISPONIBLE'))
                        Text(s.iaUsedEquipment),
                      if (reasons.contains('ESTATURA_FUERA_RANGO_DOCUMENTADO'))
                        Text(s.iaUsedHeightRange),
                      if (reasons.contains('ESTATURA_SUPERA_LIMITE_EQUIPO'))
                        Text(s.iaUsedHeightSafetyLimit),
                      if (reasons.contains('PESO_SUPERA_LIMITE_EQUIPO'))
                        Text(s.iaUsedWeightLimit),
                      if (reasons.contains('DESEMPENO_COMPARABLE_SIN_SUBIR_KG'))
                        Text(s.iaUsedComparableHistory),
                      if (reasons.contains('EXPOSICION_RECIENTE'))
                        Text(s.iaUsedRecentTraining),
                      if ((result['cantidadGenerada'] as int) <
                          (result['cantidadSolicitada'] as int))
                        Text(
                          s.iaPartialDescription(
                            result['cantidadGenerada'],
                            result['cantidadSolicitada'],
                          ),
                        ),
                      if (result['gruposSinCobertura'] case final List missing
                          when missing.isNotEmpty)
                        Text(s.iaMissingGroups(missing.join(', '))),
                      Text(s.iaGuidance),
                      FilledButton(
                        onPressed: busy ? null : () => edit(result, routine),
                        child: Text(s.iaReviewAndSave),
                      ),
                      TextButton(
                        onPressed: busy
                            ? null
                            : () async {
                                if (!await confirm(context, s.iaDiscard) ||
                                    !mounted) {
                                  return;
                                }
                                await perform(() async {
                                  await widget.repository.discardProposal(
                                    result['id'] as int,
                                  );
                                  if (mounted) proposal = null;
                                });
                              },
                        child: Text(s.iaDiscard),
                      ),
                    ],
                  ),
                ),
              if (error != null && ready)
                Semantics(
                  liveRegion: true,
                  child: Text(
                    generationError
                        ? switch (error) {
                            503 || 504 => s.iaUnavailable,
                            502 => s.iaInvalid,
                            422 => s.iaNoProposal,
                            _ => s.iaActionError,
                          }
                        : s.iaActionError,
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }

  Widget loadFailure(AppLocalizations s, {VoidCallback? onRetry}) => Column(
    children: [
      Text(error == 503 || error == 504 ? s.iaUnavailable : s.iaPrepareError),
      if (error != 401 && error != 403)
        TextButton(onPressed: onRetry ?? load, child: Text(s.profileRetry)),
    ],
  );

  Widget chips(
    List<Json> items,
    Set<int> selection,
    int limit,
    String Function(Json) label,
  ) => Wrap(
    spacing: 8,
    children: [
      for (final item in items)
        FilterChip(
          label: Text(label(item)),
          selected: selection.contains(item['id']),
          onSelected:
              busy ||
                  (!selection.contains(item['id']) && selection.length >= limit)
              ? null
              : (selected) => setState(() {
                  final id = item['id'] as int;
                  if (selected) {
                    selection.add(id);
                  } else {
                    selection.remove(id);
                  }
                }),
        ),
    ],
  );
}
