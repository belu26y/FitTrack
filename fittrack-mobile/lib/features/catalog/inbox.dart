import 'dart:convert';

import 'package:intl/intl.dart';

import 'reminders.dart';

import 'package:material_ui/material_ui.dart';

import '../../core/muscle_icon.dart';
import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../training/training_repository.dart';
import '../training/progress_screen.dart';

class Inbox extends StatefulWidget {
  const Inbox(
    this.repository, {
    required this.onProgress,
    required this.onChanged,
    this.scheduler,
    super.key,
  });
  final TrainingRepository repository;
  final VoidCallback onProgress, onChanged;
  final ReminderScheduler? scheduler;

  @override
  State<Inbox> createState() => _InboxState();
}

class _InboxState extends State<Inbox> {
  Json? data;
  int page = 0;
  bool? sufficient, recovery;
  bool busy = false, error = false;

  @override
  void initState() {
    super.initState();
    load(refreshSummaries: true);
  }

  Future<void> load({
    int? target,
    String? mark,
    bool analyze = false,
    bool refreshSummaries = false,
  }) async {
    if (busy) return;
    setState(() {
      busy = true;
      error = false;
    });
    try {
      if (refreshSummaries) {
        try {
          final preference = await widget.repository.object(
            'notificaciones/preferencias/recuperacion',
          );
          if (mounted) recovery = preference['activa'] as bool?;
        } catch (_) {
          // Older servers can still provide the inbox and local reminders.
        }
        try {
          await widget.repository.refreshPeriodSummaries();
        } catch (_) {
          // Keep stored notifications readable when refresh is unavailable.
        }
      }
      if (analyze) {
        sufficient = null;
        final result = await widget.repository.request(
          'progreso/tendencias',
          method: 'POST',
        ) as List;
        if (!mounted) return;
        sufficient = result.cast<Json>().any(
          (row) => row['estado'] != 'DATOS_INSUFICIENTES',
        );
        widget.onChanged();
      }
      if (mark != null) {
        await widget.repository.request(mark, method: 'PUT');
        if (mounted) widget.onChanged();
      }
      final next = target ?? page;
      final result = await widget.repository.object(
        'notificaciones',
        query: {'pagina': '$next', 'tamano': '20'},
      );
      if (!mounted) return;
      data = result;
      page = next;
      if (mark == null && !analyze) widget.onChanged();
    } catch (_) {
      error = true;
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> setRecovery(bool active) async {
    if (busy) return;
    setState(() {
      busy = true;
      error = false;
    });
    try {
      final result = await widget.repository.object(
        'notificaciones/preferencias/recuperacion',
        method: 'PUT',
        body: {'activa': active},
      );
      if (mounted) recovery = result['activa'] as bool?;
    } catch (_) {
      error = true;
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final rows = (data?['contenido'] as List? ?? []).cast<Json>();
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(
          s.notifications,
          style: Theme.of(context).textTheme.headlineMedium,
        ),
        Text(s.catalogfinal_notificationsIntro),
        if (recovery case final bool active)
          SwitchListTile(
            title: Text(s.periodRecoveryPreference),
            value: active,
            onChanged: busy ? null : setRecovery,
          ),
        Wrap(
          children: [
            IconButton(
              tooltip: s.profileRetry,
              onPressed: busy ? null : load,
              icon: const Icon(Icons.refresh),
            ),
            TextButton(
              onPressed: busy || data == null
                  ? null
                  : () => load(mark: 'notificaciones/lectura'),
              child: Text(s.catalogfinal_readAll),
            ),
          ],
        ),
        Wrap(
          spacing: 8,
          children: [
            FilledButton(
              onPressed: busy ? null : () => load(target: 0, analyze: true),
              child: Text(s.refreshAnalysis),
            ),
            TextButton(
              onPressed: () => Navigator.of(context).push<void>(
                MaterialPageRoute(
                  builder: (_) => ReminderScreen(
                    scheduler:
                        widget.scheduler ??
                        ReminderScheduler(widget.repository),
                  ),
                ),
              ),
              child: Text(s.reminders),
            ),
          ],
        ),
        if (sufficient case final value?)
          Semantics(
            liveRegion: true,
            child: Text(value ? s.analysisDone : s.analysisEmpty),
          ),
        if (busy) const LinearProgressIndicator(),
        if (error) Text(s.trainflow_loadError),
        if (data != null && rows.isEmpty) Text(s.catalogfinal_noNotifications),
        for (final item in {for (final row in rows) row['id']: row}.values)
          noticeTile(item, s),
        if (data != null)
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              IconButton(
                tooltip: s.catalogex_previous,
                onPressed: busy || page == 0
                    ? null
                    : () => load(target: page - 1),
                icon: const Icon(Icons.chevron_left),
              ),
              IconButton(
                tooltip: s.catalogex_next,
                onPressed: busy || (page + 1) * 20 >= (data!['total'] as int)
                    ? null
                    : () => load(target: page + 1),
                icon: const Icon(Icons.chevron_right),
              ),
            ],
          ),
      ],
    );
  }

  Widget noticeTile(Json item, AppLocalizations s) {
    final trend = decodeNoticeData(item['tendencia']);
    final summary = decodePeriodSummary(item['resumenPeriodo']);
    final title = summary != null
        ? (summary['tipo'] == 'semanaCerrada'
              ? s.periodWeeklyNotice
              : s.periodMonthlyNotice)
        : item['inicioRachaRecuperacion'] != null
        ? s.periodRecoveryTitle
        : (s.localeName == 'en' ? (trend?['ejercicioEn']) : null) ??
              trend?['ejercicio'] ??
              item['titulo'] ??
              '';
    final tone = switch (item['tipo']) {
      'PROGRESO' => (Colors.green, Icons.trending_up),
      'POSIBLE_ESTANCAMIENTO' ||
      'DESCENSO' => (Colors.red, Icons.trending_down),
      _ => (Colors.blue, Icons.info_outline),
    };
    final read = item['leida'] == true;
    final rawDate = item['fecha']?.toString() ?? '';
    final parsed = DateTime.tryParse(rawDate)?.toLocal();
    final date = parsed == null
        ? rawDate
        : DateFormat.yMd(s.localeName).add_Hms().format(parsed);
    final kind = category(s, item['tipo']);
    return Card(
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(14),
        side: BorderSide(color: tone.$1, width: 2),
      ),
      child: ListTile(
        leading: Icon(tone.$2),
        title: Text(title.toString()),
        subtitle: Text(
          '$kind · ${read ? s.catalogfinal_read : s.catalogfinal_unread}\n$date',
        ),
        onTap: () {
          showDialog<void>(
            context: context,
            builder: (dialogContext) => AlertDialog(
              scrollable: true,
              title: Row(
                children: [
                  Expanded(child: Text(title.toString())),
                  IconButton(
                    tooltip: MaterialLocalizations.of(dialogContext)
                        .closeButtonTooltip,
                    onPressed: () => Navigator.pop(dialogContext),
                    icon: const Icon(Icons.close),
                  ),
                ],
              ),
              content: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(kind),
                  if (trend?['codigo'] != null) MuscleIcon(trend!['codigo']),
                  Text(
                    item['inicioRachaRecuperacion'] != null
                        ? s.periodRecoveryMessage
                        : item['mensaje']?.toString() ?? '',
                  ),
                  if (trend?['inicio'] != null && trend?['fin'] != null)
                    Text('${trend!['inicio']} – ${trend['fin']}'),
                  if (trend?['antes'] != null && trend?['despues'] != null)
                    Text(
                      '${s.periodPrevious} ${trend!['antes']} · ${trend['despues']}',
                    ),
                  if (summary != null) ...[
                    Text('${summary['inicio']} – ${summary['fin']}'),
                    Text(
                      '${s.progressmetrics_completados}: ${summary['sesiones']} · ${s.periodActiveDays}: ${summary['dias']}',
                    ),
                    PeriodSignals(summary['señales']),
                  ],
                  Text(date),
                ],
              ),
              actions: [
                TextButton(
                  onPressed: () => Navigator.pop(dialogContext),
                  child: Text(
                    MaterialLocalizations.of(dialogContext).closeButtonLabel,
                  ),
                ),
              ],
            ),
          );
          if (!read) load(mark: 'notificaciones/${item['id']}/lectura');
        },
      ),
    );
  }

  String category(AppLocalizations s, Object? type) => switch (type) {
    'PROGRESO' => s.notice_PROGRESO,
    'POSIBLE_ESTANCAMIENTO' => s.noticePlateau,
    'DESCENSO' => s.noticeDecline,
    'FRECUENCIA' => s.notice_FRECUENCIA,
    'ADHERENCIA' => s.notice_ADHERENCIA,
    'RECORDATORIO' => s.notice_RECORDATORIO,
    _ => s.notice_SISTEMA,
  };
}

Json? decodeNoticeData(Object? raw) {
  if (raw is Json) return raw;
  if (raw is! String) return null;
  try {
    final decoded = jsonDecode(raw);
    return decoded is Json ? decoded : null;
  } on FormatException {
    return null;
  }
}

Json? decodePeriodSummary(Object? raw) {
  if (raw is! String) return null;
  try {
    final decoded = jsonDecode(raw);
    if (decoded is Json &&
        ['semanaCerrada', 'mesCerrado'].contains(decoded['tipo']))
      return decoded;
  } on FormatException {
    return null;
  }
  return null;
}
