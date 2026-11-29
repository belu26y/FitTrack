import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:http/http.dart' as http;
import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../core/fittrack_theme.dart';
import '../features/auth/auth_repository.dart';
import '../features/auth/auth_screen.dart';
import '../features/auth/session_view_model.dart';
import '../features/catalog/reminders.dart';
import '../features/navigation/main_shell.dart';
import '../features/settings/settings_view_model.dart';
import '../l10n/generated/app_localizations.dart';

class FittrackApp extends StatefulWidget {
  const FittrackApp({
    this.client,
    this.apiUrl = const String.fromEnvironment('FITTRACK_API_URL'),
    this.storage = const FlutterSecureStorage(),
    super.key,
  });

  final http.Client? client;
  final String apiUrl;
  final FlutterSecureStorage storage;

  @override
  State<FittrackApp> createState() => _FittrackAppState();
}

class _FittrackAppState extends State<FittrackApp> {
  final _settings = SettingsViewModel(SharedPreferencesAsync());
  late final _client = widget.client ?? http.Client();
  late final _session = SessionViewModel(
    AuthRepository(FittrackApi(_client, widget.apiUrl)),
    widget.storage,
  );
  late final _changes = Listenable.merge([_settings, _session]);

  @override
  void initState() {
    super.initState();
    _restoreSettings();
    _session.addListener(_updateReminderAccount);
    _session.restore();
  }

  Future<void> _updateReminderAccount() async {
    if (_session.initializing) return;
    if (_session.user == null && _session.issue == LoginIssue.connection) return;
    try {
      await ReminderScheduler.keepAccount(_session.user?.id.toString());
    } catch (_) {
      // Android reminder errors must not interrupt authentication.
    }
  }

  Future<void> _restoreSettings() async {
    try {
      await _settings.restore();
    } catch (_) {
      // The platform defaults remain usable if preferences cannot be read.
    }
  }

  @override
  void dispose() {
    _settings.dispose();
    _session.dispose();
    if (widget.client == null) _client.close();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: _changes,
    builder: (context, child) => MaterialApp(
      title: 'FITTRACK',
      debugShowCheckedModeBanner: false,
      theme: fittrackTheme(Brightness.light),
      darkTheme: fittrackTheme(Brightness.dark),
      themeMode: _settings.themeMode,
      locale: _settings.locale,
      localeListResolutionCallback: (preferred, supported) {
        for (final locale in preferred ?? const <Locale>[]) {
          if (supported.contains(Locale(locale.languageCode))) {
            return Locale(locale.languageCode);
          }
        }
        return const Locale('es');
      },
      localizationsDelegates: [
        ...GlobalMaterialLocalizations.delegates,
        ...AppLocalizations.localizationsDelegates,
      ],
      supportedLocales: AppLocalizations.supportedLocales,
      home: _session.initializing
          ? const Scaffold(body: Center(child: CircularProgressIndicator()))
          : _session.user == null
          ? AuthScreen(_settings, _session)
          : MainShell(
              key: ValueKey(_session.user!.id),
              settings: _settings,
              session: _session,
            ),
    ),
  );
}
