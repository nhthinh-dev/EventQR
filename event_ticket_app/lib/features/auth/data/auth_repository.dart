import 'package:dio/dio.dart';
import 'package:flutter/painting.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../../../core/network/api_client.dart';
import '../../../core/storage/token_storage.dart';
import '../../../core/errors/app_exception.dart';

final authRepositoryProvider = Provider((ref) => AuthRepository(
      ref.watch(dioProvider),
      ref.watch(tokenStorageProvider),
      ref,
    ));

class AuthRepository {
  final Dio _dio;
  final TokenStorage _storage;
  final Ref _ref;

  AuthRepository(this._dio, this._storage, this._ref);

  Future<String> login(String email, String password) async {
    try {
      final response = await _dio.post('/api/auth/login', data: {
        'email': email,
        'password': password,
      });
      
      final token = response.data['token'] as String;
      final role = response.data['role'] as String;
      
      await _storage.save(token); 
      await _storage.saveRole(role);
      
      AuthRole authRole = AuthRole.user;
      if (role == 'ORGANIZER') authRole = AuthRole.organizer;
      if (role == 'ADMIN') authRole = AuthRole.admin;

      _ref.read(authStateProvider.notifier).setRole(authRole); 
      
      return response.data['name'] as String; 
    } on DioException catch (e) {
      throw AppException.fromDio(e); 
    }
  }

  Future<void> register(String name, String email, String password, String phone, String dob) async {
    try {
      await _dio.post('/api/auth/register', data: {
        'name': name,
        'email': email,
        'password': password,
        'phone': phone,
        'dob': dob,
      });
    } on DioException catch (e) {
      throw AppException.fromDio(e);
    }
  }

  /// Đăng xuất thật: báo server thu hồi mọi token của tài khoản (tăng token_version), rồi xoá token, quyền và
  /// ảnh đã cache trên máy. Lỗi mạng/401 vẫn tiếp tục xoá phía máy – người dùng luôn thoát được.
  Future<void> logout() async {
    try {
      await _dio.post('/api/auth/logout');
    } catch (_) {
      // bỏ qua: token có thể đã hết hạn / bị thu hồi / mất mạng
    }
    await _storage.clear();
    PaintingBinding.instance.imageCache.clear();
    PaintingBinding.instance.imageCache.clearLiveImages();
    _ref.read(authStateProvider.notifier).setRole(AuthRole.guest);
  }

  /// Đổi mật khẩu: server thu hồi mọi phiên cũ và trả token mới cho phiên hiện tại.
  Future<void> changePassword(String currentPassword, String newPassword) async {
    try {
      final response = await _dio.put('/api/users/me/password', data: {
        'currentPassword': currentPassword,
        'newPassword': newPassword,
      });
      await _storage.save(response.data['token'] as String);
    } on DioException catch (e) {
      throw AppException.fromDio(e);
    }
  }
}
