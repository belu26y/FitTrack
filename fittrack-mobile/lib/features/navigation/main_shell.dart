import 'archives_screen.dart';
import '../home/evolution_screen.dart';
import '../home/personal_records_screen.dart';
import '../catalog/exercises.dart';
import '../catalog/inbox.dart';
import '../catalog/reminders.dart';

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
import '../profile/training_preferences_screen.dart';

import '../../l10n/generated/app_localizations.dart';
import '../settings/settings_screen.dart';
import '../settings/settings_view_model.dart';
import 'admin_screen.dart';

class MainShell extends StatefulWidget {
  const MainShell({required this.settings, required this.session, super.key});

  final SettingsViewModel settings;
  final SessionViewModel session;

  @override
  State<MainShell> createState() => _MainShellState();
}

class _MainShellState extends State<MainShell> with WidgetsBindingObserver {
  int selected = 0;
  int? shortcut;

  late final training = TrainingRepository(widget.session)
    ..onPlanChanged = syncReminders;
  late final reminders = ReminderScheduler(training)
    ..openWorkout = () {
      if (mounted) openShortcut(2);
    };
  String? reminderLocale;
  late final profile = ProfileViewModel(ProfileRepository(widget.session));

  int unread = 0;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    refreshUnread();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) syncReminders();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final language = AppLocalizations.of(context)!.localeName;
    if (language == reminderLocale) return;
    reminderLocale = language;
    WidgetsBinding.instance.addPostFrameCallback((_) => syncReminders());
  }

  Future<void> syncReminders() async {
    if (!mounted) return;
    try {
      final strings = AppLocalizations.of(context)!;
      await reminders.checkNotificationTap();
      await reminders.initialize();
      await reminders.sync(strings);
    } catch (_) {
      // A failed refresh leaves the previous schedule available.
    }
  }

  Future<void> logout() async {
    try {
      await reminders.clear();
    } catch (_) {
      // Sign-out remains available if Android cannot cancel notifications.
    }
    await widget.session.logout();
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

  void openShortcut(int index) => setState(() => shortcut = index);

  void openPage(Widget page) =>
      Navigator.of(context).push<void>(MaterialPageRoute(builder: (_) => page));

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    reminders.openWorkout = null;
    reminders.close();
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
      strings.progress,
      strings.exercises,
      strings.profile,
    ];
    final icons = [
      Icons.home_outlined,
      Icons.fitness_center,
      Icons.show_chart,
      Icons.sports_gymnastics,
      Icons.person_outline,
    ];
    final options = <(IconData, String, VoidCallback)>[
      (
        Icons.photo_library_outlined,
        strings.albumTitle,
        () => openPage(EvolutionScreen(widget.session)),
      ),
      (
        Icons.emoji_events_outlined,
        strings.recordsTitle,
        () => openPage(PersonalRecordsScreen(training)),
      ),
      (Icons.fitness_center, strings.workoutTab, () => openShortcut(2)),
      (
        Icons.settings_outlined,
        strings.settings,
        () => PreferencesButton.show(
          context,
          widget.settings,
          () => openPage(TrainingPreferencesScreen(profile.repository)),
        ),
      ),
      (Icons.logout, strings.logout, logout),
      (
        Icons.inventory_2_outlined,
        strings.mobileArchives,
        () => openPage(ArchivesScreen(training)),
      ),
    ];
    return Scaffold(
      appBar: AppBar(
        centerTitle: true,
        title: Image.asset(
          'assets/fittrack-monogram.png',
          height: 34,
          semanticLabel: 'FITTRACK',
        ),
        actions: [
          IconButton(
            tooltip: strings.notifications,
            onPressed: () {
              openShortcut(1);
              refreshUnread();
            },
            icon: Badge(
              isLabelVisible: unread > 0,
              label: Text('$unread'),
              child: const Icon(Icons.notifications_outlined),
            ),
          ),
        ],
      ),
      drawer: Drawer(
        child: SafeArea(
          child: ListView(
            children: [
              ListTile(
                title: Image.asset('assets/fittrack-monogram.png', height: 48),
                trailing: CloseButton(
                  onPressed: () => Navigator.of(context).pop(),
                ),
              ),
              ListenableBuilder(
                listenable: profile,
                builder: (context, _) {
                  final photo = profile.photo;
                  return ListTile(
                    leading: CircleAvatar(
                      backgroundImage: photo == null
                          ? null
                          : MemoryImage(photo),
                      child: photo == null
                          ? const Icon(Icons.person_outline)
                          : null,
                    ),
                    title: Text(
                      profile.profile?.name ?? profile.profile?.alias ?? '',
                    ),
                    subtitle: Text(strings.dashboardEyebrow),
                  );
                },
              ),
              const Divider(),
              for (final (icon, label, action) in options)
                Builder(
                  builder: (drawerContext) => ListTile(
                    leading: Icon(
                      icon,
                      color: icon == Icons.logout ? colors.error : null,
                    ),
                    title: Text(label),
                    onTap: () {
                      Navigator.pop(drawerContext);
                      action();
                    },
                  ),
                ),
            ],
          ),
        ),
      ),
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
                if (widget.session.user?.role == 'ADMINISTRADOR')
                  TextButton(
                    onPressed: () => openPage(AdminScreen(training)),
                    child: const Text('FITTRACK Admin'),
                  ),
                if (selected == 0 && shortcut == null)
                  HomeScreen(
                    profile,
                    key: const ValueKey("home"),
                    onProfile: () => select(4),
                    onPlan: () => select(1),
                    onTrain: () => openShortcut(2),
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
                else if (shortcut == 2)
                  WorkoutScreen(
                    training,
                    athleteName: profile.profile?.name,
                    onPlan: () => select(1),
                    onHome: () => select(0),
                  )
                else if (selected == 2 && shortcut == null)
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
                      syncReminders();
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
                else if (selected == 3 && shortcut == null)
                  Exercises(training)
                else if (shortcut == 1)
                  Inbox(
                    training,
                    scheduler: reminders,
                    onProgress: () => select(2),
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
                      onTap: () {
                        select(index);
                        syncReminders();
                      },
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
                        child: Column(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Icon(
                              icons[index],
                              color: selected == index && shortcut == null
                                  ? colors.primary
                                  : null,
                            ),
                            Text(
                              destinations[index],
                              textAlign: TextAlign.center,
                              style: theme.textTheme.labelMedium,
                            ),
                          ],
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
