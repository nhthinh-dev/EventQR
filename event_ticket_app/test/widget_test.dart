import 'package:event_ticket_app/main.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('Chưa đăng nhập → mở app vào màn đăng nhập', (tester) async {
    await tester.pumpWidget(const ProviderScope(child: MyApp()));
    await tester.pumpAndSettle();
    expect(find.text('ĐĂNG NHẬP'), findsOneWidget);
  });
}
