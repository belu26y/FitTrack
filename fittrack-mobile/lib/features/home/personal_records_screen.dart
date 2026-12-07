import 'package:material_ui/material_ui.dart';

import '../../core/muscle_icon.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../training/training_repository.dart';

class PersonalRecordsScreen extends StatefulWidget {
  const PersonalRecordsScreen(this.repository, {super.key});
  final TrainingRepository repository;

  @override
  State<PersonalRecordsScreen> createState() => _PersonalRecordsScreenState();
}

class _PersonalRecordsScreenState extends State<PersonalRecordsScreen> {
  late Future<List<Json>> records = widget.repository.personalRecords();
  String? group;

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return Scaffold(
      appBar: AppBar(title: Text(s.recordsTitle)),
      body: FutureBuilder<List<Json>>(
        future: records,
        builder: (context, snapshot) {
          if (snapshot.connectionState != ConnectionState.done) {
            return const Center(child: CircularProgressIndicator());
          }
          if (snapshot.hasError) {
            return Center(
              child: TextButton(
                onPressed: () => setState(
                  () => records = widget.repository.personalRecords(),
                ),
                child: Text(s.profileRetry),
              ),
            );
          }
          final rows = snapshot.data!;
          final groups = {
            for (final row in rows) ...recordMuscles(row),
          }.toList()..sort();
          final filtered = rows
              .where(
                (row) => group == null || recordMuscles(row).contains(group),
              )
              .toList();
          return Column(
            children: [
              if (groups.isNotEmpty)
                Padding(
                  padding: const EdgeInsets.all(16),
                  child: DropdownButton<String>(
                    isExpanded: true,
                    value: group ?? '',
                    items: [
                      DropdownMenuItem(
                        value: '',
                        child: Text(s.recordsAllMuscles),
                      ),
                      for (final muscle in groups)
                        DropdownMenuItem(value: muscle, child: Text(muscle)),
                    ],
                    onChanged: (value) =>
                        setState(() => group = value == '' ? null : value),
                  ),
                ),
              if (filtered.isEmpty)
                Padding(
                  padding: const EdgeInsets.all(16),
                  child: Text(s.recordsEmpty),
                )
              else
                Expanded(
                  child: ListView.builder(
                    itemCount: filtered.length,
                    itemBuilder: (_, index) =>
                        PersonalRecordTile(filtered[index]),
                  ),
                ),
            ],
          );
        },
      ),
    );
  }
}

Iterable<String> recordMuscles(Json row) => (row['musculos'] as String? ?? '')
    .split(', ')
    .where((item) => item.isNotEmpty);

class PersonalRecordTile extends StatelessWidget {
  const PersonalRecordTile(this.record, {this.onTap, super.key});
  final Json record;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final (label, unit) = switch (record['tipo']) {
      'VOLUMEN' => (s.recordsVolume, 'kg × ${s.trainflow_reps}'),
      'REPETICIONES' => (s.trainflow_reps, ''),
      _ => (s.trainflow_weight, 'kg'),
    };
    final before = record['anterior'];
    final extra = switch (record['mismaCarga']) {
      final num load => ' · $load kg',
      _ => '',
    };
    return ListTile(
      leading: MuscleIcon(record['codigoMusculo']),
      title: Text(record['nombre'] as String),
      subtitle: Text(
        [
          if (recordMuscles(record).isNotEmpty)
            recordMuscles(record).join(', '),
          '$label · ${record['valor']} $unit$extra',
          if (before == null)
            s.recordsInitial
          else
            '${s.periodPrevious} $before · +${record['mejora']}',
          record['fecha'] as String,
        ].join('\n'),
      ),
      onTap: onTap,
    );
  }
}
