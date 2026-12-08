import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import '../data/admin_repository.dart';

/// Tab "Nhật ký" của Admin: xem nhật ký truy vết (đăng nhập, đặt vé, check-in, từ chối truy cập…).
class AuditLogTab extends ConsumerStatefulWidget {
  const AuditLogTab({super.key});

  @override
  ConsumerState<AuditLogTab> createState() => _AuditLogTabState();
}

class _AuditLogTabState extends ConsumerState<AuditLogTab> {
  static const _actions = <String>[
    'LOGIN_SUCCESS', 'LOGIN_FAILED', 'LOGIN_LOCKED', 'LOGIN_RATE_LIMITED', 'LOGOUT', 'REGISTER',
    'PASSWORD_CHANGED', 'BOOKING_CREATED', 'BOOKING_FAILED', 'BOOKING_CANCELLED', 'TICKET_VERIFY_FAILED',
    'CHECKIN_SUCCESS', 'CHECKIN_FAILED', 'USER_CREATED', 'USER_LOCK_TOGGLED', 'EVENT_CREATED', 'EVENT_UPDATED',
    'EVENT_DELETED', 'ACCESS_DENIED',
  ];

  String? _action;
  int _page = 0;
  bool _last = true;
  bool _loading = true;
  String? _error;
  List<dynamic> _logs = [];

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final data = await ref.read(adminRepositoryProvider).getAuditLogs(action: _action, page: _page, size: 30);
      _logs = data['content'] as List<dynamic>;
      _last = data['last'] == true;
    } catch (e) {
      _error = e.toString();
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(12, 8, 12, 0),
          child: Row(
            children: [
              const Text('Hành động: '),
              const SizedBox(width: 8),
              Expanded(
                child: DropdownButton<String?>(
                  isExpanded: true,
                  value: _action,
                  items: [
                    const DropdownMenuItem<String?>(value: null, child: Text('Tất cả')),
                    ..._actions.map((a) => DropdownMenuItem<String?>(value: a, child: Text(a))),
                  ],
                  onChanged: (v) {
                    _action = v;
                    _page = 0;
                    _load();
                  },
                ),
              ),
            ],
          ),
        ),
        Expanded(child: _body()),
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            TextButton.icon(
              onPressed: _page > 0 && !_loading ? () { _page--; _load(); } : null,
              icon: const Icon(Icons.chevron_left),
              label: const Text('Trước'),
            ),
            Text('Trang ${_page + 1}'),
            TextButton.icon(
              onPressed: !_last && !_loading ? () { _page++; _load(); } : null,
              icon: const Icon(Icons.chevron_right),
              label: const Text('Sau'),
            ),
          ],
        ),
      ],
    );
  }

  Widget _body() {
    if (_loading) return const Center(child: CircularProgressIndicator());
    if (_error != null) return Center(child: Text('Lỗi: $_error'));
    if (_logs.isEmpty) return const Center(child: Text('Chưa có nhật ký.'));
    return RefreshIndicator(
      onRefresh: _load,
      child: ListView.separated(
        itemCount: _logs.length,
        separatorBuilder: (_, __) => const Divider(height: 1),
        itemBuilder: (context, i) {
          final l = _logs[i] as Map<String, dynamic>;
          final ok = l['result'] == 'SUCCESS';
          final target = l['targetType'] != null ? '${l['targetType']}#${l['targetId'] ?? '-'}' : '';
          return ListTile(
            dense: true,
            leading: Icon(ok ? Icons.check_circle : Icons.error, color: ok ? Colors.green : Colors.red),
            title: Text('${l['action']}  $target', style: const TextStyle(fontWeight: FontWeight.bold)),
            subtitle: Text([
              '${l['createdAt']}',
              if (l['actorEmail'] != null) 'Người dùng: ${l['actorEmail']}',
              if (l['errorCode'] != null) 'Mã lỗi: ${l['errorCode']}',
              if (l['ip'] != null) 'IP: ${l['ip']}',
              if (l['details'] != null) '${l['details']}',
            ].join('\n')),
            isThreeLine: true,
          );
        },
      ),
    );
  }
}
