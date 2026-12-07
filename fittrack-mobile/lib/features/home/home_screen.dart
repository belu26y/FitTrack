import 'package:flutter_svg/flutter_svg.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../core/muscle_icon.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../profile/profile_view_model.dart';
import '../training/training_repository.dart';
import 'constancy_screen.dart';
import 'evolution_screen.dart';
import 'personal_records_screen.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen(
    this.profile, {
    required this.onProfile,
    required this.onPlan,
    required this.onTrain,
    super.key,
  });

  final ProfileViewModel profile;
  final VoidCallback onProfile, onPlan, onTrain;

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  late Future<TrainingToday> today;
  late Future<List<Json>> records;
  bool continuing = false;

  @override
  void initState() {
    super.initState();
    today = widget.profile.repository.today();
    records = TrainingRepository(widget.profile.repository.session)
        .personalRecords();
    loadSession();
    widget.profile.load();
    widget.profile.loadPhoto();
  }

  Future<void> loadSession() async {
    try {
      final result = await widget.profile.repository.hasSession();
      if (mounted) setState(() => continuing = result);
    } catch (_) {
      // Today's plan remains available if the session check fails.
    }
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: widget.profile,
    builder: (context, _) {
      final s = AppLocalizations.of(context)!;
      final theme = Theme.of(context);
      final model = widget.profile;
      final profile = model.profile;
      final photo = model.photo;
      final name =
          [
            profile?.name,
            profile?.alias,
            profile?.email.split('@').first,
            model.repository.session.user?.email.split('@').first,
          ].whereType<String>().firstWhere(
            (name) => name.isNotEmpty,
            orElse: () => '',
          );
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            s.dashboardEyebrow,
            style: theme.textTheme.labelLarge?.copyWith(
              color: theme.colorScheme.primary,
            ),
          ),
          Row(
            children: [
              Expanded(
                child: Text(
                  s.flowHello(name),
                  style: theme.textTheme.headlineMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
              const SizedBox(width: 12),
              CircleAvatar(
                radius: 27,
                backgroundImage: photo == null ? null : MemoryImage(photo),
                child: photo == null
                    ? Text(name.characters.take(1).toString().toUpperCase())
                    : null,
              ),
            ],
          ),
          Text(s.intro),
          if (model.repository.session.user != null)
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton.icon(
                onPressed: () => Navigator.of(context).push<void>(
                  MaterialPageRoute(
                    builder: (_) => EvolutionScreen(model.repository.session),
                  ),
                ),
                icon: const Icon(Icons.photo_library_outlined),
                label: Text(s.evolutionTitle),
              ),
            ),
          FutureBuilder<List<Json>>(
            future: records,
            builder: (context, snapshot) {
              void open() => Navigator.of(context).push<void>(
                MaterialPageRoute(
                  builder: (_) => PersonalRecordsScreen(
                    TrainingRepository(model.repository.session),
                  ),
                ),
              );
              final recent = snapshot.data?.firstOrNull;
              return Card(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    ListTile(
                      leading: const Icon(Icons.emoji_events_outlined),
                      title: Text(s.recordsTitle),
                      subtitle: snapshot.hasData && recent == null
                          ? Text(s.recordsEmpty)
                          : null,
                      trailing: const Icon(Icons.chevron_right),
                      onTap: open,
                    ),
                    if (recent != null) PersonalRecordTile(recent, onTap: open),
                  ],
                ),
              );
            },
          ),
          const SizedBox(height: 20),
          if (model.failed) ...[
            Text(s.profileLoadError),
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton(
                onPressed: model.load,
                child: Text(s.profileRetry),
              ),
            ),
          ] else if (profile == null)
            Semantics(liveRegion: true, child: Text(s.profileLoading))
          else if (!profile.complete && !model.deferred) ...[
            FittrackPanel(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(s.profileInviteTitle, style: theme.textTheme.titleLarge),
                  const SizedBox(height: 8),
                  Text(s.profileInviteDescription),
                  const SizedBox(height: 12),
                  Wrap(
                    spacing: 8,
                    children: [
                      FilledButton(
                        onPressed: widget.onProfile,
                        child: Text(s.profileComplete),
                      ),
                      TextButton(
                        onPressed: model.defer,
                        child: Text(s.profileLater),
                      ),
                    ],
                  ),
                ],
              ),
            ),
            const SizedBox(height: 20),
          ],
          FutureBuilder<TrainingToday>(
            future: today,
            builder: (context, snapshot) {
              final training = snapshot.data;
              final region = training?.region ?? 'full';
              final exercises =
                  training?.exercises(s.localeName) ?? const <String>[];
              return FittrackPanel(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    DecoratedBox(
                      decoration: BoxDecoration(
                        borderRadius: BorderRadius.circular(28),
                        gradient: LinearGradient(
                          colors: [
                            theme.colorScheme.surfaceContainerHighest,
                            theme.colorScheme.surface,
                          ],
                        ),
                      ),
                      child: SvgPicture.asset(
                        'assets/training/$region.svg',
                        height: 190,
                        semanticsLabel: switch (region) {
                          'upper' => s.region_upper,
                          'lower' => s.region_lower,
                          _ => s.region_full,
                        },
                      ),
                    ),
                    const SizedBox(height: 20),
                    Row(
                      children: [
                        if (profile != null &&
                            !profile.complete &&
                            model.deferred) ...[
                          const SizedBox(width: 8),
                          Flexible(
                            child: TextButton(
                              onPressed: widget.onProfile,
                              child: Text(s.profileComplete),
                            ),
                          ),
                        ],
                      ],
                    ),
                    const SizedBox(height: 12),
                    Text(s.today, style: theme.textTheme.titleLarge),
                    const SizedBox(height: 8),
                    if (snapshot.hasError) ...[
                      Text(s.flowLoadError),
                      Align(
                        alignment: Alignment.centerLeft,
                        child: TextButton(
                          onPressed: () => setState(() {
                            today = widget.profile.repository.today();
                          }),
                          child: Text(s.profileRetry),
                        ),
                      ),
                    ] else if (training == null)
                      Semantics(liveRegion: true, child: Text(s.loadingToday))
                    else ...[
                      TextButton.icon(
                        onPressed: () => Navigator.of(context).push<void>(
                          MaterialPageRoute(
                            builder: (_) => ConstancyScreen(
                              TrainingRepository(model.repository.session),
                            ),
                          ),
                        ),
                        icon: Icon(
                          Icons.local_fire_department,
                          color: training.streak > 0
                              ? theme.colorScheme.primary
                              : theme.colorScheme.onSurfaceVariant,
                        ),
                        label: Text('${s.streakCurrent} · ${training.streak}'),
                      ),
                      if (training.state != 'RUTINA')
                        Text(switch (training.state) {
                          'COMPLETADO' => s.trainRoutineComplete,
                          'DESCANSO' => s.today_DESCANSO,
                          _ => s.today_SIN_PLAN,
                        }, style: theme.textTheme.titleMedium),
                      if (training.name case final name?) ...[
                        Text(name, style: theme.textTheme.titleLarge),
                        if (training.muscles case final muscles?) Text(muscles),
                        if (training.muscleGroups.isNotEmpty)
                          Wrap(
                            spacing: 8,
                            children: [
                              for (final group in training.muscleGroups)
                                Chip(
                                  avatar: MuscleIcon(group['codigo']),
                                  label: Text(group['nombre'] as String),
                                ),
                            ],
                          ),
                        Text(
                          [
                            s.flowExerciseCount(exercises.length.toString()),
                            if (training.minutes case final minutes?)
                              s.flowEstimatedMinutes(minutes.toString()),
                          ].join(' · '),
                        ),
                        for (final exercise in exercises) Text('• $exercise'),
                      ],
                      const SizedBox(height: 12),
                      if (training.state != 'COMPLETADO')
                        Align(
                          alignment: Alignment.centerLeft,
                          child: FilledButton(
                            onPressed: continuing || training.name != null
                                ? widget.onTrain
                                : widget.onPlan,
                            child: Text(
                              continuing
                                  ? s.trainingContinue
                                  : training.name != null
                                  ? s.flowStart
                                  : s.flowPlanTraining,
                            ),
                          ),
                        ),
                    ],
                  ],
                ),
              );
            },
          ),
          const SizedBox(height: 24),
          Text('FitTrack', style: theme.textTheme.titleMedium),
          Text(s.dashboardFooter),
        ],
      );
    },
  );
}
