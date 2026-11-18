import 'package:material_ui/material_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

class SettingsViewModel extends ChangeNotifier {
  SettingsViewModel(this._preferences);

  final SharedPreferencesAsync _preferences;
  ThemeMode themeMode = ThemeMode.system;
  Locale? locale;

  Future<void> restore() async {
    themeMode = switch (await _preferences.getString('fittrack.theme')) {
      'light' => ThemeMode.light,
      'dark' => ThemeMode.dark,
      _ => ThemeMode.system,
    };
    final language = await _preferences.getString('fittrack.locale');
    if (language == 'es' || language == 'en') locale = Locale(language!);
    notifyListeners();
  }

  Future<void> setThemeMode(ThemeMode value) async {
    themeMode = value;
    notifyListeners();
    await _preferences.setString('fittrack.theme', value.name);
  }

  Future<void> setLocale(Locale value) async {
    locale = value;
    notifyListeners();
    await _preferences.setString('fittrack.locale', value.languageCode);
  }
}
