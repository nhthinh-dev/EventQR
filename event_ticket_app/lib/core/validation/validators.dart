import 'dart:convert';

/// Quy tắc kiểm tra đầu vào – TRÙNG với backend (PasswordPolicy, ValidationPatterns) để báo lỗi sớm.
/// Server vẫn kiểm tra lại; đây chỉ là tiện ích cho người dùng.
class Validators {
  Validators._();

  static final _passwordRe = RegExp(r'^(?=.*[A-Za-z])(?=.*\d).{8,72}$');
  static final _phoneRe = RegExp(r'^(\+84|0)\d{9,10}$');
  static final _emailRe = RegExp(r'^[^@\s]+@[^@\s]+\.[^@\s]+$');

  /// Mật khẩu TẠO MỚI: 8–72 ký tự, có chữ và số, tối đa 72 byte UTF-8 (giới hạn của BCrypt).
  static String? newPassword(String? v) {
    final p = v ?? '';
    if (!_passwordRe.hasMatch(p) || utf8.encode(p).length > 72) {
      return 'Mật khẩu phải từ 8–72 ký tự, gồm cả chữ và số';
    }
    return null;
  }

  /// Số điện thoại: bỏ trống hoặc +84/0 + 9–10 chữ số.
  static String? phone(String? v) {
    final p = (v ?? '').trim();
    if (p.isEmpty || _phoneRe.hasMatch(p)) return null;
    return 'Số điện thoại không hợp lệ';
  }

  static String? email(String? v) {
    final e = (v ?? '').trim();
    if (e.isEmpty) return 'Email không được để trống';
    if (e.length > 150 || !_emailRe.hasMatch(e)) return 'Email không đúng định dạng';
    return null;
  }

  static String? name(String? v) {
    final n = (v ?? '').trim();
    if (n.isEmpty) return 'Tên không được để trống';
    if (n.length > 100) return 'Tên không vượt quá 100 ký tự';
    return null;
  }

  /// Lỗi đầu tiên trong danh sách (null nếu tất cả hợp lệ).
  static String? firstError(List<String? Function()> checks) {
    for (final c in checks) {
      final e = c();
      if (e != null) return e;
    }
    return null;
  }
}
