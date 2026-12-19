import 'dart:io';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:http_parser/http_parser.dart';
import 'package:image_picker/image_picker.dart';
import 'package:uuid/uuid.dart';

import '../../core/session.dart';
import '../../core/widgets.dart';
import 'portal.dart';

class TicketThread extends ConsumerStatefulWidget {
  const TicketThread({super.key, required this.ticketId, required this.status});
  final String ticketId;
  final String status;

  @override
  ConsumerState<TicketThread> createState() => _TicketThreadState();
}

class _TicketThreadState extends ConsumerState<TicketThread> {
  final _body = TextEditingController();
  final _messages = <Json>[];
  int _page = 0;
  int _pages = 1;
  bool _loading = true;
  bool _sending = false;
  String? _error;
  String? _operation;
  Uint8List? _photo;

  bool get _open => widget.status == 'OPEN' || widget.status == 'IN_PROGRESS';

  AquaApi get _api => ref.read(sessionProvider).api;

  @override
  void initState() {
    super.initState();
    _load(reset: true);
  }

  @override
  void dispose() {
    _body.dispose();
    super.dispose();
  }

  Future<void> _load({bool reset = false}) async {
    setState(() {
      _loading = true;
      _error = null;
      if (reset) {
        _page = 0;
        _messages.clear();
      }
    });
    try {
      if (!ref.read(sessionProvider).can(Resource.tickets.read)) {
        throw const ApiFailure(403);
      }
      final data = await _api.get(
          'me/support/tickets/${widget.ticketId}/messages',
          query: {'page': _page, 'size': 20}) as Json;
      if (!mounted) return;
      setState(() {
        _messages.addAll(records(data['content']));
        _pages = data['totalPages'] as int;
        _loading = false;
      });
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = error.toString();
      });
    }
  }

  Future<void> _pick() async {
    final XFile? image;
    try {
      image = await ImagePicker().pickImage(
          source: ImageSource.camera,
          maxWidth: 1800,
          maxHeight: 1800,
          imageQuality: 85,
          requestFullMetadata: false);
    } catch (_) {
      if (mounted) {
        setState(
            () => _error = 'Camera unavailable. Check the camera permission.');
      }
      return;
    }
    if (image == null || !mounted) return;
    try {
      if (await image.length() > 10 * 1024 * 1024) {
        setState(() => _error = 'Photo exceeds 10 MB.');
        return;
      }
      final bytes = await image.readAsBytes();
      if (bytes.length < 3 || bytes[0] != 0xff || bytes[1] != 0xd8) {
        setState(() => _error = 'The camera must provide a JPEG photo.');
        return;
      }
      setState(() {
        _photo = bytes;
        _operation = null;
        _error = null;
      });
    } finally {
      final temp = File(image.path);
      if (await temp.exists()) await temp.delete();
    }
  }

  Future<void> _send() async {
    final text = _body.text.trim();
    if (_sending || text.isEmpty || text.length > 2000) return;
    final confirmed = await confirmAction(context, 'Send reply?',
        'Your utility will see this message${_photo == null ? '' : ' and photo'}.');
    if (!confirmed || !mounted) return;
    setState(() => _sending = true);
    _operation ??= const Uuid().v4();
    try {
      if (!ref.read(sessionProvider).can(Resource.tickets.create!)) {
        throw const ApiFailure(403);
      }
      await _api.post('me/support/tickets/${widget.ticketId}/messages',
          data: FormData.fromMap({
            'operationId': _operation,
            'body': text,
            if (_photo != null)
              'photo': MultipartFile.fromBytes(_photo!,
                  filename: 'ticket.jpg',
                  contentType: MediaType('image', 'jpeg')),
          }));
      if (!mounted) return;
      _body.clear();
      setState(() {
        _photo = null;
        _operation = null;
        _sending = false;
      });
      await _load(reset: true);
    } catch (error) {
      if (!mounted) return;
      setState(() {
        _sending = false;
        _error = error.toString();
      });
    }
  }

  Future<void> _showPhoto(String messageId) async {
    try {
      if (!ref.read(sessionProvider).can(Resource.tickets.read)) {
        throw const ApiFailure(403);
      }
      final bytes = await _api.photo(
          'me/support/tickets/${widget.ticketId}/messages/$messageId/photo');
      if (!mounted) return;
      await showDialog<void>(
          context: context,
          builder: (context) =>
              Dialog(child: InteractiveViewer(child: Image.memory(bytes))));
    } catch (error) {
      if (mounted) setState(() => _error = error.toString());
    }
  }

  @override
  Widget build(BuildContext context) {
    final canReply =
        _open && ref.watch(sessionProvider).can(Resource.tickets.create!);
    return SectionCard(
        title: 'Conversation',
        child:
            Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          const Text('Newest messages first. Only public replies are shown.'),
          if (_error != null) ErrorNotice(_error!, () => _load(reset: true)),
          if (_loading && _messages.isEmpty) const LinearProgressIndicator(),
          if (!_loading && _messages.isEmpty && _error == null)
            const EmptyNotice('No messages yet.'),
          for (final message in _messages)
            ListTile(
                contentPadding: EdgeInsets.zero,
                title:
                    Text(message['authorType'] == 'STAFF' ? 'Utility' : 'You'),
                subtitle: Text('${message['body']}'),
                trailing: message['hasPhoto'] == true
                    ? IconButton(
                        tooltip: 'View photo',
                        icon: const Icon(Icons.photo_outlined),
                        onPressed: () => _showPhoto('${message['id']}'))
                    : null),
          if (_page + 1 < _pages)
            TextButton(
                onPressed: _loading
                    ? null
                    : () {
                        _page += 1;
                        _load();
                      },
                child: const Text('Older messages')),
          if (!_open)
            const EmptyNotice('This ticket is no longer open for replies.'),
          if (canReply) ...[
            TextField(
                controller: _body,
                maxLength: 2000,
                maxLines: 4,
                decoration: const InputDecoration(
                    labelText: 'Reply',
                    hintText: 'Add information your utility requested')),
            if (_photo != null)
              ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.photo),
                  title: const Text('Photo attached'),
                  trailing: IconButton(
                      tooltip: 'Remove photo',
                      icon: const Icon(Icons.close),
                      onPressed: () => setState(() {
                            _photo = null;
                            _operation = null;
                          }))),
            Wrap(spacing: 8, children: [
              OutlinedButton.icon(
                  onPressed: _sending ? null : _pick,
                  icon: const Icon(Icons.photo_camera_outlined),
                  label: const Text('Add photo')),
              FilledButton(
                  onPressed: _sending ? null : _send,
                  child: Text(_sending ? 'Sending…' : 'Send reply')),
            ]),
          ],
        ]));
  }
}
