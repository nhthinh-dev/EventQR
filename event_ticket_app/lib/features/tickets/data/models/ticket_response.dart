class TicketResponse {
  final int ticketId;
  final String ticketCode;
  final String status;
  final int eventId;
  final String eventTitle;
  final DateTime startTime;
  final DateTime endTime;
  final int cancelDeadlineHours;
  final String location;
  /// Bí mật ký QR động (chỉ chủ vé nhận được). null → vé cũ, hiển thị mã tĩnh.
  final String? qrSecret;

  TicketResponse({
    required this.ticketId,
    required this.ticketCode,
    required this.status,
    required this.eventId,
    required this.eventTitle,
    required this.startTime,
    required this.endTime,
    required this.cancelDeadlineHours,
    required this.location,
    this.qrSecret,
  });

  factory TicketResponse.fromJson(Map<String, dynamic> json) {
    return TicketResponse(
      ticketId: json['ticketId'],
      ticketCode: json['ticketCode'],
      status: json['status'],
      eventId: json['eventId'],
      eventTitle: json['eventTitle'],
      startTime: DateTime.parse(json['startTime']),
      endTime: DateTime.parse(json['endTime']),
      cancelDeadlineHours: json['cancelDeadlineHours'] ?? 72,
      location: json['location'],
      qrSecret: json['qrSecret'] as String?,
    );
  }
}
