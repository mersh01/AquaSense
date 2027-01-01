import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';
import 'package:uuid/uuid.dart';

import '../../core/i18n/i18n.dart';
import '../../core/session.dart';
import '../../core/widgets.dart';
import 'portal.dart';

class TicketConversation extends ConsumerStatefulWidget {
  const TicketConversation(
      {super.key, required this.ticketId, required this.status});
  final String ticketId;
  final String status;

  @override
  ConsumerState<TicketConversation> createState() => _TicketConversationState();
}

class _TicketConversationState extends ConsumerState<TicketConversation> {
  final _body = TextEditingController();
  final _messages = <Json>[];
  int _page = 0;
  int _pages = 1;
  bool _loading = true;
  bool _sending = false;
  String? _error;
  String? _operation;
  Uint8List? _photo;

  bool get _open =>
      widget.status == 'OPEN' || widget.status == 'IN_PROGRESS';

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
      final data =
          await ref.read(portalProvider).messages(widget.ticketId, _page);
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
    try {
      final image = await ImagePicker().pickImage(
          source: ImageSource.camera,
          maxWidth: 1800,
          maxHeight: 1800,
          imageQuality: 85,
          requestFullMetadata: false);
      if (image == null || !mounted) return;
      final bytes = await image.readAsBytes();
      if (bytes.length > 10 * 1024 * 1024 ||
          bytes.length < 3 ||
          bytes[0] != 0xff ||
          bytes[1] != 0xd8) {
        setState(() => _error = t('mobile.conversation.jpegLimit'));
        return;
      }
      setState(() {
        _photo = bytes;
        _operation = null;
        _error = null;
      });
    } catch (_) {
      if (mounted) {
        setState(() =>
            _error = t('mobile.conversation.cameraUnavailable'));
      }
    }
  }

  Future<void> _send() async {
    final text = _body.text.trim();
    if (_sending || text.isEmpty || text.length > 2000) return;
    final confirmed = await confirmAction(
        context,
        t('mobile.conversation.sendReplyTitle'),
        t('mobile.conversation.sendReplyBody', {
          'photo': _photo == null ? '' : t('mobile.conversation.andPhoto')
        }));
    if (!confirmed || !mounted) return;
    setState(() => _sending = true);
    _operation ??= const Uuid().v4();
    try {
      await ref
          .read(portalProvider)
          .reply(widget.ticketId, _operation!, text, _photo);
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
      final bytes = await ref
          .read(portalProvider)
          .messagePhoto(widget.ticketId, messageId);
      if (!mounted) return;
      await showDialog<void>(
          context: context,
          builder: (context) => Dialog(
              child: InteractiveViewer(child: Image.memory(bytes))));
    } catch (error) {
      if (mounted) setState(() => _error = error.toString());
    }
  }

  @override
  Widget build(BuildContext context) {
    final canReply =
        _open && ref.watch(sessionProvider).can(Resource.tickets.create!);
    return SectionCard(
        title: t('support.conversation'),
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          Text(t('mobile.conversation.newestFirst')),
          if (_error != null) ErrorNotice(_error!, () => _load(reset: true)),
          if (_loading && _messages.isEmpty) const LinearProgressIndicator(),
          if (!_loading && _messages.isEmpty && _error == null)
            EmptyNotice(t('mobile.conversation.noMessages')),
          for (final message in _messages)
            ListTile(
                contentPadding: EdgeInsets.zero,
                title: Text(message['authorType'] == 'STAFF'
                    ? t('mobile.conversation.utility')
                    : t('mobile.conversation.you')),
                subtitle: Text('${message['body']}'),
                trailing: message['hasPhoto'] == true
                    ? IconButton(
                        tooltip: t('mobile.conversation.viewPhoto'),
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
                child: Text(t('mobile.conversation.older'))),
          if (!_open)
            EmptyNotice(t('support.ticketClosedReplies')),
          if (canReply) ...[
            TextField(
                controller: _body,
                maxLength: 2000,
                maxLines: 4,
                decoration: InputDecoration(
                    labelText: t('mobile.conversation.reply'),
                    hintText: t('mobile.conversation.addInfo'))),
            if (_photo != null)
              ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: const Icon(Icons.photo),
                  title: Text(t('mobile.conversation.photoAttached')),
                  trailing: IconButton(
                      tooltip: t('mobile.conversation.removePhoto'),
                      icon: const Icon(Icons.close),
                      onPressed: () => setState(() {
                            _photo = null;
                            _operation = null;
                          }))),
            Wrap(spacing: 8, children: [
              OutlinedButton.icon(
                  onPressed: _sending ? null : _pick,
                  icon: const Icon(Icons.photo_camera_outlined),
                  label: Text(t('mobile.conversation.addPhoto'))),
              FilledButton(
                  onPressed: _sending ? null : _send,
                  child: Text(_sending
                      ? t('support.sending')
                      : t('support.sendReply'))),
            ]),
          ],
        ]));
  }
}
