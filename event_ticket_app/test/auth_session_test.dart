import 'dart:async';
import 'dart:io';

import 'package:event_ticket_app/core/network/api_client.dart';
import 'package:event_ticket_app/core/storage/token_storage.dart';
import 'package:event_ticket_app/features/auth/data/auth_repository.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

class FakeStorage extends TokenStorage {
  String? token;
  String? role;
  Duration readDelay = Duration.zero;
  FakeStorage([this.token]);

  @override
  Future<void> save(String t) async => token = t;
  @override
  Future<String?> read() => Future.delayed(readDelay, () => token);
  @override
  Future<void> saveRole(String r) async => role = r;
  @override
  Future<String?> readRole() async => role;
  @override
  Future<void> clear() async => token = role = null;
}

/// Phase 6: token chỉ đi tới đúng server và vòng đời phiên – chạy với HttpServer thật (không mock Dio).
void main() {
  late HttpServer api;
  late HttpServer other;
  late List<String?> otherAuth;
  late void Function(HttpRequest) handle;

  setUp(() async {
    api = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    other = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    otherAuth = [];
    other.listen((r) {
      otherAuth.add(r.headers.value('authorization'));
      r.response.close();
    });
    api.listen((r) => handle(r));
  });

  tearDown(() async {
    await api.close(force: true);
    await other.close(force: true);
  });

  String url(HttpServer s) => 'http://127.0.0.1:${s.port}';

  void reply(HttpRequest r, int status, [String body = '{}']) {
    r.response.statusCode = status;
    r.response.headers.contentType = ContentType.json;
    r.response.write(body);
    r.response.close();
  }

  test('gắn token cho API, KHÔNG gắn khi gọi origin khác', () async {
    String? seen;
    handle = (r) {
      seen = r.headers.value('authorization');
      reply(r, 200);
    };
    final dio = createDio(baseUrl: url(api), storage: FakeStorage('T1'), onSessionExpired: () {});
    await dio.get('/x');
    expect(seen, 'Bearer T1');
    await dio.get('${url(other)}/x');
    expect(otherAuth, [null]);
  });

  test('redirect 302 là lỗi và không mang token sang cổng khác', () async {
    handle = (r) {
      r.response.statusCode = 302;
      r.response.headers.set('location', '${url(other)}/steal');
      r.response.close();
    };
    final dio = createDio(baseUrl: url(api), storage: FakeStorage('T1'), onSessionExpired: () {});
    await expectLater(dio.get('/x'), throwsA(anything));
    expect(otherAuth, isEmpty);
  });

  test('isSameOrigin so cả scheme, host và cổng', () {
    final a = Uri.parse('https://api.vn');
    expect(isSameOrigin(Uri.parse('https://api.vn:443/x'), a), isTrue);
    for (final u in ['http://api.vn', 'https://api.vn:8443', 'https://api.vn.evil.com', 'https://evil.com/api.vn']) {
      expect(isSameOrigin(Uri.parse(u), a), isFalse, reason: u);
    }
  });

  test('401 của token cũ không đăng xuất phiên mới; 401 của token hiện tại thì có', () async {
    final storage = FakeStorage('OLD');
    var expired = 0;
    handle = (r) {
      storage.token = 'NEW'; // đổi mật khẩu xong trong lúc request cũ đang bay
      reply(r, 401);
    };
    final dio = createDio(baseUrl: url(api), storage: storage, onSessionExpired: () => expired++);
    await expectLater(dio.get('/x'), throwsA(anything));
    expect((storage.token, expired), ('NEW', 0));
    await expectLater(dio.get('/x'), throwsA(anything));
    expect((storage.token, expired), (null, 1));
  });

  group('restoreSession', () {
    ProviderContainer containerWith(FakeStorage s) {
      final c = ProviderContainer(overrides: [
        tokenStorageProvider.overrideWithValue(s),
        dioProvider.overrideWith((ref) => createDio(
            baseUrl: url(api),
            storage: s,
            onSessionExpired: () => ref.read(authStateProvider.notifier).setRole(AuthRole.guest))),
      ]);
      addTearDown(c.dispose);
      return c;
    }

    test('role lấy từ server, không tin role đã lưu', () async {
      handle = (r) => reply(r, 200, '{"role":"USER"}');
      final s = FakeStorage('T1')..role = 'ADMIN';
      final c = containerWith(s);
      await c.read(authRepositoryProvider).restoreSession();
      expect(c.read(authStateProvider), AuthRole.user);
      expect(s.role, 'USER');
    });

    test('token bị thu hồi → xoá token, về đăng nhập', () async {
      handle = (r) => reply(r, 401);
      final s = FakeStorage('T1');
      final c = containerWith(s);
      await c.read(authRepositoryProvider).restoreSession();
      expect((c.read(authStateProvider), s.token), (AuthRole.guest, null));
    });

    test('không có token → không gọi server', () async {
      var calls = 0;
      handle = (r) {
        calls++;
        reply(r, 200);
      };
      final c = containerWith(FakeStorage());
      await c.read(authRepositoryProvider).restoreSession();
      expect((c.read(authStateProvider), calls), (AuthRole.guest, 0));
    });

    test('Keystore khởi tạo chậm không ăn vào thời gian chờ mạng', () async {
      handle = (r) => reply(r, 200, '{"role":"USER"}');
      final s = FakeStorage('T1')..readDelay = const Duration(milliseconds: 600);
      final c = containerWith(s);
      final done = c.read(authRepositoryProvider).restoreSession(timeout: const Duration(milliseconds: 500));
      Timer(const Duration(milliseconds: 601), () => s.readDelay = Duration.zero); // chỉ lần đọc đầu chậm
      await done;
      expect(c.read(authStateProvider), AuthRole.user);
    });

    test('server treo → không chặn mở app, giữ token', () async {
      handle = (_) {}; // không bao giờ trả lời
      final s = FakeStorage('T1');
      final c = containerWith(s);
      final sw = Stopwatch()..start();
      await c.read(authRepositoryProvider).restoreSession(timeout: const Duration(milliseconds: 300));
      expect(sw.elapsedMilliseconds, lessThan(3000));
      expect((c.read(authStateProvider), s.token), (AuthRole.guest, 'T1'));
    });
  });
}
