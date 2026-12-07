import 'package:flutter/foundation.dart';

import 'profile_repository.dart';

class ProfileViewModel extends ChangeNotifier {
  ProfileViewModel(this.repository);

  final ProfileRepository repository;
  Profile? profile;
  Uint8List? photo;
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

  Future<void> loadPhoto() async {
    try {
      final session = repository.session;
      photo = await session.authorized(session.repository.api.profilePhoto);
      if (!_disposed) notifyListeners();
    } catch (_) {
      // The default avatar can still be displayed.
    }
  }

  Future<void> updatePhoto({Uint8List? bytes, bool remove = false}) async {
    final session = repository.session;
    await session.authorized(
      (token) => session.repository.api.profilePhoto(
        token,
        photo: bytes,
        remove: remove,
      ),
    );
    photo = remove ? null : bytes;
    if (!_disposed) notifyListeners();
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
