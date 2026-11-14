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
  Future<Json> plan() => object('plan-actual');
  Future<Json> savePlan(String name, Map<String, int?> assignments) => object(
    'plan-actual',
    method: 'PUT',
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

  Future<Json> saveRoutine(int? id, Json body) => object(
    id == null ? 'rutinas' : 'rutinas/$id',
    method: id == null ? 'POST' : 'PUT',
    body: body,
  );

  Future<Json> start(String language) async => object(
    'sesiones',
    method: 'POST',
    query: {'idioma': language, 'zona': ?await deviceTimeZone()},
  );
}
