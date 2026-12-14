import 'dart:async';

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
      
      _ref.read(authStateProvider.notifier).setRole(_roleOf(role));
      
      return response.data['name'] as String; 
    } on DioException catch (e) {
      throw AppException.fromDio(e); 
    }
  }

  static AuthRole _roleOf(String? role) => switch (role) {
        'ADMIN' => AuthRole.admin,
        'ORGANIZER' => AuthRole.organizer,
        'USER' => AuthRole.user,
        _ => AuthRole.guest,
      };

  /// Khôi phục phiên khi mở app: token còn trong máy được hỏi lại server, role lấy TỪ SERVER (không tin role đã lưu).
  /// 401 → interceptor đã xoá token. Mất mạng / server chậm quá [timeout] → về màn đăng nhập, token vẫn giữ cho lần
  /// mở sau. Không bao giờ ném lỗi để app luôn mở được.
  Future<void> restoreSession({Duration timeout = const Duration(seconds: 4)}) async {
    final cancel = CancelToken();
    Timer? timer;
    try {
      if (await _storage.read() == null) return;
      // Bấm giờ SAU khi đọc xong: lần đầu mở Keystore trên máy chậm có thể mất vài giây
      timer = Timer(timeout, cancel.cancel);
      final response = await _dio.get('/api/users/me', cancelToken: cancel);
      final role = response.data['role'] as String?;
      if (role != null) await _storage.saveRole(role);
      _ref.read(authStateProvider.notifier).setRole(_roleOf(role));
    } catch (_) {
      // giữ AuthRole.guest → màn đăng nhập
    } finally {
      timer?.cancel();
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
