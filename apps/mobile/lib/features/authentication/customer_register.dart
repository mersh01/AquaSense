import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/brand.dart';
import '../../core/i18n/i18n.dart';
import '../../core/network/public_onboarding.dart';
import '../../core/widgets.dart';
import 'server_host_panel.dart';

class CustomerRegisterScreen extends ConsumerStatefulWidget {
  const CustomerRegisterScreen({super.key});

  @override
  ConsumerState<CustomerRegisterScreen> createState() =>
      _CustomerRegisterScreenState();
}

class _CustomerRegisterScreenState extends ConsumerState<CustomerRegisterScreen> {
  final _phone = TextEditingController();
  final _otp = TextEditingController();
  final _password = TextEditingController();
  final _fullName = TextEditingController();
  final _email = TextEditingController();
  final _accountNumber = TextEditingController();
  final _linkPhone = TextEditingController();
  final _linkOtp = TextEditingController();
  final _serviceAddress = TextEditingController();
  final _notes = TextEditingController();

  List<PublicUtility> _utilities = [];
  PublicUtility? _utility;
  int _step = 0;
  bool _busy = false;
  String? _error;
  String? _challengeId;
  String? _registrationContinuation;
  String? _linkChallengeId;
  _FinishMode _finishMode = _FinishMode.link;

  @override
  void dispose() {
    _phone.dispose();
    _otp.dispose();
    _password.dispose();
    _fullName.dispose();
    _email.dispose();
    _accountNumber.dispose();
    _linkPhone.dispose();
    _linkOtp.dispose();
    _serviceAddress.dispose();
    _notes.dispose();
    super.dispose();
  }

  PublicOnboardingApi? get _api {
    final deployment = ref.read(deploymentSettingsProvider);
    if (!deployment.ready) return null;
    return PublicOnboardingApi(deployment.origin);
  }

  Future<void> _loadUtilities() async {
    final api = _api;
    if (api == null) {
      setState(() => _error = t('mobile.registration.saveServerFirst'));
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final list = await api.listUtilities();
      if (!mounted) return;
      setState(() {
        _utilities = list;
        _utility = list.length == 1 ? list.first : _utility;
        if (list.isEmpty) {
          _error =
              t('mobile.registration.noUtilities');
        }
      });
    } catch (e) {
      if (mounted) setState(() => _error = PublicOnboardingApi.humanError(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _sendOtp() async {
    final api = _api;
    final utility = _utility;
    if (api == null || utility == null) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final id = await api.registerStart(utility.tenantId, _phone.text.trim());
      if (!mounted) return;
      setState(() {
        _challengeId = id;
        _step = 1;
      });
    } catch (e) {
      if (mounted) setState(() => _error = PublicOnboardingApi.humanError(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _verifyOtp() async {
    final api = _api;
    final challengeId = _challengeId;
    if (api == null || challengeId == null) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final continuation = await api.registerVerifyPhone(
        challengeId,
        _phone.text.trim(),
        _otp.text.trim(),
      );
      if (!mounted) return;
      setState(() {
        _registrationContinuation = continuation;
        _step = 2;
      });
    } catch (e) {
      if (mounted) setState(() => _error = PublicOnboardingApi.humanError(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _completeAccount() async {
    final api = _api;
    final continuation = _registrationContinuation;
    if (api == null || continuation == null) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await api.registerComplete(
        continuation: continuation,
        password: _password.text,
        email: _email.text.trim(),
        fullName: _fullName.text.trim(),
      );
      if (!mounted) return;
      setState(() => _step = 3);
    } catch (e) {
      if (mounted) setState(() => _error = PublicOnboardingApi.humanError(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _startLink() async {
    final api = _api;
    final utility = _utility;
    final continuation = _registrationContinuation;
    if (api == null || utility == null || continuation == null) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final id = await api.linkStart(
        registrationContinuation: continuation,
        tenantId: utility.tenantId,
        accountNumber: _accountNumber.text.trim(),
      );
      if (!mounted) return;
      setState(() => _linkChallengeId = id);
    } catch (e) {
      if (mounted) setState(() => _error = PublicOnboardingApi.humanError(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _completeLink() async {
    final api = _api;
    final utility = _utility;
    final continuation = _registrationContinuation;
    final linkId = _linkChallengeId;
    if (api == null || utility == null || continuation == null || linkId == null) {
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await api.linkComplete(
        linkChallengeId: linkId,
        phone: _linkPhone.text.trim(),
        code: _linkOtp.text.trim(),
        registrationContinuation: continuation,
      );
      if (!mounted) return;
      setState(() => _step = 4);
    } catch (e) {
      if (mounted) setState(() => _error = PublicOnboardingApi.humanError(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _submitApplication() async {
    final api = _api;
    final utility = _utility;
    final continuation = _registrationContinuation;
    if (api == null || utility == null || continuation == null) return;
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await api.connectionApplication(
        registrationContinuation: continuation,
        tenantId: utility.tenantId,
        serviceAddress: _serviceAddress.text.trim(),
        notes: _notes.text.trim(),
      );
      if (!mounted) return;
      setState(() => _step = 5);
    } catch (e) {
      if (mounted) setState(() => _error = PublicOnboardingApi.humanError(e));
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _loadUtilities());
  }

  @override
  Widget build(BuildContext context) {
    final deployment = ref.watch(deploymentSettingsProvider);
    return Scaffold(
      appBar: AppBar(title: Text(t('public.mobile.createCustomer'))),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (deployment.configurable) ...[
                ServerHostPanel(onSaved: _loadUtilities),
                const SizedBox(height: 16),
              ],
              if (_error != null) ...[
                ErrorNotice(_error!, () => setState(() => _error = null)),
                const SizedBox(height: 12),
              ],
              if (_busy) const Center(child: CircularProgressIndicator()),
              if (!_busy) ...[
                switch (_step) {
                  0 => _stepUtility(),
                  1 => _stepOtp(),
                  2 => _stepPassword(),
                  3 => _stepFinish(),
                  4 => _stepDone(linked: true),
                  5 => _stepDone(linked: false),
                  _ => _stepUtility(),
                },
              ],
            ],
          ),
        ),
      ),
    );
  }

  Widget _stepUtility() => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            t('public.mobile.chooseUtilityPhone'),
            style: const TextStyle(color: AquaColors.body, height: 1.4),
          ),
          const SizedBox(height: 16),
          DropdownButtonFormField<PublicUtility>(
            value: _utility,
            decoration: InputDecoration(labelText: t('public.mobile.utility')),
            items: _utilities
                .map((u) => DropdownMenuItem(
                      value: u,
                      child: Text('${u.name} (${u.code})'),
                    ))
                .toList(),
            onChanged: (u) => setState(() => _utility = u),
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _phone,
            keyboardType: TextInputType.phone,
            decoration: InputDecoration(
              labelText: t('public.mobile.mobileNumber'),
              hintText: '+251911000000',
            ),
          ),
          const SizedBox(height: 8),
          Text(
            t('mobile.registration.localDevSms'),
            style: const TextStyle(color: AquaColors.muted, fontSize: 12, height: 1.35),
          ),
          const SizedBox(height: 16),
          FilledButton(
            onPressed: _utility == null ? null : _sendOtp,
            child: Text(t('public.registration.sendCode')),
          ),
        ],
      );

  Widget _stepOtp() => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(t('mobile.registration.codeSent', {'phone': _phone.text.trim()}),
              style: const TextStyle(color: AquaColors.body)),
          const SizedBox(height: 12),
          TextField(
            controller: _otp,
            keyboardType: TextInputType.number,
            decoration:
                InputDecoration(labelText: t('mobile.registration.verificationCode')),
          ),
          const SizedBox(height: 16),
          FilledButton(
              onPressed: _verifyOtp, child: Text(t('mobile.registration.verify'))),
          TextButton(
            onPressed: () => setState(() => _step = 0),
            child: Text(t('mobile.registration.changeNumber')),
          ),
        ],
      );

  Widget _stepPassword() => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          TextField(
            controller: _fullName,
            textCapitalization: TextCapitalization.words,
            decoration:
                InputDecoration(labelText: t('mobile.registration.fullName')),
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _email,
            keyboardType: TextInputType.emailAddress,
            decoration: InputDecoration(
                labelText: t('public.registration.emailOptional')),
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _password,
            obscureText: true,
            decoration:
                InputDecoration(labelText: t('public.registration.password')),
          ),
          const SizedBox(height: 16),
          FilledButton(
            onPressed: _completeAccount,
            child: Text(t('mobile.registration.saveAccount')),
          ),
        ],
      );

  Widget _stepFinish() => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(
            t('mobile.registration.linkOrApply'),
            style: const TextStyle(color: AquaColors.body, height: 1.4),
          ),
          const SizedBox(height: 12),
          SegmentedButton<_FinishMode>(
            segments: [
              ButtonSegment(
                value: _FinishMode.link,
                label: Text(t('mobile.registration.linkAccount')),
              ),
              ButtonSegment(
                value: _FinishMode.apply,
                label: Text(t('mobile.registration.newConnection')),
              ),
            ],
            selected: {_finishMode},
            onSelectionChanged: (s) => setState(() => _finishMode = s.first),
          ),
          const SizedBox(height: 16),
          if (_finishMode == _FinishMode.link) ...[
            TextField(
              controller: _accountNumber,
              decoration: InputDecoration(
                labelText: t('mobile.registration.accountNumber'),
              ),
            ),
            const SizedBox(height: 12),
            FilledButton(
              onPressed: _linkChallengeId == null ? _startLink : null,
              child: Text(t('mobile.registration.sendLinkCode')),
            ),
            if (_linkChallengeId != null) ...[
              const SizedBox(height: 16),
              TextField(
                controller: _linkPhone,
                keyboardType: TextInputType.phone,
                decoration: InputDecoration(
                  labelText: t('mobile.registration.accountPhone'),
                ),
              ),
              const SizedBox(height: 12),
              TextField(
                controller: _linkOtp,
                keyboardType: TextInputType.number,
                decoration:
                    InputDecoration(labelText: t('mobile.registration.linkCode')),
              ),
              const SizedBox(height: 16),
              FilledButton(
                onPressed: _completeLink,
                child: Text(t('mobile.registration.linkAndFinish')),
              ),
            ],
          ] else ...[
            TextField(
              controller: _serviceAddress,
              decoration: InputDecoration(
                  labelText: t('mobile.registration.serviceAddress')),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _notes,
              maxLines: 3,
              decoration: InputDecoration(
                labelText: t('common.notesOptional'),
              ),
            ),
            const SizedBox(height: 16),
            FilledButton(
              onPressed: _submitApplication,
              child: Text(t('mobile.registration.submitApplication')),
            ),
          ],
        ],
      );

  Widget _stepDone({required bool linked}) => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Icon(
            linked ? Icons.check_circle_outline : Icons.schedule_outlined,
            size: 48,
            color: AquaColors.brand,
          ),
          const SizedBox(height: 12),
          Text(
            linked
                ? t('mobile.registration.linked')
                : t('mobile.registration.submitted'),
            style: const TextStyle(color: AquaColors.body, height: 1.45),
          ),
          const SizedBox(height: 20),
          FilledButton(
            onPressed: () => Navigator.of(context).pop(),
            child: Text(t('public.mobile.backToSignIn')),
          ),
        ],
      );
}

enum _FinishMode { link, apply }