import 'package:material_ui/material_ui.dart';

import '../../l10n/generated/app_localizations.dart';
import 'settings_view_model.dart';

class SettingsScreen extends StatelessWidget {
  const SettingsScreen({required this.settings, super.key});

  final SettingsViewModel settings;

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: settings,
    builder: (context, child) => _buildScreen(context),
  );

  Widget _buildScreen(BuildContext context) {
    final strings = AppLocalizations.of(context)!;
    final text = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(title: Text(strings.settings)),
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(20, 12, 20, 24),
          children: [
            Text(strings.settingsDescription, style: text.bodyLarge),
            const SizedBox(height: 20),
            Text(strings.appearance, style: text.titleLarge),
            Card(
              child: RadioGroup<ThemeMode>(
                groupValue: settings.themeMode,
                onChanged: (value) => settings.setThemeMode(value!),
                child: Column(
                  children: [
                    RadioListTile(
                      value: ThemeMode.system,
                      title: Text(strings.system),
                    ),
                    RadioListTile(
                      value: ThemeMode.light,
                      title: Text(strings.light),
                    ),
                    RadioListTile(
                      value: ThemeMode.dark,
                      title: Text(strings.dark),
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 20),
            Text(strings.language, style: text.titleLarge),
            Card(
              child: RadioGroup<String>(
                groupValue: settings.locale?.languageCode ?? 'system',
                onChanged: (value) => settings.setLocale(
                  value == 'system' ? null : Locale(value!),
                ),
                child: Column(
                  children: [
                    RadioListTile(value: 'system', title: Text(strings.system)),
                    const RadioListTile(value: 'es', title: Text('Español')),
                    const RadioListTile(value: 'en', title: Text('English')),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
