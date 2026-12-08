import 'dart:convert';

import 'package:crypto/crypto.dart';

/// Hằng số GIAO THỨC – phải trùng QrTokenService.STEP_SECONDS ở backend (không cấu hình riêng một phía).
const int kQrStepSeconds = 30;

/// QR động: `EQR1.<ticketCode>.<window>.<sig>`, sig = base64url(HMAC-SHA256(qrSecret, "code.window"))[0..16 byte].
/// Sinh ngay trên máy (giống TOTP) nên vẫn hiển thị được khi mạng ở cổng sự kiện yếu.
String buildQrPayload(String ticketCode, String qrSecret, int epochSeconds) {
  final window = epochSeconds ~/ kQrStepSeconds;
  final key = base64Url.decode(base64Url.normalize(qrSecret));
  final mac = Hmac(sha256, key).convert(utf8.encode('$ticketCode.$window')).bytes;
  final sig = base64Url.encode(mac.sublist(0, 16)).replaceAll('=', '');
  return 'EQR1.$ticketCode.$window.$sig';
}
