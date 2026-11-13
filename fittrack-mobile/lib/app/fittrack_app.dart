import 'package:material_ui/material_ui.dart';

import '../core/fittrack_theme.dart';
import '../features/navigation/main_shell.dart';
import '../features/settings/settings_view_model.dart';
import '../l10n/generated/app_localizations.dart';

class FittrackApp extends StatefulWidget {
  const FittrackApp({super.key});

  @override
  State<FittrackApp> createState() => _FittrackAppState();
}

class _FittrackAppState extends State<FittrackApp> {
  final _settings = SettingsViewModel();

  @override
  void dispose() {
    _settings.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: _settings,
      builder: (context, child) => MaterialApp(
        title: 'FITTRACK',
        debugShowCheckedModeBanner: false,
        theme: fittrackTheme(Brightness.light),
        darkTheme: fittrackTheme(Brightness.dark),
        themeMode: _settings.themeMode,
        locale: _settings.locale,
        localizationsDelegates: [
          ...GlobalMaterialLocalizations.delegates,
          ...AppLocalizations.localizationsDelegates,
        ],
        supportedLocales: AppLocalizations.supportedLocales,
        home: child,
      ),
      child: MainShell(settings: _settings),
    );
  }
}
