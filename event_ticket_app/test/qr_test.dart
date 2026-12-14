import 'package:event_ticket_app/features/tickets/data/models/ticket_response.dart';
import 'package:event_ticket_app/features/tickets/domain/qr_payload.dart';
import 'package:event_ticket_app/features/tickets/presentation/dynamic_ticket_qr.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:qr_flutter/qr_flutter.dart';

TicketResponse ticket(String? secret) => TicketResponse(
      ticketId: 1,
      ticketCode: 'EVT-2026-K7QM-4XRT-9BZD',
      status: 'VALID',
      eventId: 1,
      eventTitle: 'Sự kiện',
      startTime: DateTime(2026),
      endTime: DateTime(2026),
      cancelDeadlineHours: 72,
      location: 'Hà Nội',
      qrSecret: secret,
    );

void main() {
  // QrImageView dùng LayoutBuilder nên AlertDialog sẽ vỡ layout nếu không bọc kích thước cố định
  for (final secret in [null, 'AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=']) {
    testWidgets('Hộp thoại QR hiển thị được, ${secret == null ? 'mã tĩnh' : 'mã động'}', (tester) async {
      await tester.pumpWidget(MaterialApp(
        home: Builder(
          builder: (context) => ElevatedButton(
            onPressed: () => showDialog(
              context: context,
              builder: (_) => AlertDialog(
                content: Column(
                    mainAxisSize: MainAxisSize.min, children: [DynamicTicketQr(ticket: ticket(secret))]),
              ),
            ),
            child: const Text('Show'),
          ),
        ),
      ));
      await tester.tap(find.text('Show'));
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
      expect(find.byType(QrImageView), findsOneWidget);
      expect(find.textContaining('tự làm mới'), secret == null ? findsNothing : findsOneWidget);
      expect(kQrStepSeconds, 30);
    });
  }
}
