import 'package:flutter/services.dart';

import '../auth/session_view_model.dart';

typedef Json = Map<String, dynamic>;

class Goal {
  Goal.fromJson(Json json)
    : id = json['idObjetivo'] as int,
      name = json['nombre'] as String;

  final int id;
  final String name;
}

class Profile {
  Profile.fromJson(Json json)
    : email = (json['identidad'] as Json)['correo'] as String,
      name = json['nombre'] as String?,
      surname = json['apellidos'] as String?,
      alias = json['nombreUsuario'] as String?,
      birth = json['fechaNacimiento'] as String?,
      height = json['estaturaCm'] as num?,
      weight = json['pesoKg'] as num?,
      level = json['nivelExperiencia'] as String?,
      days = json['disponibilidadSemanal'] as int?,
      gender = json['genero'] as String?,
      goals = (json['objetivos'] as List)
          .cast<Json>()
          .map(Goal.fromJson)
          .toList(),
      complete = json['perfilCompleto'] as bool;

  final String email;
  final String? name, surname, alias, birth, level, gender;
  final num? height, weight;
  final int? days;
  final List<Goal> goals;
  final bool complete;
}

class TrainingToday {
  TrainingToday.fromJson(Json json)
    : state = json['estado'] as String,
      minutes = json['minutosEstimados'] as int?,
      routine = (json['rutina'] ?? json['completado']) as Json?,
      streak = (json['racha'] as int?) ?? 0;

  final String state;
  final int? minutes;
  final int streak;
  final Json? routine;

  String? get name => routine?['nombre'] as String?;
  String? get muscles => routine?['musculos'] as String?;
  List<Json> get muscleGroups =>
      (((routine?['resumen'] as Json?)?['grupos'] as List?) ?? []).cast<Json>();
  List<String> exercises(String language) =>
      ((routine?['ejercicios'] as List?) ?? const [])
          .cast<Json>()
          .map(
            (exercise) =>
                (language == 'en'
                        ? exercise['nombreEn'] ?? exercise['nombre']
                        : exercise['nombre'])
                    as String,
          )
          .toList();

  String get region {
    final codes = (routine?['codigosGrupos'] as List?) ?? const [];
    final upper = codes.any(
      (code) => const [
        'PECHO',
        'ESPALDA',
        'HOMBROS',
        'BICEPS',
        'TRICEPS',
        'ANTEBRAZOS',
      ].contains(code),
    );
    final lower = codes.any(
      (code) => const [
        'CUADRICEPS',
        'ISQUIOTIBIALES',
        'GLUTEOS',
        'PANTORRILLAS',
        'ADUCTORES',
        'ABDUCTORES',
      ].contains(code),
    );
    return upper == lower
        ? 'full'
        : upper
        ? 'upper'
        : 'lower';
  }
}

class ProfileRepository {
  ProfileRepository(this.session);

  final SessionViewModel session;

  Future<Object?> _request(
    String path, {
    Map<String, Object?>? body,
    Map<String, String>? query,
  }) => session.authorized(
    (token) => session.repository.api.requestJson(
      path,
      body: body,
      method: body == null ? 'GET' : 'PUT',
      accessToken: token,
      query: query,
    ),
  );

  Future<Profile> load() async =>
      Profile.fromJson(await _request('perfil') as Json);

  Future<List<Goal>> goals() async => (await _request('objetivos') as List)
      .cast<Json>()
      .map(Goal.fromJson)
      .toList();

  Future<Profile> save(Map<String, Object?> input) async =>
      Profile.fromJson(await _request('perfil/web', body: input) as Json);

  Future<Json> trainingProfile({Json? input}) async =>
      await _request('perfil/entrenamiento', body: input) as Json;

  Future<Json> trainingCatalog() async =>
      await _request('ejercicios/metadata') as Json;

  Future<List<Json>> trainingExercises() async {
    final rows = <Json>[];
    var page = 0;
    int total;
    do {
      final data = await _request(
        'ejercicios',
        query: {'tamano': '60', 'pagina': '${page++}', 'origen': 'SISTEMA'},
      ) as Json;
      final items = (data['contenido'] as List).cast<Json>();
      if (items.isEmpty) break;
      rows.addAll(items);
      total = data['total'] as int;
    } while (rows.length < total);
    return rows;
  }

  Future<Json> trainingPreferences({Json? input}) async =>
      await _request('perfil/web/entrenamiento', body: input) as Json;

  Future<Json> trainingAssessment({Json? input}) async =>
      await _request('perfil/web/evaluacion', body: input) as Json;

  Future<List<Json>> equipment() async =>
      ((await _request('ejercicios/metadata') as Json)['equipamientos'] as List)
          .cast<Json>();

  Future<TrainingToday> today() async {
    final zone = await deviceTimeZone();
    return TrainingToday.fromJson(
      await _request(
        'entrenamiento-hoy',
        query: zone == null ? null : {'zona': zone},
      ) as Json,
    );
  }

  Future<bool> hasSession() async {
    final data = await _request('sesiones/actual') as Json;
    return const [
      'EN_PROGRESO',
      'PENDIENTE_COMPLETAR',
    ].contains(data['estado']);
  }
}

Future<String?> deviceTimeZone() async {
  try {
    return await const MethodChannel('fittrack/device')
        .invokeMethod<String>('timeZone');
  } on MissingPluginException {
    return null;
  }
}
