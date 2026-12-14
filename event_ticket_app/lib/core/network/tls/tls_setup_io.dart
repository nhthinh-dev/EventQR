import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

const _useDevCa = bool.fromEnvironment('USE_DEV_CA', defaultValue: kDebugMode);

/// Tin thêm CA dev (backend/scripts/make-dev-cert.ps1) cho MỌI HttpClient: Dio lẫn Image.network.
/// Bản release không bao giờ tin CA dev, kể cả khi build nhầm với USE_DEV_CA=true.
Future<void> setupTls() async {
  if (kReleaseMode || !_useDevCa) return;
  // iOS chỉ nhận MỘT chứng chỉ DER; Android/desktop nhận PEM
  final asset = Platform.isIOS ? 'assets/certs/dev_root_ca.der' : 'assets/certs/dev_root_ca.pem';
  final ByteData cert;
  try {
    cert = await rootBundle.load(asset);
  } on FlutterError {
    debugPrint('Không có $asset – chạy backend/scripts/make-dev-cert.ps1 rồi build lại app để gọi được HTTPS dev.');
    return;
  }
  HttpOverrides.global = DevCaOverrides(SecurityContext(withTrustedRoots: true)
    ..setTrustedCertificatesBytes(cert.buffer.asUint8List(cert.offsetInBytes, cert.lengthInBytes)));
}

class DevCaOverrides extends HttpOverrides {
  final SecurityContext _context;
  DevCaOverrides(this._context);

  @override
  HttpClient createHttpClient(SecurityContext? context) => super.createHttpClient(context ?? _context);
}
