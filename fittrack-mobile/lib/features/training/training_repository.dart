import '../auth/session_view_model.dart';
import '../profile/profile_repository.dart';

const week = [
  'LUNES',
  'MARTES',
  'MIERCOLES',
  'JUEVES',
  'VIERNES',
  'SABADO',
  'DOMINGO',
];

class TrainingRepository {
  TrainingRepository(this.session);
  final SessionViewModel session;
  Future<void> Function()? onPlanChanged;
  ({int session, int seconds, DateTime? deadline, Duration paused})? rest;

  Future<Object?> request(
    String path, {
    String method = 'GET',
    Json? body,
    Map<String, String>? query,
  }) => session.authorized(
    (token) => session.repository.api.requestJson(
      path,
      method: method,
      body: body,
      query: query,
      accessToken: token,
    ),
  );

  Future<Json> object(
    String path, {
    String method = 'GET',
    Json? body,
    Map<String, String>? query,
  }) async =>
      await request(path, method: method, body: body, query: query) as Json;

  Future<List<Json>> routines() async =>
      (await request('rutinas') as List).cast<Json>();
  Future<List<Json>> personalRecords() async =>
      (await request('records-personales') as List).cast<Json>();
  Future<Json> plan() async =>
      object('plan-actual', query: {'zona': ?await deviceTimeZone()});
  Future<Json> savePlan(String name, Map<String, int?> assignments) async {
    final plan = await object(
      'plan-actual',
      method: 'PUT',
      query: {'zona': ?await deviceTimeZone()},
      body: {
        'nombre': name,
        'dias': [
          for (final day in week)
            {
              'dia': day,
              'idRutina': assignments[day],
              'descanso': assignments[day] == null,
            },
        ],
      },
    );
    onPlanChanged?.call();
    return plan;
  }

  Future<Json> saveRoutine(int? id, Json body) async {
    final routine = await object(
      id == null ? 'rutinas' : 'rutinas/$id',
      method: id == null ? 'POST' : 'PUT',
      body: body,
    );
    if (id != null) onPlanChanged?.call();
    return routine;
  }

  Future<void> deleteRoutine(int id) async {
    await request('rutinas/$id', method: 'DELETE');
    onPlanChanged?.call();
  }

  Future<Json> start(String language) async => object(
    'sesiones',
    method: 'POST',
    query: {'idioma': language, 'zona': ?await deviceTimeZone()},
  );

  Future<Json> progress() async =>
      object('progreso', query: {'zona': ?await deviceTimeZone()});
  Future<Json> dailyProgress() async => object(
    'progreso/dashboard',
    query: {'periodo': 'DIA', 'zona': ?await deviceTimeZone()},
  );
  Future<Json> sessionHistory() async => object(
    'progreso/dashboard',
    query: {'periodo': 'DIA', 'zona': ?await deviceTimeZone()},
  );
  Future<Json> summary(int id) => object('sesiones/$id/resumen');
  Future<Json> aiContext() =>
      object('rutinas/contexto-ia', query: {'permitirSinObjetivos': 'true'});
  Future<Json> aiHealth() => object('ml/salud');
  Future<void> wakeAi() => session.repository.api.wakeRoutineService();
  Future<Json> generate(List<int> goals, List<int> groups, int minutes) =>
      object(
        'rutinas/propuestas-ia/jornada',
        method: 'POST',
        body: {'objetivos': goals, 'grupos': groups, 'minutos': minutes},
      );
  Future<List<Json>> yesterdayNotices(List<int> groups) async => (await request(
    'rutinas/propuestas-ia/avisos-ayer',
    query: {
      'zona': await deviceTimeZone() ?? 'America/La_Paz',
      'grupos': groups.join(','),
    },
  ) as List).cast<Json>();

  Future<Json> generateAutomatic(
    int goal,
    List<int> groups,
    int minutes,
    String level,
    List<int> acknowledged, {
    List<int> additionalGoals = const [],
    String? place,
    String? energy,
  }) async => object(
    'rutinas/propuestas-ia/jornada-automatica',
    method: 'POST',
    query: {'zona': await deviceTimeZone() ?? 'America/La_Paz'},
    body: {
      'objetivo': goal,
      if (additionalGoals.isNotEmpty) 'objetivosAdicionales': additionalGoals,
      'grupos': groups,
      'minutos': minutes,
      if (place != null) 'lugar': place,
      if (energy != null) 'energia': energy,
      'nivel': level,
      'sesionesReconocidas': acknowledged,
    },
  );

  Future<void> refreshPeriodSummaries() async {
    await request(
      'progreso/tendencias/resumenes',
      method: 'POST',
      query: {'zona': await deviceTimeZone() ?? 'America/La_Paz'},
    );
  }

  Future<Json> saveProposal(int id, Json routine) => object(
    'rutinas/propuestas-ia/$id/guardar',
    method: 'POST',
    body: routine,
  );
  Future<void> discardProposal(int id) async {
    await request('rutinas/propuestas-ia/$id/descartar', method: 'POST');
  }
}
