import 'package:material_ui/material_ui.dart';

import '../../l10n/generated/app_localizations.dart';
import '../settings/settings_screen.dart';
import '../settings/settings_view_model.dart';

enum _Section {
  home(Icons.home_outlined, Icons.home),
  routines(Icons.view_list_outlined, Icons.view_list),
  workout(Icons.fitness_center_outlined, Icons.fitness_center),
  progress(Icons.insights_outlined, Icons.insights);

  const _Section(this.icon, this.selectedIcon);

  final IconData icon;
  final IconData selectedIcon;

  String title(AppLocalizations strings) => switch (this) {
    home => strings.home,
    routines => strings.routines,
    workout => strings.workout,
    progress => strings.progress,
  };

  String description(AppLocalizations strings) => switch (this) {
    home => strings.homeDescription,
    routines => strings.routinesDescription,
    workout => strings.workoutDescription,
    progress => strings.progressDescription,
  };
}

class MainShell extends StatefulWidget {
  const MainShell({required this.settings, super.key});

  final SettingsViewModel settings;

  @override
  State<MainShell> createState() => _MainShellState();
}

class _MainShellState extends State<MainShell> {
  _Section _section = _Section.home;

  void _select(_Section section) => setState(() => _section = section);

  @override
  Widget build(BuildContext context) {
    final strings = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    final text = theme.textTheme;
    final colors = theme.colorScheme;
    final settings = widget.settings;

    return Scaffold(
      appBar: AppBar(
        title: const Text(
          'FITTRACK',
          style: TextStyle(fontWeight: FontWeight.w800),
        ),
        actions: [
          IconButton(
            tooltip: strings.settings,
            icon: const Icon(Icons.settings_outlined),
            onPressed: () => Navigator.of(context).push<void>(
              MaterialPageRoute(
                builder: (_) => SettingsScreen(settings: settings),
              ),
            ),
          ),
          const SizedBox(width: 8),
        ],
      ),
      body: SafeArea(
        bottom: false,
        child: Center(
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 600),
            child: ListView(
              key: ValueKey(_section),
              padding: const EdgeInsets.fromLTRB(20, 12, 20, 24),
              children: [
                if (_section == _Section.home) ...[
                  DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: const LinearGradient(
                        begin: Alignment.topLeft,
                        end: Alignment.bottomRight,
                        colors: [Color(0xFF15112F), Color(0xFF3B1963)],
                      ),
                      borderRadius: BorderRadius.circular(28),
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(24),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Icon(
                            Icons.fitness_center,
                            size: 32,
                            color: Color(0xFFC4A6FF),
                          ),
                          const SizedBox(height: 20),
                          Semantics(
                            header: true,
                            child: Text(
                              strings.homeTitle,
                              style: text.headlineMedium?.copyWith(
                                color: const Color(0xFFF5F2FF),
                                fontWeight: FontWeight.bold,
                              ),
                            ),
                          ),
                          const SizedBox(height: 10),
                          Text(
                            _section.description(strings),
                            style: text.bodyLarge?.copyWith(
                              color: const Color(0xFFE0D9EF),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 24),
                  Semantics(
                    header: true,
                    child: Text(strings.explore, style: text.titleLarge),
                  ),
                  const SizedBox(height: 8),
                  for (final section in _Section.values.skip(1))
                    Card(
                      child: ListTile(
                        leading: Icon(section.icon, color: colors.primary),
                        title: Text(section.title(strings)),
                        trailing: const Icon(Icons.chevron_right),
                        onTap: () => _select(section),
                      ),
                    ),
                ] else
                  Card(
                    child: Padding(
                      padding: const EdgeInsets.all(24),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Icon(_section.icon, size: 36, color: colors.primary),
                          const SizedBox(height: 20),
                          Semantics(
                            header: true,
                            child: Text(
                              _section.title(strings),
                              style: text.headlineMedium,
                            ),
                          ),
                          const SizedBox(height: 12),
                          Text(
                            _section.description(strings),
                            style: text.bodyLarge,
                          ),
                          const SizedBox(height: 20),
                          Text(
                            strings.pending,
                            style: text.labelLarge?.copyWith(
                              color: colors.primary,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
              ],
            ),
          ),
        ),
      ),
      bottomNavigationBar: NavigationBar(
        selectedIndex: _section.index,
        onDestinationSelected: (index) => _select(_Section.values[index]),
        destinations: [
          for (final section in _Section.values)
            NavigationDestination(
              icon: Icon(section.icon),
              selectedIcon: Icon(section.selectedIcon),
              label: section == _Section.workout
                  ? strings.workoutTab
                  : section.title(strings),
              tooltip: section.title(strings),
            ),
        ],
      ),
    );
  }
}
