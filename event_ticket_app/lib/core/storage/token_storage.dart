import 'package:flutter_secure_storage/flutter_secure_storage.dart';

class TokenStorage {
  static const _key = 'jwt_token';
  static const _roleKey = 'user_role'; // Chỉ để điều hướng giao diện – quyền thật do server kiểm tra

  // Android: flutter_secure_storage 10.x mã hóa AES-GCM, khóa được bọc bằng khóa RSA nằm trong Android Keystore.
  // iOS: Keychain, chỉ đọc được sau lần mở khóa đầu tiên và không chuyển sang máy khác.
  static const _storage = FlutterSecureStorage(
    aOptions: AndroidOptions(),
    iOptions: IOSOptions(accessibility: KeychainAccessibility.first_unlock_this_device),
  );

  Future<void> save(String token) => _storage.write(key: _key, value: token);
  Future<String?> read() => _storage.read(key: _key);
  
  Future<void> saveRole(String role) => _storage.write(key: _roleKey, value: role);
  Future<String?> readRole() => _storage.read(key: _roleKey);

  Future<void> clear() async {
    await _storage.delete(key: _key);
    await _storage.delete(key: _roleKey);
  }
}
