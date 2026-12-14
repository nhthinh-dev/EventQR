import 'package:event_ticket_app/core/config/app_config.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  String resolve(String url, {bool release = false, bool web = false}) =>
      AppConfig.resolveBaseUrl(envUrl: url, isRelease: release, isWeb: web);

  test('mặc định khi dev là HTTPS cổng 8443', () {
    expect(resolve(''), 'https://10.0.2.2:8443');
    expect(resolve('', web: true), 'https://localhost:8443');
  });

  test('release thiếu URL, hoặc URL không phải https → dừng', () {
    for (final bad in ['', 'http://api.vn', 'api.vn', 'https://', 'ftp://api.vn']) {
      expect(() => resolve(bad, release: true), throwsStateError, reason: bad);
    }
    expect(resolve('https://api.vn/', release: true), 'https://api.vn');
  });

  test('dev vẫn được chỉ định http:// tường minh', () {
    expect(resolve('http://192.168.1.15:8080'), 'http://192.168.1.15:8080');
  });
}
