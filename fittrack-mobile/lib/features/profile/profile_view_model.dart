import 'package:flutter/foundation.dart';

import 'profile_repository.dart';

class ProfileViewModel extends ChangeNotifier {
  ProfileViewModel(this.repository);

  final ProfileRepository repository;
  Profile? profile;
  bool loading = false;
  bool failed = false;
  bool deferred = false;
  bool _disposed = false;

  Future<void> load() async {
    if (loading) return;
    loading = true;
    failed = false;
    notifyListeners();
    try {
      profile = await repository.load();
    } catch (_) {
      failed = true;
    } finally {
      loading = false;
      if (!_disposed) notifyListeners();
    }
  }

  Future<Profile> save(Map<String, Object?> input) async {
    final result = await repository.save(input);
    profile = result;
    failed = false;
    if (!_disposed) notifyListeners();
    return result;
  }

  void defer() {
    deferred = true;
    notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }
}
