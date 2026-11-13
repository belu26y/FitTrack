import 'package:fittrack_mobile/app/fittrack_app.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('Muestra la pantalla inicial de FITTRACK', (tester) async {
    await tester.pumpWidget(const FittrackApp());

    expect(find.text('FITTRACK'), findsOneWidget);
    expect(find.text('Estamos preparando FITTRACK Móvil.'), findsOneWidget);
  });
}
