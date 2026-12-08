import 'package:material_ui/material_ui.dart';

import '../../core/muscle_icon.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../training/training_repository.dart';

class ArchivesScreen extends StatelessWidget {
  const ArchivesScreen(this.repository, {super.key});
  final TrainingRepository repository;

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        appBar: AppBar(
          title: Text(s.mobileArchives),
          bottom: TabBar(
            tabs: [
              Tab(text: s.mobileArchivedExercises),
              Tab(text: s.mobileArchivedRoutines),
            ],
          ),
        ),
        body: TabBarView(
          children: [
            _ArchiveList(repository, 'ejercicios', 'archivados'),
            _ArchiveList(repository, 'rutinas', 'archivadas'),
          ],
        ),
      ),
    );
  }
}

class _ArchiveList extends StatefulWidget {
  const _ArchiveList(this.repository, this.resource, this.archive);
  final TrainingRepository repository;
  final String resource, archive;

  @override
  State<_ArchiveList> createState() => _ArchiveListState();
}

class _ArchiveListState extends State<_ArchiveList> {
  Future<List<Json>>? records;
  bool busy = false;

  Future<List<Json>> load() async => (await widget.repository.request(
    '${widget.resource}/${widget.archive}',
    query: {'idioma': Localizations.localeOf(context).languageCode},
  ) as List).cast<Json>();

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    records ??= load();
  }

  Future<void> restore(Json entry) async {
    if (busy) return;
    setState(() => busy = true);
    try {
      await widget.repository.request(
        '${widget.resource}/${entry['id']}/restaurar',
        method: 'PUT',
      );
      if (mounted) setState(() => records = load());
    } catch (_) {
      if (mounted) {
        final s = AppLocalizations.of(context)!;
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(s.trainflow_saveError)));
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return FutureBuilder<List<Json>>(
      future: records,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        if (snapshot.hasError) {
          return Center(
            child: TextButton(
              onPressed: () => setState(() => records = load()),
              child: Text(s.profileRetry),
            ),
          );
        }
        final rows = snapshot.data!;
        if (rows.isEmpty) return Center(child: Text(s.mobileRoutineEmpty));
        return ListView(
          padding: const EdgeInsets.all(16),
          children: [
            for (final row in rows)
              Card(
                child: ListTile(
                  leading: MuscleIcon(
                    ((row['principales'] as List?)?.firstOrNull
                        as Json?)?['codigo'],
                  ),
                  title: Text(row['nombre'] as String),
                  subtitle: Text(
                    [
                      s.mobileArchived,
                      if (row['musculos'] case final String groups) groups,
                      for (final group
                          in (row['principales'] as List? ?? []).cast<Json>())
                        group['nombre'] as String,
                      if (row['cantidad'] case final num count)
                        s.flowExerciseCount('$count'),
                    ].join(' · '),
                  ),
                  trailing: TextButton(
                    onPressed: busy ? null : () => restore(row),
                    child: Text(s.mobileRestore),
                  ),
                ),
              ),
          ],
        );
      },
    );
  }
}
