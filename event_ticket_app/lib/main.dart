import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'core/config/app_config.dart';
import 'core/network/tls/tls_setup.dart';
import 'core/router/app_router.dart';
import 'core/theme/app_theme.dart';
import 'features/auth/data/auth_repository.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  AppConfig.baseUrl; // cấu hình sai → dừng ngay khi mở app, không đợi tới lần gọi API đầu tiên
  await setupTls();
  // Trước frame đầu tiên (đang hiện splash): còn phiên hợp lệ thì vào thẳng màn hình theo role
  final container = ProviderContainer();
  await container.read(authRepositoryProvider).restoreSession();
  runApp(UncontrolledProviderScope(container: container, child: const MyApp()));
}

class MyApp extends ConsumerWidget {
  const MyApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final router = ref.watch(goRouterProvider);
    
    return MaterialApp.router(
      title: 'Event Ticket QR',
      theme: AppTheme.lightTheme,
      debugShowCheckedModeBanner: false,
      routerConfig: router, // Sử dụng GoRouter
    );
  }
}
