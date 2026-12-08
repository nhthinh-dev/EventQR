import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../network/api_client.dart';

/// Ảnh check-in là ảnh RIÊNG TƯ: mỗi lần hiển thị đều gọi lại API (server kiểm tra quyền lại – organizer bị gỡ
/// khỏi sự kiện nhận 403). KHÔNG dùng Image.network/NetworkImage: khóa ImageCache của nó không gồm header
/// Authorization, nên ảnh đã xem vẫn hiện lại từ cache sau khi mất quyền. Đi qua Dio của app → gắn token, cùng
/// baseUrl và cùng xử lý 401 như mọi lời gọi khác. Tải được cả URL cũ `/uploads/<file>` lẫn URL mới.
class AuthNetworkImage extends ConsumerStatefulWidget {
  final String path;
  final double? width;
  final double? height;
  final BoxFit? fit;
  final double errorIconSize;

  const AuthNetworkImage(this.path,
      {super.key, this.width, this.height, this.fit, this.errorIconSize = 24});

  @override
  ConsumerState<AuthNetworkImage> createState() => _AuthNetworkImageState();
}

class _AuthNetworkImageState extends ConsumerState<AuthNetworkImage> {
  late Future<Uint8List> _bytes;

  @override
  void initState() {
    super.initState();
    _bytes = _load();
  }

  @override
  void didUpdateWidget(AuthNetworkImage old) {
    super.didUpdateWidget(old);
    if (old.path != widget.path) _bytes = _load();
  }

  Future<Uint8List> _load() async {
    final res = await ref.read(dioProvider).get<List<int>>(widget.path,
        options: Options(responseType: ResponseType.bytes));
    return Uint8List.fromList(res.data!);
  }

  @override
  Widget build(BuildContext context) => FutureBuilder<Uint8List>(
        future: _bytes,
        builder: (context, snap) {
          // Khi path đổi, FutureBuilder vẫn giữ data của future CŨ trong lúc chờ → chỉ vẽ khi future HIỆN TẠI xong,
          // để không bao giờ hiện ảnh của dòng khác (hay ảnh chưa được kiểm tra quyền lại).
          if (snap.connectionState != ConnectionState.done) {
            return SizedBox(
                width: widget.width,
                height: widget.height,
                child: const Center(child: CircularProgressIndicator(strokeWidth: 2)));
          }
          if (snap.hasError || !snap.hasData) {
            return Icon(Icons.broken_image, size: widget.errorIconSize);
          }
          // MemoryImage so khóa cache theo ĐỐI TƯỢNG bytes → mỗi lần tải là một mục mới, không dùng lại ảnh cũ.
          return Image.memory(snap.data!,
              key: ValueKey(widget.path),
              width: widget.width,
              height: widget.height,
              fit: widget.fit,
              gaplessPlayback: false,
              errorBuilder: (_, __, ___) => Icon(Icons.broken_image, size: widget.errorIconSize));
        },
      );
}
