import 'dart:convert';

import 'package:flutter/foundation.dart';

import 'package:http/http.dart' as http;

class ApiFailure implements Exception {
  const ApiFailure(this.status, {this.unverified = false});

  final int status;
  final bool unverified;
}

class FittrackApi {
  FittrackApi(this.client, this.baseUrl);

  final http.Client client;
  final String baseUrl;

  Uri? get _base {
    final uri = Uri.tryParse(baseUrl);
    if (uri == null ||
        uri.host.isEmpty ||
        uri.userInfo.isNotEmpty ||
        uri.hasQuery ||
        uri.hasFragment) {
      return null;
    }
    if (uri.scheme == 'https' ||
        (kDebugMode &&
            uri.scheme == 'http' &&
            const ['localhost', '127.0.0.1', '10.0.2.2'].contains(uri.host))) {
      return uri;
    }
    return null;
  }

  bool get configured => _base != null;

  Future<Uint8List?> profilePhoto(
    String token, {
    Uint8List? photo,
    bool remove = false,
  }) async {
    final base = _base;
    if (base == null) throw const ApiFailure(0);
    final uri = base.replace(
      path: '${base.path.replaceFirst(RegExp(r'/+$'), '')}/api/v1/perfil/foto',
    );
    final http.BaseRequest request;
    if (photo != null) {
      request = http.MultipartRequest('PUT', uri)
        ..files.add(
          http.MultipartFile.fromBytes('archivo', photo, filename: 'foto'),
        );
    } else {
      request = http.Request(remove ? 'DELETE' : 'GET', uri);
    }
    request.followRedirects = false;
    request.headers['Authorization'] = 'Bearer $token';
    final response = await client
        .send(request)
        .then(http.Response.fromStream)
        .timeout(const Duration(seconds: 15));
    if (response.statusCode == 204) return null;
    if (response.statusCode == 200 && !remove && photo == null)
      return response.bodyBytes;
    throw ApiFailure(response.statusCode);
  }

  Future<void> wakeRoutineService() async {
    if (_base?.host != 'fittrack-backend-126q.onrender.com') return;
    try {
      await client
          .get(
            Uri.https('fittrack-ml.onrender.com', '/api/v1/salud'),
            headers: const {'Cache-Control': 'no-cache'},
          )
          .timeout(const Duration(seconds: 90));
    } catch (_) {
      // The authenticated Spring health check determines readiness.
    }
  }

  Future<Map<String, dynamic>> request(
    String path, {
    Map<String, String>? body,
    String? accessToken,
  }) async => (await requestJson(
    'usuarios/$path',
    body: body,
    accessToken: accessToken,
  )) as Map<String, dynamic>;

  Future<Object?> requestJson(
    String path, {
    Map<String, Object?>? body,
    String? accessToken,
    String? method,
    int? expectedStatus,
    Map<String, String>? query,
  }) async {
    final base = _base;
    if (base == null) throw const ApiFailure(0);
    final request = http.Request(
      method ?? (body == null ? 'GET' : 'POST'),
      base.replace(
        path: '${base.path.replaceFirst(RegExp(r'/+$'), '')}/api/v1/$path',
        queryParameters: query,
      ),
    )..followRedirects = false;
    request.headers['Accept'] = 'application/json';
    if (accessToken != null) {
      request.headers['Authorization'] = 'Bearer $accessToken';
    }
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.body = jsonEncode(body);
    }
    final timeout =
        const {
          'usuarios/login',
          'usuarios/login/google',
          'usuarios/token/refresh',
        }.contains(path)
        ? const Duration(seconds: 90)
        : const Duration(seconds: 15);
    final response = await client
        .send(request)
        .then(http.Response.fromStream)
        .timeout(timeout);
    if (response.statusCode < 200 || response.statusCode >= 300) {
      var unverified = false;
      if (path == 'usuarios/login' && response.statusCode == 403) {
        try {
          final problem = jsonDecode(utf8.decode(response.bodyBytes));
          unverified = problem is Map && problem['detail'] == 'Debes verificar tu correo electrónico antes de iniciar sesión.';
        } on FormatException {
          // Keep the HTTP status when the server returns a non-JSON error.
        }
      }
      throw ApiFailure(response.statusCode, unverified: unverified);
    }
    if (expectedStatus != null && response.statusCode != expectedStatus) {
      throw const FormatException('Unexpected successful HTTP status');
    }
    if (response.statusCode == 204 || response.bodyBytes.isEmpty) return {};
    return jsonDecode(utf8.decode(response.bodyBytes));
  }
}

class FittrackUser {
  FittrackUser.fromJson(Map<String, dynamic> json)
    : id = json['idUsuario'] as int,
      email = json['correo'] as String,
      role = json['rol'] as String;

  final int id;
  final String email;
  final String role;
}

class SessionTokens {
  SessionTokens.fromJson(Map<String, dynamic> json)
    : access = json['accessToken'] as String,
      refresh = json['refreshToken'] as String {
    if (access.isEmpty || refresh.isEmpty || json['tipoToken'] != 'Bearer') {
      throw const FormatException('Invalid session response');
    }
  }

  final String access;
  final String refresh;
}

class AuthRepository {
  AuthRepository(this.api);

  final FittrackApi api;

  Future<SessionTokens> login(String email, String password) async =>
      SessionTokens.fromJson(
        await api.request(
          'login',
          body: {
            'correo': email,
            'contrasena': password,
            'dispositivo': 'FitTrack Android',
          },
        ),
      );

  Future<SessionTokens> loginGoogle(String idToken) async =>
      SessionTokens.fromJson(
        await api.request(
          'login/google',
          body: {'idToken': idToken, 'dispositivo': 'FitTrack Android'},
        ),
      );

  Future<SessionTokens> refresh(String token) async => SessionTokens.fromJson(
    await api.request('token/refresh', body: {'refreshToken': token}),
  );

  Future<FittrackUser> me(String token) async =>
      FittrackUser.fromJson(await api.request('me', accessToken: token));

  Future<void> logout(String token) async {
    await api.request('logout', body: {'refreshToken': token});
  }
}
