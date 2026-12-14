import 'package:flutter/foundation.dart';

class AppConfig {
  static const _envUrl = String.fromEnvironment('API_BASE_URL');

  /// Đổi server bằng `--dart-define=API_BASE_URL=https://...` (máy thật, production), không sửa file này.
  static final String baseUrl = resolveBaseUrl(envUrl: _envUrl, isRelease: kReleaseMode, isWeb: kIsWeb);

  /// Bản release dừng ngay khi mở nếu thiếu API_BASE_URL (địa chỉ dev cũng là https:// nên chỉ kiểm tra scheme thì không
  /// bắt được) hoặc URL không phải HTTPS.
  @visibleForTesting
  static String resolveBaseUrl({required String envUrl, required bool isRelease, required bool isWeb}) {
    if (envUrl.isEmpty) {
      if (isRelease) {
        throw StateError('Bản release phải build với --dart-define=API_BASE_URL=https://<domain>');
      }
      return isWeb ? 'https://localhost:8443' : 'https://10.0.2.2:8443';
    }
    final uri = Uri.tryParse(envUrl);
    if (uri == null || uri.host.isEmpty || !(uri.isScheme('https') || (uri.isScheme('http') && !isRelease))) {
      throw StateError('API_BASE_URL không hợp lệ (bản release bắt buộc https://): $envUrl');
    }
    // URL ảnh được ghép dạng baseUrl + "/uploads/..."
    return envUrl.replaceFirst(RegExp(r'/+$'), '');
  }
}
