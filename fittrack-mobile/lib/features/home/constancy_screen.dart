import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/muscle_icon.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../training/training_repository.dart';

class ConstancyScreen extends StatefulWidget {
  const ConstancyScreen(this.repository, {super.key});
  final TrainingRepository repository;

  @override
  State<ConstancyScreen> createState() => _ConstancyScreenState();
}

class _ConstancyScreenState extends State<ConstancyScreen> {
  DateTime month = DateTime(DateTime.now().year, DateTime.now().month);
  late Future<Json> result = load();
  Json? selected;
  Future<Json>? summary;

  Future<Json> load() async => widget.repository.object(
    'constancia',
    query: {
      'mes': DateFormat('yyyy-MM-dd').format(month),
      'zona': ?await deviceTimeZone(),
    },
  );

  void changeMonth(int months) => setState(() {
    month = DateTime(month.year, month.month + months);
    selected = null;
    summary = null;
    result = load();
  });

  (String, Color) appearance(String state, AppLocalizations s) =>
      switch (state) {
        'COMPLETADO' => (s.trainflow_done, Colors.green),
        'DESCANSO' => (s.trainflow_rest, Colors.blue),
        'INCUMPLIDO' => (s.constancyMissed, Colors.red),
        'PENDIENTE' => (s.trainflow_pending, Colors.amber),
        'FUTURO' => (s.constancyFuture, Colors.blueGrey),
        _ => (s.constancyUnknown, Colors.grey),
      };

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return Scaffold(
      appBar: AppBar(title: Text(s.constancyTitle)),
      body: FutureBuilder<Json>(
        future: result,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return const Center(child: CircularProgressIndicator());
          }
          if (snapshot.hasError) {
            return Center(
              child: TextButton(
                onPressed: () => changeMonth(0),
                child: Text(s.profileRetry),
              ),
            );
          }
          final data = snapshot.data!;
          final now = DateTime.parse(data['hoy'] as String);
          final since = DateTime.parse(data['desde'] as String);
          final days = (data['dias'] as List).cast<Json>();
          final locale = s.localeName;
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              Text('${s.streakCurrent} · ${data['actual']}'),
              Text('${s.streakBest} · ${data['mejor']}'),
              Text(
                '${s.constancyMonthCount} · ${days.where((d) => d['estado'] == 'COMPLETADO').length}',
              ),
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  IconButton(
                    tooltip: s.catalogex_previous,
                    onPressed: month.isAfter(DateTime(since.year, since.month))
                        ? () => changeMonth(-1)
                        : null,
                    icon: const Icon(Icons.chevron_left),
                  ),
                  Flexible(child: Text(DateFormat.yMMMM(locale).format(month))),
                  IconButton(
                    tooltip: s.catalogex_next,
                    onPressed: month.isBefore(DateTime(now.year, now.month))
                        ? () => changeMonth(1)
                        : null,
                    icon: const Icon(Icons.chevron_right),
                  ),
                ],
              ),
              GridView.count(
                crossAxisCount: 7,
                shrinkWrap: true,
                physics: const NeverScrollableScrollPhysics(),
                children: [
                  for (var weekday = 1; weekday <= 7; weekday++)
                    Center(
                      child: Text(
                        DateFormat.E(locale).format(DateTime(2024, 1, weekday)),
                      ),
                    ),
                  for (var i = 1; i < month.weekday; i++)
                    const SizedBox.shrink(),
                  for (final day in days)
                    Builder(
                      builder: (_) {
                        final date = DateTime.parse(day['fecha'] as String);
                        final (label, color) = appearance(
                          day['estado'] as String,
                          s,
                        );
                        return Tooltip(
                          message: label,
                          child: TextButton(
                            style: TextButton.styleFrom(
                              backgroundColor: color.withValues(alpha: .2),
                              padding: EdgeInsets.zero,
                              shape: const CircleBorder(),
                            ),
                            onPressed: () => setState(() {
                              selected = day;
                              final id = day['sesion'] as int?;
                              summary = id == null
                                  ? null
                                  : widget.repository.summary(id);
                            }),
                            child: Text('${date.day}'),
                          ),
                        );
                      },
                    ),
                ],
              ),
              Wrap(
                spacing: 8,
                children: [
                  for (final state in const [
                    'COMPLETADO',
                    'DESCANSO',
                    'INCUMPLIDO',
                    'PENDIENTE',
                    'SIN_REGISTRO',
                    'FUTURO',
                  ])
                    Chip(
                      avatar: Icon(
                        Icons.circle,
                        size: 12,
                        color: appearance(state, s).$2,
                      ),
                      label: Text(appearance(state, s).$1),
                    ),
                ],
              ),
              if (selected case final day?) ...[
                const SizedBox(height: 16),
                Text(
                  DateFormat.yMMMMEEEEd(locale)
                      .format(DateTime.parse(day['fecha'] as String)),
                ),
                Text(appearance(day['estado'] as String, s).$1),
                if (day['rutina'] case final String name) Text(name),
                if (summary != null)
                  FutureBuilder<Json>(
                    future: summary,
                    builder: (context, detail) {
                      final result = detail.data?['resumen'] as Json?;
                      final groups = (result?['grupos'] as List? ?? [])
                          .cast<Json>();
                      return Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          for (final group in groups)
                            Chip(
                              avatar: MuscleIcon(group['codigo']),
                              label: Text(group['nombre'] as String),
                            ),
                        ],
                      );
                    },
                  ),
              ],
            ],
          );
        },
      ),
    );
  }
}
