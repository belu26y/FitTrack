import '../catalog/exercises.dart';
import '../catalog/inbox.dart';

import 'package:material_ui/material_ui.dart';

import '../auth/session_view_model.dart';
import '../home/home_screen.dart';
import '../training/routines_screen.dart';
import '../training/progress_screen.dart';
import '../training/ai_routine_screen.dart';
import '../training/training_repository.dart';
import '../training/workout_screen.dart';
import '../profile/profile_repository.dart';
import '../profile/profile_screen.dart';
import '../profile/profile_view_model.dart';

import '../../l10n/generated/app_localizations.dart';
import '../settings/settings_screen.dart';
import '../settings/settings_view_model.dart';

class MainShell extends StatefulWidget {
  const MainShell({required this.settings, required this.session, super.key});

  final SettingsViewModel settings;
  final SessionViewModel session;

  @override
  State<MainShell> createState() => _MainShellState();
}

class _MainShellState extends State<MainShell> {
  int selected = 0;
  int? shortcut;

  late final training = TrainingRepository(widget.session);
  late final profile = ProfileViewModel(ProfileRepository(widget.session));

  int unread = 0;

  @override
  void initState() {
    super.initState();
    refreshUnread();
  }

  Future<void> refreshUnread() async {
    try {
      final value = await training.object('notificaciones/no-leidas');
      if (mounted) setState(() => unread = value['noLeidas'] as int);
    } catch (_) {
      // The inbox remains available after a badge request fails.
    }
  }

  void select(int index) => setState(() {
    selected = index;
    shortcut = null;
  });

  @override
  void dispose() {
    profile.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final strings = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    final colors = theme.colorScheme;
    final destinations = [
      strings.home,
      strings.routines,
      strings.workoutTab,
      strings.progress,
      strings.profile,
    ];
    return Scaffold(
      body: Stack(
        fit: StackFit.expand,
        children: [
          Align(
            alignment: Alignment.topCenter,
            child: SizedBox(
              height: 620,
              width: double.infinity,
              child: Stack(
                fit: StackFit.expand,
                children: [
                  Image.asset(
                    'assets/gym-background.jpg',
                    fit: BoxFit.cover,
                    alignment: Alignment.topCenter,
                    excludeFromSemantics: true,
                  ),
                  DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: [
                          theme.scaffoldBackgroundColor.withValues(alpha: 0.88),
                          theme.scaffoldBackgroundColor,
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
          SafeArea(
            bottom: false,
            child: ListView(
              key: ValueKey((selected, shortcut)),
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
              children: [
                Wrap(
                  alignment: WrapAlignment.end,
                  crossAxisAlignment: WrapCrossAlignment.center,
                  spacing: 4,
                  children: [
                    TextButton(
                      onPressed: () => setState(() => shortcut = 0),
                      child: Text(strings.exercises),
                    ),
                    TextButton(
                      onPressed: () {
                        setState(() => shortcut = 1);
                        refreshUnread();
                      },
                      child: Text(
                        unread == 0
                            ? strings.notifications
                            : "${strings.notifications} ($unread)",
                      ),
                    ),
                    PreferencesButton(widget.settings),
                    OutlinedButton(
                      onPressed: widget.session.logout,
                      child: Text(strings.logout),
                    ),
                  ],
                ),
                const SizedBox(height: 20),
                if (selected == 0 && shortcut == null)
                  HomeScreen(
                    profile,
                    key: const ValueKey("home"),
                    onProfile: () => select(4),
                    onPlan: () => select(1),
                    onTrain: () => select(2),
                  )
                else if (selected == 1 && shortcut == null)
                  RoutinesScreen(
                    training,
                    onAi: (context) => Navigator.of(context).push<bool>(
                      MaterialPageRoute(
                        builder: (_) => AiRoutineScreen(
                          training,
                          onProfile: () async {
                            await Navigator.of(context).push<void>(
                              MaterialPageRoute(
                                builder: (profileContext) => Scaffold(
                                  body: SafeArea(
                                    child: ListView(
                                      padding: const EdgeInsets.all(16),
                                      children: [
                                        ProfileScreen(
                                          profile,
                                          onBack: () =>
                                              Navigator.pop(profileContext),
                                          onSaved: (_) =>
                                              Navigator.pop(profileContext),
                                        ),
                                      ],
                                    ),
                                  ),
                                ),
                              ),
                            );
                          },
                        ),
                      ),
                    ),
                  )
                else if (selected == 2 && shortcut == null)
                  WorkoutScreen(
                    training,
                    onPlan: () => select(1),
                    onHome: () => select(0),
                  )
                else if (selected == 3 && shortcut == null)
                  ProgressScreen(training)
                else if (selected == 4 && shortcut == null)
                  ProfileScreen(
                    profile,
                    key: const ValueKey("profile"),
                    onBack: () {
                      profile.defer();
                      select(0);
                    },
                    onSaved: (saved) {
                      select(0);
                      ScaffoldMessenger.of(context).showSnackBar(
                        SnackBar(
                          content: Text(
                            saved.complete
                                ? strings.profileSavedToast
                                : strings.profileSavedIncomplete,
                          ),
                        ),
                      );
                    },
                  )
                else if (shortcut == 0)
                  Exercises(training)
                else if (shortcut == 1)
                  Inbox(
                    training,
                    onProgress: () => select(3),
                    onChanged: refreshUnread,
                  ),
              ],
            ),
          ),
        ],
      ),
      bottomNavigationBar: Material(
        color: colors.surface,
        child: SafeArea(
          top: false,
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              for (var index = 0; index < destinations.length; index++)
                Expanded(
                  child: Semantics(
                    selected: shortcut == null && selected == index,
                    child: InkWell(
                      onTap: () => setState(() {
                        selected = index;
                        shortcut = null;
                      }),
                      child: Container(
                        constraints: const BoxConstraints(minHeight: 48),

                        padding: const EdgeInsets.symmetric(
                          horizontal: 2,
                          vertical: 12,
                        ),
                        decoration: shortcut == null && selected == index
                            ? BoxDecoration(
                                color: colors.surfaceContainerHighest,
                                border: Border(
                                  bottom: BorderSide(
                                    color: colors.primary,
                                    width: 3,
                                  ),
                                ),
                              )
                            : null,
                        child: Center(
                          heightFactor: 1,
                          child: Text(
                            destinations[index],
                            textAlign: TextAlign.center,
                            style: theme.textTheme.labelMedium,
                          ),
                        ),
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}
