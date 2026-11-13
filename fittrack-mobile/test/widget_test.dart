import 'package:fittrack_mobile/app/fittrack_app.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';

void main() {
  testWidgets('Navega desde Inicio y por las cuatro pestañas en un teléfono', (
    tester,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(320, 640);
    tester.platformDispatcher.localesTestValue = const [Locale('es')];
    tester.platformDispatcher.textScaleFactorTestValue = 1.5;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    addTearDown(tester.platformDispatcher.clearLocalesTestValue);
    addTearDown(tester.platformDispatcher.clearTextScaleFactorTestValue);
    await tester.pumpWidget(const FittrackApp());
    await tester.pumpAndSettle();

    expect(find.text('Tu espacio de entrenamiento'), findsOneWidget);
    final routines = find.widgetWithText(ListTile, 'Rutinas');
    await tester.scrollUntilVisible(routines, 100);
    await tester.ensureVisible(routines);
    await tester.pumpAndSettle();
    await tester.tap(routines);
    await tester.pumpAndSettle();
    expect(
      tester.widget<NavigationBar>(find.byType(NavigationBar)).selectedIndex,
      1,
    );
    expect(find.text('Próximamente'), findsOneWidget);

    for (final (tab, heading) in [
      ('Entrenar', 'Entrenamiento'),
      ('Progreso', 'Progreso'),
    ]) {
      await tester.tap(find.widgetWithText(NavigationDestination, tab));
      await tester.pumpAndSettle();
      expect(find.text(heading), findsWidgets);
      expect(find.text('Próximamente'), findsOneWidget);
    }

    await tester.tap(find.widgetWithText(NavigationDestination, 'Inicio'));
    await tester.pumpAndSettle();
    expect(find.text('Tu espacio de entrenamiento'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('Cambia tema e idioma y puede volver a seguir el sistema', (
    tester,
  ) async {
    final platform = tester.platformDispatcher;
    platform.localesTestValue = const [Locale('es')];
    platform.platformBrightnessTestValue = Brightness.dark;
    addTearDown(platform.clearLocalesTestValue);
    addTearDown(platform.clearPlatformBrightnessTestValue);
    await tester.pumpWidget(const FittrackApp());
    await tester.pumpAndSettle();

    Brightness brightness() =>
        Theme.of(tester.element(find.byType(AppBar))).brightness;

    expect(brightness(), Brightness.dark);
    await tester.tap(find.byTooltip('Configuración'));
    await tester.pumpAndSettle();

    Future<void> select(String label) async {
      final choice = find.text(label).first;
      await tester.ensureVisible(choice);
      await tester.tap(choice);
      await tester.pumpAndSettle();
    }

    await select('Claro');
    expect(brightness(), Brightness.light);
    await select('Oscuro');
    expect(brightness(), Brightness.dark);
    await select('Sistema');
    platform.platformBrightnessTestValue = Brightness.light;
    await tester.pumpAndSettle();
    expect(brightness(), Brightness.light);

    await select('English');
    expect(find.text('Settings'), findsOneWidget);
    await tester.pageBack();
    await tester.pumpAndSettle();
    expect(find.text('Your training space'), findsOneWidget);

    await tester.tap(find.byTooltip('Settings'));
    await tester.pumpAndSettle();
    await select('Español');
    expect(find.text('Configuración'), findsOneWidget);
    platform.localesTestValue = const [Locale('en')];
    final systemLanguage = find.text('Sistema').last;
    await tester.ensureVisible(systemLanguage);
    await tester.tap(systemLanguage);
    await tester.pumpAndSettle();
    expect(find.text('Settings'), findsOneWidget);
  });
}
