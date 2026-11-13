import 'package:material_ui/material_ui.dart';

class FittrackApp extends StatelessWidget {
  const FittrackApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'FITTRACK',
      theme: ThemeData(
        useMaterial3: true,
        colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF7C3AED)),
      ),
      home: Scaffold(
        appBar: AppBar(title: const Text('FITTRACK')),
        body: const Center(
          child: Padding(
            padding: EdgeInsets.all(24),
            child: Text(
              'Estamos preparando FITTRACK Móvil.',
              textAlign: TextAlign.center,
            ),
          ),
        ),
      ),
    );
  }
}
