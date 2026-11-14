import 'package:material_ui/material_ui.dart';

ThemeData fittrackTheme(Brightness brightness) {
  final dark = brightness == Brightness.dark;
  final scheme =
      ColorScheme.fromSeed(
        seedColor: const Color(0xFF6935CE),
        brightness: brightness,
      ).copyWith(
        primary: dark ? const Color(0xFFB99AFF) : const Color(0xFF6630CA),
        surface: dark ? const Color(0xFF111726) : Colors.white,
        onSurface: dark ? const Color(0xFFF1EFFA) : const Color(0xFF202038),
        onSurfaceVariant: dark
            ? const Color(0xFFB4B6CB)
            : const Color(0xFF5C5C73),
        surfaceContainerHighest: dark
            ? const Color(0xFF20213C)
            : const Color(0xFFEEEDF6),
        outline: dark ? const Color(0xFF343C58) : const Color(0xFFD8D4E6),
        error: dark ? const Color(0xFFFF9EB3) : const Color(0xFFAC2949),
      );
  final border = OutlineInputBorder(
    borderRadius: BorderRadius.circular(10),
    borderSide: BorderSide(color: scheme.outline),
  );
  return ThemeData(
    useMaterial3: true,
    colorScheme: scheme,
    scaffoldBackgroundColor: dark
        ? const Color(0xFF0B0E1B)
        : const Color(0xFFF5F4FA),
    inputDecorationTheme: InputDecorationTheme(
      filled: true,
      fillColor: scheme.surface,
      border: border,
      enabledBorder: border,
    ),
    filledButtonTheme: FilledButtonThemeData(
      style: FilledButton.styleFrom(
        backgroundColor: const Color(0xFF6935CE),
        foregroundColor: Colors.white,
        minimumSize: const Size(48, 48),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(10)),
      ),
    ),
  );
}

class FittrackPanel extends StatelessWidget {
  const FittrackPanel({required this.child, super.key});

  final Widget child;

  @override
  Widget build(BuildContext context) {
    final colors = Theme.of(context).colorScheme;
    return Material(
      color: colors.surface,
      shape: RoundedRectangleBorder(
        side: BorderSide(color: colors.outline),
        borderRadius: BorderRadius.circular(18),
      ),
      clipBehavior: Clip.antiAlias,
      child: Padding(padding: const EdgeInsets.all(20), child: child),
    );
  }
}
