import 'package:material_ui/material_ui.dart';

import '../../l10n/generated/app_localizations.dart';
import 'settings_view_model.dart';

class PreferencesButton extends StatelessWidget {
  const PreferencesButton(this.settings, {this.onTrainingPreferences, super.key});

  final SettingsViewModel settings;
  final VoidCallback? onTrainingPreferences;

  @override
  Widget build(BuildContext context) {
    return IconButton.outlined(
      tooltip: AppLocalizations.of(context)!.settings,
      icon: const Icon(Icons.tune),
      onPressed: () => showDialog<void>(
        context: context,
        builder: (context) => ListenableBuilder(
          listenable: settings,
          builder: (context, _) {
            final strings = AppLocalizations.of(context)!;
            return AlertDialog(
              title: Text(strings.settings),
              content: SingleChildScrollView(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(strings.language),
                    const SizedBox(height: 8),
                    SegmentedButton<String>(
                      segments: const [
                        ButtonSegment(
                          value: 'es',
                          label: Text('ES'),
                          tooltip: 'Español',
                        ),
                        ButtonSegment(
                          value: 'en',
                          label: Text('EN'),
                          tooltip: 'English',
                        ),
                      ],
                      selected: {Localizations.localeOf(context).languageCode},
                      onSelectionChanged: (values) =>
                          settings.setLocale(Locale(values.single)),
                    ),
                    const SizedBox(height: 20),
                    Text(strings.appearance),
                    const SizedBox(height: 8),
                    SegmentedButton<ThemeMode>(
                      direction: Axis.vertical,
                      showSelectedIcon: false,
                      segments: [
                        ButtonSegment(
                          value: ThemeMode.light,
                          label: Text(strings.light),
                        ),
                        ButtonSegment(
                          value: ThemeMode.dark,
                          label: Text(strings.dark),
                        ),
                        ButtonSegment(
                          value: ThemeMode.system,
                          label: Text(strings.system),
                        ),
                      ],
                      selected: {settings.themeMode},
                      onSelectionChanged: (values) =>
                          settings.setThemeMode(values.single),
                    ),
                    if (onTrainingPreferences case final open?) ...[
                      const SizedBox(height: 20),
                      TextButton(
                        onPressed: () {
                          Navigator.pop(context);
                          open();
                        },
                        child: Text(strings.trainingPreferencesTitle),
                      ),
                    ],
                  ],
                ),
              ),
            );
          },
        ),
      ),
    );
  }
}
