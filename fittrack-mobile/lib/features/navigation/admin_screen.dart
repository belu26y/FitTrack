import 'package:material_ui/material_ui.dart';

import '../../l10n/generated/app_localizations.dart';
import '../profile/profile_repository.dart';
import '../catalog/exercises.dart';
import '../training/training_repository.dart';
import '../training/progress_screen.dart' show loadError;

enum _Section { dashboard, users, roles, catalog, help, status }

class AdminScreen extends StatefulWidget {
  const AdminScreen(this.repository, {super.key});
  final TrainingRepository repository;

  @override
  State<AdminScreen> createState() => _AdminScreenState();
}

class _AdminScreenState extends State<AdminScreen> {
  late final repository = widget.repository;
  late Future<Json> permission = repository.object('admin/usuarios/permisos');
  late Future<Object?> data = load();
  _Section section = _Section.dashboard;
  var query = '';
  var page = 0;
  var busy = false;
  var archived = false;

  String label(String es, String en) =>
      Localizations.localeOf(context).languageCode == 'es' ? es : en;

  String sectionLabel(_Section value) => switch (value) {
    _Section.dashboard => label('Resumen', 'Overview'),
    _Section.users => label('Usuarios', 'Users'),
    _Section.roles => label(
      'Gestionar administradores',
      'Manage administrators',
    ),
    _Section.catalog => label('Catálogo global', 'Global catalog'),
    _Section.help => label('Solicitudes de ayuda', 'Help requests'),
    _Section.status => label('Estado del sistema', 'System status'),
  };

  Future<Object?> load() => switch (section) {
    _Section.dashboard => deviceTimeZone().then(
      (zone) => repository.object('admin/dashboard', query: {'zona': ?zone}),
    ),
    _Section.users || _Section.roles => repository.object(
      'admin/usuarios',
      query: {
        'buscar': query,
        'pagina': '$page',
        if (section == _Section.roles) 'gestionar': 'true',
      },
    ),
    _Section.catalog => repository.request(
      'admin/ejercicios',
      query: {
        'idioma': Localizations.localeOf(context).languageCode,
        'texto': query,
        'archivados': '$archived',
      },
    ),
    _Section.help => repository.object(
      'admin/ayuda',
      query: {'buscar': query, 'pagina': '$page'},
    ),
    _Section.status => repository.object('admin/estado'),
  };

  void refresh({int? next}) => setState(() {
    page = next ?? page;
    data = load();
  });

  Future<void> changeAccount(Json account, {required bool role}) async {
    if (busy) return;
    final s = AppLocalizations.of(context)!;
    final id = account['id'] as int;
    final active = account['estado'] == 'ACTIVO';
    final admin = account['rol'] == 'ADMINISTRADOR';
    final action = role
        ? (admin
              ? label('Retirar permisos', 'Remove access')
              : label('Dar permisos', 'Grant access'))
        : (active
              ? label('Suspender cuenta', 'Suspend account')
              : label('Reactivar cuenta', 'Reactivate account'));
    setState(() => busy = true);
    var password = '';
    try {
      final confirmed = await showDialog<bool>(
        context: context,
        builder: (dialog) => StatefulBuilder(
          builder: (context, update) => AlertDialog(
            title: Text(action),
            content: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text(account['correo'] as String),
                if (role)
                  TextField(
                    obscureText: true,
                    autocorrect: false,
                    enableSuggestions: false,
                    decoration: InputDecoration(labelText: s.confirmPassword),
                    onChanged: (value) => update(() => password = value),
                  ),
              ],
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(dialog, false),
                child: Text(s.trainex_cancel),
              ),
              FilledButton(
                onPressed: role && password.isEmpty
                    ? null
                    : () => Navigator.pop(dialog, true),
                child: Text(action),
              ),
            ],
          ),
        ),
      );
      if (confirmed != true || !mounted) return;
      await repository.request(
        'admin/usuarios/$id/${role ? 'rol' : 'estado'}',
        method: 'PATCH',
        body: role
            ? {'administrador': !admin, 'contrasena': password}
            : {'suspender': active},
      );
      if (!mounted) return;
      refresh();
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(s.trainflow_saved)));
    } catch (_) {
      if (mounted)
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(s.trainflow_saveError)));
    } finally {
      password = '';
      if (mounted) setState(() => busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    return Scaffold(
      appBar: AppBar(title: const Text('FITTRACK Admin')),
      body: SafeArea(
        child: FutureBuilder(
          future: permission,
          builder: (context, allowed) {
            if (allowed.connectionState != ConnectionState.done) {
              return const Center(child: CircularProgressIndicator());
            }
            if (allowed.hasError) {
              return loadError(
                s,
                () => setState(
                  () =>
                      permission = repository.object('admin/usuarios/permisos'),
                ),
              );
            }
            final sections = _Section.values.where(
              (value) =>
                  value != _Section.roles ||
                  allowed.data?['gestionarAdministradores'] == true,
            );
            return ListView(
              padding: const EdgeInsets.all(16),
              children: [
                DropdownButtonFormField<_Section>(
                  initialValue: section,
                  isExpanded: true,
                  items: [
                    for (final value in sections)
                      DropdownMenuItem(
                        value: value,
                        child: Text(sectionLabel(value)),
                      ),
                  ],
                  onChanged: busy
                      ? null
                      : (value) {
                          if (value == null) return;
                          section = value;
                          query = '';
                          refresh(next: 0);
                        },
                ),
                if (const {
                  _Section.users,
                  _Section.roles,
                  _Section.help,
                  _Section.catalog,
                }.contains(section))
                  Padding(
                    padding: const EdgeInsets.only(top: 12),
                    child: TextField(
                      key: ValueKey(section),
                      maxLength: 150,
                      textInputAction: TextInputAction.search,
                      decoration: InputDecoration(
                        labelText: label('Buscar', 'Search'),
                      ),
                      onSubmitted: (value) {
                        query = value.trim();
                        refresh(next: 0);
                      },
                    ),
                  ),
                if (section == _Section.catalog) ...[
                  SwitchListTile(
                    title: Text(label('Ver archivados', 'Show archived')),
                    value: archived,
                    onChanged: (value) {
                      archived = value;
                      refresh();
                    },
                  ),
                  FilledButton(
                    onPressed: () => openExercise(null),
                    child: Text(s.catalogex_create),
                  ),
                ],
                if (section == _Section.roles)
                  TextButton(
                    onPressed: showHistory,
                    child: Text(
                      label('Historial de cambios', 'Change history'),
                    ),
                  ),
                if (section == _Section.status)
                  OutlinedButton(
                    onPressed: refresh,
                    child: Text(label('Actualizar estado', 'Refresh status')),
                  ),
                FutureBuilder(
                  future: data,
                  builder: (context, snapshot) {
                    if (snapshot.connectionState != ConnectionState.done)
                      return const LinearProgressIndicator();
                    if (snapshot.hasError) return loadError(s, refresh);
                    return Column(children: content(snapshot.data!));
                  },
                ),
              ],
            );
          },
        ),
      ),
    );
  }

  List<Widget> content(Object value) {
    if (section == _Section.catalog) {
      return [
        for (final row in (value as List).whereType<Json>())
          ListTile(
            title: Text(row['nombre'] as String),
            onTap: () => openExercise(row['id'] as int),
          ),
      ];
    }
    final result = value as Json;
    if (section == _Section.status) {
      final components = {
        'backend': 'FITTRACK API',
        'baseDatos': label('Base de datos', 'Database'),
        'ia': label('Servicio de IA', 'AI service'),
      };
      return [
        for (final name in components.entries)
          ListTile(
            title: Text(name.value),
            subtitle: Text(switch ((result[name.key] as Json?)?['estado']) {
              'OPERATIVO' => label('Funcionando', 'Operational'),
              'PROBLEMAS' => label('Con problemas', 'Degraded'),
              'NO_DISPONIBLE' => label('No disponible', 'Unavailable'),
              _ => label('Sin verificar', 'Unverified'),
            }),
          ),
        if (result['comprobadoEn'] case final String date)
          Text(DateTime.tryParse(date)?.toLocal().toString() ?? date),
      ];
    }
    if (section == _Section.dashboard) {
      final metrics = {
        'usuarios': label('Usuarios', 'Users'),
        'activos30': label('Activos en 30 días', 'Active in 30 days'),
        'entrenamientos': label(
          'Entrenamientos completados',
          'Completed workouts',
        ),
        'rutinasManuales': label('Rutinas manuales', 'Manual routines'),
        'rutinasIa': label('Rutinas de IA', 'AI routines'),
      };
      return [
        for (final metric in metrics.entries)
          ListTile(
            title: Text(metric.value),
            trailing: Text('${result[metric.key]}'),
          ),
      ];
    }
    final help = section == _Section.help;
    final roles = section == _Section.roles;
    final rows = (result[help ? 'solicitudes' : 'usuarios'] as List)
        .whereType<Json>();
    return [
      if (rows.isEmpty) Text(label('Sin resultados', 'No results')),
      for (final row in rows)
        Card(
          child: ListTile(
            title: Text((row['nombre'] ?? row['correo']) as String),
            subtitle: Text(
              help
                  ? row['descripcion'] as String
                  : '${row['correo']} · ${row['estado']}',
            ),
            onTap: help ? () => openHelp(row['id'] as int) : null,
            trailing:
                !help &&
                    row['id'] != repository.session.user?.id &&
                    (roles || row['estado'] != 'BLOQUEADO')
                ? IconButton(
                    tooltip: roles
                        ? label('Cambiar permisos', 'Change access')
                        : label('Cambiar estado', 'Change status'),
                    onPressed: busy
                        ? null
                        : () => changeAccount(row, role: roles),
                    icon: Icon(
                      roles
                          ? Icons.admin_panel_settings
                          : Icons.manage_accounts,
                    ),
                  )
                : null,
          ),
        ),
      if (page > 0 || result['hayMas'] == true)
        Row(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            IconButton(
              tooltip: label('Anterior', 'Previous'),
              onPressed: page > 0 ? () => refresh(next: page - 1) : null,
              icon: const Icon(Icons.chevron_left),
            ),
            Text('${page + 1}'),
            IconButton(
              tooltip: label('Siguiente', 'Next'),
              onPressed: result['hayMas'] == true
                  ? () => refresh(next: page + 1)
                  : null,
              icon: const Icon(Icons.chevron_right),
            ),
          ],
        ),
    ];
  }

  Future<void> openExercise(int? id) async {
    final changed = await Navigator.of(context).push<Object>(
      MaterialPageRoute(
        builder: (_) => ExerciseDetails(
          repository,
          id,
          global: true,
          archived: id != null && archived,
        ),
      ),
    );
    if (mounted && changed != null) refresh();
  }

  Future<void> openHelp(int id) async {
    final path = 'admin/ayuda/$id';
    final s = AppLocalizations.of(context)!;
    final detail = repository.object(path);
    await showDialog<void>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(sectionLabel(_Section.help)),
        content: SizedBox(
          width: 420,
          child: FutureBuilder(
            future: detail,
            builder: (context, snapshot) {
              if (snapshot.connectionState != ConnectionState.done)
                return const LinearProgressIndicator();
              if (snapshot.hasError) return Text(s.trainflow_loadError);
              final item = snapshot.data!['solicitud'] as Json;
              final changes = (snapshot.data!['historial'] as List)
                  .whereType<Json>();
              final current = item['estado'] as String;
              var note = '';
              var sending = false;
              var failed = false;
              return StatefulBuilder(
                builder: (context, update) {
                  Future<void> save(
                    String suffix,
                    String method,
                    Json body,
                  ) async {
                    if (sending) return;
                    update(() {
                      sending = true;
                      failed = false;
                    });
                    try {
                      await repository.request(
                        '$path/$suffix',
                        method: method,
                        body: body,
                      );
                      if (dialog.mounted) Navigator.pop(dialog);
                    } catch (_) {
                      if (dialog.mounted)
                        update(() {
                          sending = false;
                          failed = true;
                        });
                    }
                  }

                  return SingleChildScrollView(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(item['correo'] as String),
                        Text(item['descripcion'] as String),
                        Text(current),
                        for (final state in {
                          'PENDIENTE': label('Pendiente', 'Pending'),
                          'EN_REVISION': label('En revisión', 'In review'),
                          'RESUELTA': label('Resuelta', 'Resolved'),
                        }.entries)
                          if (state.key != current)
                            OutlinedButton(
                              onPressed: sending
                                  ? null
                                  : () => save('estado', 'PATCH', {
                                      'anterior': current,
                                      'nuevo': state.key,
                                    }),
                              child: Text(state.value),
                            ),
                        for (final row in changes)
                          Text(
                            '${row['fecha']} · ${row['nota'] ?? row['nuevo']}',
                          ),
                        TextField(
                          maxLength: 2000,
                          enabled: !sending,
                          decoration: InputDecoration(
                            labelText: label('Nota interna', 'Internal note'),
                          ),
                          onChanged: (value) => update(() => note = value),
                        ),
                        FilledButton(
                          onPressed: sending || note.trim().isEmpty
                              ? null
                              : () => save('notas', 'POST', {
                                  'nota': note.trim(),
                                }),
                          child: Text(label('Guardar nota', 'Save note')),
                        ),
                        if (failed) Text(s.trainflow_saveError),
                      ],
                    ),
                  );
                },
              );
            },
          ),
        ),
      ),
    );
    if (mounted) refresh();
  }

  Future<void> showHistory() async {
    final future = repository.request('admin/usuarios/historial-roles');
    await showDialog<void>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(label('Historial de cambios', 'Change history')),
        content: SizedBox(
          width: 420,
          child: FutureBuilder(
            future: future,
            builder: (context, snapshot) {
              if (snapshot.connectionState != ConnectionState.done)
                return const LinearProgressIndicator();
              if (snapshot.hasError)
                return Text(AppLocalizations.of(context)!.trainflow_loadError);
              final rows = (snapshot.data as List).whereType<Json>().take(20);
              return SingleChildScrollView(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    if (rows.isEmpty)
                      Text(
                        label('Sin cambios registrados', 'No recorded changes'),
                      ),
                    for (final row in rows)
                      ListTile(
                        title: Text('${row['cuenta']} · ${row['rolNuevo']}'),
                        subtitle: Text('${row['actor']} · ${row['fecha']}'),
                      ),
                  ],
                ),
              );
            },
          ),
        ),
      ),
    );
  }
}
