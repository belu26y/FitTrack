import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import 'auth_repository.dart';

enum LoginIssue {
  credentials,
  connection,
  unverified,
  expired,
  googleLinkRequired,
}

class SessionViewModel extends ChangeNotifier {
  SessionViewModel(this.repository, this.storage);

  static const _refreshKey = 'fittrack.refresh';
  final AuthRepository repository;
  final FlutterSecureStorage storage;
  bool _disposed = false;
  FittrackUser? user;
  bool initializing = true;
  bool busy = false;
  LoginIssue? issue;
  String? _access;
  Future<SessionTokens>? _rotation;
  int _generation = 0;

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }

  @override
  void notifyListeners() {
    if (!_disposed) super.notifyListeners();
  }

  Future<void> restore() async {
    try {
      if (repository.api.configured &&
          await storage.containsKey(key: _refreshKey)) {
        await _refresh();
        user = await authorized(repository.me);
      }
    } on ApiFailure catch (error) {
      issue = error.status == 401 ? LoginIssue.expired : LoginIssue.connection;
    } catch (_) {
      issue = LoginIssue.connection;
    } finally {
      initializing = false;
      notifyListeners();
    }
  }

  Future<void> login(String email, String password) =>
      _login(() => repository.login(email, password));

  Future<void> loginGoogle(String idToken) =>
      _login(() => repository.loginGoogle(idToken), google: true);

  Future<void> _login(
    Future<SessionTokens> Function() request, {
    bool google = false,
  }) async {
    if (busy || initializing) return;
    busy = true;
    issue = null;
    notifyListeners();
    try {
      await _accept(await request());
      user = await authorized(repository.me);
    } on ApiFailure catch (error) {
      if (_access != null) await _clear();
      issue = google && error.status == 409
          ? LoginIssue.googleLinkRequired
          : error.unverified
          ? LoginIssue.unverified
          : const [400, 401, 403, 429].contains(error.status)
          ? LoginIssue.credentials
          : LoginIssue.connection;
    } catch (_) {
      if (_access != null) await _clear();
      issue = LoginIssue.connection;
    } finally {
      busy = false;
      notifyListeners();
    }
  }

  Future<T> authorized<T>(Future<T> Function(String) request) async {
    final token = _access;
    final generation = _generation;
    if (token == null) throw const ApiFailure(401);
    try {
      return await request(token);
    } on ApiFailure catch (error) {
      if (error.status != 401 || generation != _generation) rethrow;
      if (token == _access) await _refresh();
      final retry = _access;
      if (retry == null || generation != _generation) {
        throw const ApiFailure(401);
      }
      try {
        return await request(retry);
      } on ApiFailure catch (error) {
        if (error.status == 401 &&
            generation == _generation &&
            retry == _access) {
          await _expire();
        }
        rethrow;
      }
    }
  }

  Future<SessionTokens> _refresh() => _rotation ??= _rotate();

  Future<SessionTokens> _rotate() async {
    final generation = _generation;
    try {
      final token = await storage.read(key: _refreshKey);
      if (token == null) throw const ApiFailure(401);
      final session = await repository.refresh(token);
      if (generation == _generation) await _accept(session);
      return session;
    } on ApiFailure catch (error) {
      if (error.status == 401 && generation == _generation) await _expire();
      rethrow;
    } finally {
      _rotation = null;
    }
  }

  Future<void> _accept(SessionTokens session) async {
    await storage.write(key: _refreshKey, value: session.refresh);
    _access = session.access;
  }

  Future<void> _clear() async {
    _generation++;
    user = null;
    _access = null;
    await storage.delete(key: _refreshKey);
  }

  Future<void> _expire() async {
    issue = LoginIssue.expired;
    await _clear();
    notifyListeners();
  }

  Future<void> logout() async {
    if (busy) return;
    busy = true;
    issue = null;
    final rotation = _rotation;
    final stored = storage.read(key: _refreshKey);
    _generation++;
    user = null;
    _access = null;
    notifyListeners();
    try {
      var refresh = await stored;
      if (rotation != null) {
        try {
          refresh = (await rotation).refresh;
        } catch (_) {
          // Revoke the last known token if rotation failed.
        }
      }
      _access = null;
      await storage.delete(key: _refreshKey);
      if (refresh != null) {
        try {
          await repository.logout(refresh);
        } catch (_) {
          // Local sign-out remains available offline.
        }
      }
    } catch (_) {
      issue = LoginIssue.connection;
    } finally {
      busy = false;
      notifyListeners();
    }
  }
}
