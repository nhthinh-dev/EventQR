import 'package:event_ticket_app/features/tickets/domain/qr_payload.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  // Cùng véc-tơ với QrTokenServiceTest.sharedVectorMatchesFlutter (backend) → hai phía ký giống hệt nhau
  test('QR động khớp backend', () {
    expect(
      buildQrPayload('EVT-2026-K7QM-4XRT-9BZD', 'AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8', 1800000000),
      'EQR1.EVT-2026-K7QM-4XRT-9BZD.60000000.4h09fMlQDeu6O3i7HKyB_A',
    );
    // Cùng cửa sổ 30 giây → cùng chuỗi; sang cửa sổ mới → đổi
    expect(buildQrPayload('A', 'AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8', 1800000029),
        buildQrPayload('A', 'AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8', 1800000000));
    expect(buildQrPayload('A', 'AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8', 1800000030),
        isNot(buildQrPayload('A', 'AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8', 1800000000)));
  });
}
