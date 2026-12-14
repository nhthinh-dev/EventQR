import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../config/app_config.dart';
import '../storage/token_storage.dart';

final tokenStorageProvider = Provider<TokenStorage>((ref) => TokenStorage());

// Enum quy định các loại tài khoản
enum AuthRole { guest, user, organizer, admin }

class AuthStateNotifier extends Notifier<AuthRole> {
  @override
  AuthRole build() => AuthRole.guest;
  
  void setRole(AuthRole role) {
    state = role;
  }
}

final authStateProvider = NotifierProvider<AuthStateNotifier, AuthRole>(() {
  return AuthStateNotifier();
});

final dioProvider = Provider<Dio>((ref) => createDio(
      baseUrl: AppConfig.baseUrl,
      storage: ref.watch(tokenStorageProvider),
      // Đăng xuất ngay lập tức
      onSessionExpired: () => ref.read(authStateProvider.notifier).setRole(AuthRole.guest),
    ));

/// Cùng ORIGIN = scheme + host + cổng (Uri.port trả cổng mặc định 80/443 khi URL không ghi cổng). Chỉ so host thì
/// một dịch vụ khác ở cổng khác, hay http:// thay cho https://, vẫn nhận được token.
bool isSameOrigin(Uri a, Uri b) => a.scheme == b.scheme && a.host == b.host && a.port == b.port;

Dio createDio({
  required String baseUrl,
  required TokenStorage storage,
  required void Function() onSessionExpired,
}) {
  final api = Uri.parse(baseUrl);
  final dio = Dio(BaseOptions(
    baseUrl: baseUrl,
    connectTimeout: const Duration(seconds: 10),
    receiveTimeout: const Duration(seconds: 10),
    headers: {'Content-Type': 'application/json'},
    // Không tự theo redirect: HttpClient của Dart mang theo header Authorization mà không qua interceptor (không kiểm
    // tra origin). API của app không dùng redirect nên 3xx là lỗi.
    followRedirects: false,
    maxRedirects: 0,
    validateStatus: (s) => s != null && s >= 200 && s < 300,
  ));

  dio.interceptors.add(InterceptorsWrapper(
    onRequest: (options, handler) async {
      final token = await storage.read();
      if (token != null && isSameOrigin(options.uri, api)) {
        options.headers['Authorization'] = 'Bearer $token';
      }
      handler.next(options);
    },
    onError: (error, handler) async {
      if (error.response?.statusCode == 401) {
        // Chỉ xóa phiên nếu token bị từ chối vẫn là token HIỆN TẠI: 401 về muộn của token cũ (vừa đổi mật khẩu hoặc
        // vừa đăng nhập lại) không được đăng xuất phiên mới.
        final sent = error.requestOptions.headers['Authorization'];
        final current = await storage.read();
        if (sent != null && sent == 'Bearer $current') {
          await storage.clear();
          onSessionExpired();
        }
      }
      handler.next(error);
    },
  ));

  return dio;
}
