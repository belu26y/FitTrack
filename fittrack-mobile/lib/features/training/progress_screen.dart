import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import 'training_repository.dart';
import 'workout_screen.dart';

class ProgressScreen extends StatefulWidget {
  const ProgressScreen(this.repository, {super.key});
  final TrainingRepository repository;

  @override
  State<ProgressScreen> createState() => _ProgressScreenState();
}

class _ProgressScreenState extends State<ProgressScreen> {
  late Future<Json> data = widget.repository.progress();

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(s.progress, style: Theme.of(context).textTheme.headlineMedium),
        Text(s.progressIntro),
        const SizedBox(height: 16),
        FutureBuilder(
          future: data,
          builder: (context, snapshot) {
            if (snapshot.connectionState != ConnectionState.done) {
              return Text(s.loadingToday);
            }
            if (snapshot.hasError) {
              return loadError(
                s,
                () => setState(() {
                  data = widget.repository.progress();
                }),
              );
            }
            final result = snapshot.data!;
            final history = (result['historial'] as List).cast<Json>();
            final days = <String, List<Json>>{};
            for (final item in history) {
              days.putIfAbsent(item['fecha'] as String, () => []).add(item);
            }
            return Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                FittrackPanel(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      metric(
                        s.progressmetrics_completados,
                        result['completados'],
                        s,
                      ),
                      metric(s.progressmetrics_semana, result['semana'], s),
                      metric(s.progressmetrics_mes, result['mes'], s),
                      metric(
                        s.progressmetrics_segundos,
                        (result['segundos'] as num) / 60,
                        s,
                        'min',
                      ),
                      metric(
                        s.progressmetrics_volumen,
                        result['volumen'],
                        s,
                        'kg·rep',
                      ),
                    ],
                  ),
                ),
                for (final comparison
                    in (result['comparaciones'] as List? ?? [])
                        .whereType<Json>())
                  ExpansionTile(
                    title: Text(switch (comparison['tipo']) {
                      'semanaCerrada' => s.periodWeekClosed,
                      'semanaActual' => s.periodWeekCurrent,
                      'mesCerrado' => s.periodMonthClosed,
                      _ => s.periodMonthCurrent,
                    }),
                    children: [
                      for (final (key, label) in [
                        ('anterior', s.periodPrevious),
                        ('reciente', s.periodRecent),
                      ])
                        if (comparison[key] case final Json period)
                          ListTile(
                            title: Text(
                              '$label · ${period['inicio']} – ${period['fin']}',
                            ),
                            subtitle: Text(
                              '${s.progressmetrics_completados}: ${period['sesiones']} · ${s.periodActiveDays}: ${period['dias']}',
                            ),
                          ),
                      PeriodSignals(comparison['ejercicios']),
                    ],
                  ),
                const SizedBox(height: 20),
                Text(s.history, style: Theme.of(context).textTheme.titleLarge),
                if (history.isEmpty) Text(s.historyEmpty),
                for (final day in days.entries) ...[
                  const SizedBox(height: 12),
                  Text(day.key, style: Theme.of(context).textTheme.titleMedium),
                  for (final item in day.value)
                    Card(
                      child: ListTile(
                        title: Text(item['nombre'] as String),
                        subtitle: Text(
                          [
                            sessionState(s, item['estado']),
                            if (item['duracion'] case final num seconds)
                              '${number(seconds / 60, s)} min',
                            if (item['volumen'] case final num volume)
                              '${number(volume, s)} kg·rep',
                            s.flowExerciseCount(item['ejercicios']),
                          ].join(' · '),
                        ),
                        trailing: const Icon(Icons.chevron_right),
                        onTap: () => Navigator.of(context).push<void>(
                          MaterialPageRoute(
                            builder: (_) => SessionDetail(
                              widget.repository,
                              item['id'] as int,
                            ),
                          ),
                        ),
                      ),
                    ),
                ],
              ],
            );
          },
        ),
      ],
    );
  }
}

class PeriodSignals extends StatelessWidget {
  const PeriodSignals(this.values, {super.key});
  final Object? values;

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final signals = values is List
        ? (values as List).whereType<Json>()
        : const <Json>[];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (signals.isEmpty) Text(s.periodInsufficient),
        for (final signal in signals)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 4),
            child: Text(
              [
                (s.localeName.startsWith('en')
                        ? signal['nombreEn'] ?? signal['nombre']
                        : signal['nombre'])
                    as String,
                switch (signal['estado']) {
                  'PROGRESO' => s.periodImproved,
                  'ESTABILIDAD' => s.periodStable,
                  'DESCENSO' => s.periodDecline,
                  'POSIBLE_ESTANCAMIENTO' => s.periodPlateau,
                  _ => s.periodInsufficient,
                },
                if ((signal['antes'], signal['despues'], signal['referencia'])
                    case (
                      final num before,
                      final num after,
                      final num reference,
                    ))
                  if (signal['metrica'] == 'CARGA')
                    '${number(reference, s)} ${s.periodReps}: ${number(before, s)} → ${number(after, s)} kg'
                  else
                    '${reference == 0 ? s.periodSameSetup : '${number(reference, s)} kg'}: ${number(before, s)} → ${number(after, s)} ${s.periodReps}',
              ].join(' · '),
            ),
          ),
      ],
    );
  }
}

String number(num value, AppLocalizations s) => (NumberFormat.decimalPattern(
  s.localeName,
)..maximumFractionDigits = 2).format(value);

String sessionState(AppLocalizations s, Object? value) => switch (value) {
  'COMPLETADO' => s.progressstates_COMPLETADO,
  'PENDIENTE_COMPLETAR' => s.progressstates_PENDIENTE_COMPLETAR,
  'CANCELADO' => s.progressstates_CANCELADO,
  'EN_PROGRESO' => s.progressstates_EN_PROGRESO,
  _ => '',
};

Widget metric(
  String label,
  Object? value,
  AppLocalizations s, [
  String unit = '',
]) => value is num
    ? Text('$label · ${number(value, s)} $unit'.trimRight())
    : const SizedBox.shrink();

Widget loadError(AppLocalizations s, VoidCallback retry) => Column(
  children: [
    Semantics(liveRegion: true, child: Text(s.trainflow_loadError)),
    TextButton(onPressed: retry, child: Text(s.profileRetry)),
  ],
);

class SessionDetail extends StatefulWidget {
  const SessionDetail(this.repository, this.id, {super.key});
  final TrainingRepository repository;
  final int id;

  @override
  State<SessionDetail> createState() => _SessionDetailState();
}

class _SessionDetailState extends State<SessionDetail> {
  late Future<Json> data = widget.repository.summary(widget.id);

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return Scaffold(
      appBar: AppBar(title: Text(s.trainfinal_summaryTitle)),
      body: SafeArea(
        child: FutureBuilder(
          future: data,
          builder: (context, snapshot) {
            if (snapshot.connectionState != ConnectionState.done) {
              return Center(child: Text(s.loadingToday));
            }
            if (snapshot.hasError) {
              return loadError(
                s,
                () => setState(() {
                  data = widget.repository.summary(widget.id);
                }),
              );
            }
            final item = snapshot.data!;
            final summary = item['resumen'] as Json;
            final exercises = (item['ejercicios'] as List).cast<Json>();
            return ListView(
              padding: const EdgeInsets.all(16),
              children: [
                FittrackPanel(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        item['nombre'] as String,
                        style: Theme.of(context).textTheme.headlineSmall,
                      ),
                      Text(
                        [
                          item['fecha'],
                          sessionState(s, item['estado']),
                        ].whereType<String>().join(' · '),
                      ),
                      if (item['duracion'] case final num seconds)
                        metric(s.trainflow_elapsed, seconds / 60, s, 'min'),
                      metric(
                        s.progressmetrics_volumen,
                        summary['volumen'],
                        s,
                        'kg·rep',
                      ),
                      Text(
                        '${s.trainflow_sets} · ${summary['series']} / ${summary['seriesObjetivo']}',
                      ),
                      metric(s.trainflow_exercises, summary['ejercicios'], s),
                    ],
                  ),
                ),
                for (final exercise in exercises)
                  Padding(
                    padding: const EdgeInsets.only(top: 12),
                    child: FittrackPanel(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            exercise['nombre'] as String,
                            style: Theme.of(context).textTheme.titleMedium,
                          ),
                          for (final entry
                              in (exercise['registros'] as List)
                                  .cast<Json>()) ...[
                            Text(
                              '${s.trainSetNumber(entry['numero'])} · ${setDetails(entry, s)}',
                            ),
                            if (entry['notas'] case final String notes
                                when notes.isNotEmpty)
                              Text(notes),
                            for (final drop
                                in (entry['segmentos'] as List? ?? [])
                                    .cast<Json>())
                              Text('• ${setDetails(drop, s)}'),
                          ],
                        ],
                      ),
                    ),
                  ),
              ],
            );
          },
        ),
      ),
    );
  }
}
