import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:geolocator/geolocator.dart';

import '../../core/i18n/i18n.dart';
import '../../core/session.dart';
import '../../core/widgets.dart';
import 'portal.dart';

class SubmissionForm extends ConsumerStatefulWidget {
  const SubmissionForm(this.source, this.account, {super.key});
  final Resource source;
  final Json account;

  @override
  ConsumerState<SubmissionForm> createState() => _SubmissionFormState();
}

class _SubmissionFormState extends ConsumerState<SubmissionForm> {
  final _form = GlobalKey<FormState>();
  final _subject = TextEditingController();
  final _address = TextEditingController();
  final _contact = TextEditingController();
  final _description = TextEditingController();
  late final List<Json> _connections;
  late String _connection;
  late String _issue;
  String _priority = 'NORMAL';
  String? _gps;
  String? _gpsError;
  String? _error;
  bool _locating = false;
  bool _saving = false;
  bool get _ticket => widget.source == Resource.tickets;

  @override
  void initState() {
    super.initState();
    _connections = records(widget.account['connections']);
    _issue = _ticket ? ticketCategories.keys.first : issueTypes.keys.first;
    _select(_connections.first['id'] as String);
    final customer = widget.account['customer'] as Json;
    _contact.text = customer['phone'] ?? customer['email'] ?? '';
  }

  void _select(String id) {
    _connection = id;
    _address.text =
        _connections.firstWhere((c) => c['id'] == id)['serviceAddress'] ?? '';
    _gps = null;
    _gpsError = null;
  }

  @override
  void dispose() {
    for (final controller in [_subject, _address, _contact, _description]) {
      controller.dispose();
    }
    super.dispose();
  }

  Future<void> _capture() async {
    setState(() {
      _locating = true;
      _gpsError = null;
    });
    try {
      if (!await Geolocator.isLocationServiceEnabled()) {
        _gpsError = t('mobile.forms.gpsDisabled');
        return;
      }
      var permission = await Geolocator.checkPermission();
      if (permission == LocationPermission.denied && mounted) {
        permission = await Geolocator.requestPermission();
      }
      if (!mounted) return;
      if (permission != LocationPermission.always &&
          permission != LocationPermission.whileInUse) {
        _gpsError = t('mobile.forms.gpsDenied');
        return;
      }
      final position = await Geolocator.getCurrentPosition(
          desiredAccuracy: LocationAccuracy.high,
          timeLimit: const Duration(seconds: 20));
      _gps =
          '${position.latitude.toStringAsFixed(6)}, ${position.longitude.toStringAsFixed(6)}';
    } catch (_) {
      _gpsError = t('mobile.forms.gpsFailed');
    } finally {
      if (mounted) setState(() => _locating = false);
    }
  }

  Future<void> _submit() async {
    if (_saving || _locating || !_form.currentState!.validate()) return;
    final api = ref.read(portalProvider);
    final payload = {
      'serviceConnectionId': _connection,
      'priority': _priority,
      if (_ticket) ...{
        'category': _issue,
        'subject': _subject.text.trim(),
        'description': _description.text.trim(),
      } else ...{
        'issueType': _issue,
        'description': requestDescription(
          address: _address.text,
          contact: _contact.text,
          notes: _description.text,
          coordinates: _gps,
        ),
      }
    };
    final confirmed = await confirmAction(
        context,
        _ticket
            ? t('mobile.forms.confirmTicket')
            : t('mobile.forms.confirmRequest'),
        _ticket
            ? t('mobile.forms.sendTicket')
            : t('mobile.forms.requestIncludes', {
                'gps': _gps == null ? '' : t('mobile.forms.andGps')
              }));
    if (!confirmed || !mounted || _saving) return;
    setState(() {
      _saving = true;
      _error = null;
    });
    try {
      await api.submit(widget.source, payload);
      if (mounted) Navigator.pop(context, true);
    } on ApiFailure catch (error) {
      if (!mounted) return;
      setState(() {
        _error = error.status == null
            ? t('mobile.forms.unconfirmed')
            : error.toString();
        _saving = false;
      });
    }
  }

  Widget _choices(String title, Map<String, String> values, String value,
          ValueChanged<String> set) =>
      DropdownButtonFormField<String>(
        value: value,
        isExpanded: true,
        decoration: InputDecoration(labelText: title),
        items: [
          for (final option in values.entries)
            DropdownMenuItem(
                value: option.key,
                child: Text(option.value, overflow: TextOverflow.ellipsis)),
        ],
        onChanged: _locating
            ? null
            : (next) {
                if (next != null) setState(() => set(next));
              },
      );

  Widget _text(String title, TextEditingController controller, int max,
          {bool multiline = false}) =>
      TextFormField(
        controller: controller,
        decoration: InputDecoration(labelText: title, errorMaxLines: 3),
        minLines: multiline ? 3 : 1,
        maxLines: multiline ? 6 : 1,
        maxLength: max,
        validator: (raw) {
          final text = raw?.trim() ?? '';
          if (text.isEmpty) {
            return t('mobile.forms.enterField', {'field': title.toLowerCase()});
          }
          if (text.length > max) {
            return t('mobile.forms.maxChars', {'max': max});
          }
          if (controller == _contact) {
            return validateContact(
                text.contains('@') ? 'email' : 'phone', text);
          }
          return null;
        },
      );

  @override
  Widget build(BuildContext context) => PopScope(
        canPop: !_saving,
        child: Scaffold(
          appBar: AppBar(
              title:
                  Text(_ticket
                      ? t('mobile.forms.newTicket')
                      : t('mobile.forms.newRequest'))),
          body: SafeArea(
              child: Form(
            key: _form,
            child: AbsorbPointer(
                absorbing: _saving,
                child: SingleChildScrollView(
                  padding: const EdgeInsets.all(16),
                  child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        _choices(
                            t('mobile.forms.connection'),
                            {
                              for (final c in _connections)
                                c['id'] as String:
                                    c['connectionNumber'] as String,
                            },
                            _connection,
                            _select),
                        const SizedBox(height: 16),
                        _choices(
                            _ticket
                                ? t('common.category')
                                : t('mobile.forms.issueType'),
                            _ticket ? ticketCategories : issueTypes,
                            _issue,
                            (next) => _issue = next),
                        const SizedBox(height: 16),
                        _choices(
                            t('common.priority'),
                            {
                              'LOW': t('support.priorityLow'),
                              'NORMAL': t('support.priorityNormal'),
                              'HIGH': t('support.priorityHigh'),
                              'URGENT': t('support.priorityUrgent')
                            },
                            _priority,
                            (next) => _priority = next),
                        const SizedBox(height: 16),
                        if (_ticket)
                          _text(t('mobile.forms.subject'), _subject, 200)
                        else ...[
                          _text(t('mobile.forms.serviceAddress'), _address, 2000),
                          _text(t('mobile.forms.contact'), _contact, 255),
                        ],
                        _text(
                            _ticket
                                ? t('common.description')
                                : t('common.notes'),
                            _description,
                            4000,
                            multiline: true),
                        if (!_ticket) ...[
                          if (_gpsError != null) Text(_gpsError!),
                          if (_gps == null)
                            OutlinedButton.icon(
                                onPressed: _locating ? null : _capture,
                                icon: const Icon(Icons.my_location),
                                label: Text(_locating
                                    ? t('mobile.forms.gettingLocation')
                                    : t('mobile.forms.addGps')))
                          else
                            ListTile(
                                title: Text(t('mobile.forms.gpsValue',
                                    {'value': _gps})),
                                trailing: IconButton(
                                    tooltip: t('mobile.forms.removeLocation'),
                                    icon: const Icon(Icons.close),
                                    onPressed: () =>
                                        setState(() => _gps = null))),
                        ],
                        if (_error != null) EmptyNotice(_error!),
                        const SizedBox(height: 12),
                        FilledButton(
                            onPressed: _saving || _locating ? null : _submit,
                            child: Text(_saving
                                ? t('support.sending')
                                : _ticket
                                    ? t('mobile.forms.openTicket')
                                    : t('mobile.forms.submitRequest'))),
                      ]),
                )),
          )),
        ),
      );
}

class ContactForm extends ConsumerStatefulWidget {
  const ContactForm(this.customer, {super.key});
  final Json customer;

  @override
  ConsumerState<ContactForm> createState() => _ContactFormState();
}

class _ContactFormState extends ConsumerState<ContactForm> {
  final _form = GlobalKey<FormState>();
  final _changes = <String, String>{};
  bool _saving = false;
  String? _error;

  Future<void> _save() async {
    if (_saving || !_form.currentState!.validate()) return;
    _changes.clear();
    _form.currentState!.save();
    if (_changes.isEmpty) {
      setState(() => _error = t('mobile.forms.changeContact'));
      return;
    }
    final portal = ref.read(portalProvider);
    if (!await confirmAction(context, t('mobile.forms.saveContactTitle'),
            t('mobile.forms.saveContactBody')) ||
        !mounted) return;
    setState(() => _saving = true);
    try {
      await portal.updateContact(_changes);
      if (mounted) Navigator.pop(context, true);
    } on ApiFailure catch (error) {
      if (mounted) {
        setState(() {
          _saving = false;
          _error = error.toString();
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) => PopScope(
        canPop: !_saving,
        child: Scaffold(
          appBar: AppBar(title: Text(t('mobile.portal.editContact'))),
          body: SafeArea(
              child: Form(
                  key: _form,
                  child: SingleChildScrollView(
                    padding: const EdgeInsets.all(16),
                    child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          for (final field in {
                            'phone': t('mobile.forms.phone'),
                            'email': t('mobile.forms.email'),
                            'address': t('mobile.forms.address')
                          }.entries)
                            Padding(
                                padding: const EdgeInsets.only(bottom: 16),
                                child: TextFormField(
                                  enabled: !_saving,
                                  initialValue:
                                      widget.customer[field.key] ?? '',
                                  decoration: InputDecoration(
                                      labelText: field.value, errorMaxLines: 3),
                                  keyboardType: switch (field.key) {
                                    'phone' => TextInputType.phone,
                                    'email' => TextInputType.emailAddress,
                                    _ => TextInputType.streetAddress,
                                  },
                                  validator: (value) => value ==
                                          (widget.customer[field.key] ?? '')
                                      ? null
                                      : validateContact(
                                          field.key, value!.trim()),
                                  onSaved: (value) {
                                    if (value !=
                                        (widget.customer[field.key] ?? '')) {
                                      _changes[field.key] = value!.trim();
                                    }
                                  },
                                )),
                          if (_error != null) EmptyNotice(_error!),
                          FilledButton(
                              onPressed: _saving ? null : _save,
                              child:
                                  Text(_saving
                                      ? t('mobile.forms.saving')
                                      : t('mobile.forms.saveChanges'))),
                        ]),
                  ))),
        ),
      );
}
