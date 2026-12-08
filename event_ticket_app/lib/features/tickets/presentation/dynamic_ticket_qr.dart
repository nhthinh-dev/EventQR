import 'dart:async';

import 'package:flutter/material.dart';
import 'package:qr_flutter/qr_flutter.dart';

import '../data/models/ticket_response.dart';
import '../domain/qr_payload.dart';

/// QR vé tự làm mới mỗi 30 giây khi vé có qrSecret (ảnh chụp màn hình hết hạn sau ~3 phút).
/// Vé cũ chưa có secret: hiển thị mã tĩnh như trước.
class DynamicTicketQr extends StatefulWidget {
  final TicketResponse ticket;
  final double size;

  const DynamicTicketQr({super.key, required this.ticket, this.size = 200});

  @override
  State<DynamicTicketQr> createState() => _DynamicTicketQrState();
}

class _DynamicTicketQrState extends State<DynamicTicketQr> {
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    if (widget.ticket.qrSecret != null) {
      _timer = Timer.periodic(const Duration(seconds: 1), (_) {
        if (mounted) setState(() {});
      });
    }
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final t = widget.ticket;
    final now = DateTime.now().toUtc().millisecondsSinceEpoch ~/ 1000;
    final data = t.qrSecret == null ? t.ticketCode : buildQrPayload(t.ticketCode, t.qrSecret!, now);
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: widget.size + 16,
          height: widget.size + 16,
          padding: const EdgeInsets.all(8),
          color: Colors.white,
          child: QrImageView(data: data, version: QrVersions.auto, size: widget.size),
        ),
        if (t.qrSecret != null) ...[
          const SizedBox(height: 8),
          Text('Mã tự làm mới sau ${kQrStepSeconds - now % kQrStepSeconds}s',
              style: const TextStyle(fontSize: 12, color: Colors.grey)),
        ],
      ],
    );
  }
}
