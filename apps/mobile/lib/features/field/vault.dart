import 'package:aquasense_mobile/core/i18n/i18n.dart';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:cryptography/cryptography.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:path_provider/path_provider.dart';

typedef Json = Map<String, dynamic>;

/// The shell calls this before dropping the old identity. In-flight requests
/// keep their old generation and cannot recreate files or keys after logout.
Future<void> clearFieldData(String userId, String tenantId) =>
    FieldVault(userId, tenantId).clear();

class FieldVault {
  FieldVault(String userId, String tenantId,
      {Future<Directory> Function()? directory})
      : _directory = directory ?? getApplicationSupportDirectory,
        _scope = jsonEncode([userId, tenantId]) {
    if (userId.isEmpty || tenantId.isEmpty) {
      throw StateError(t('mobile.field.signInStorage'));
    }
    _generation = _generations[_scope] ?? 0;
  }

  final Future<Directory> Function() _directory;
  final String _scope;
  late final int _generation;
  static final _generations = <String, int>{};
  static const _keys = FlutterSecureStorage(
    iOptions:
        IOSOptions(accessibility: KeychainAccessibility.unlocked_this_device),
  );
  static final _cipher = AesGcm.with256bits();

  // One short file transaction at a time, never held across HTTP or user input.
  static Future<void> _tail = Future.value();
  static Future<T> _serial<T>(Future<T> Function() work) {
    final result = _tail.then((_) => work());
    _tail = result.then<void>((_) {}, onError: (Object _) {});
    return result;
  }

  void checkActive() {
    if ((_generations[_scope] ?? 0) != _generation) {
      throw StateError(t('mobile.field.sessionExpired'));
    }
  }

  Future<String> _name() async {
    final hash = await Sha256().hash(utf8.encode(_scope));
    return 'field-v1-${base64Url.encode(hash.bytes)}';
  }

  Future<Directory> _folder(String name) async =>
      Directory('${(await _directory()).path}/$name');

  Future<void> clear() {
    _generations[_scope] = (_generations[_scope] ?? 0) + 1;
    return _serial(() async {
      final name = await _name();
      try {
        await _keys.delete(key: name);
      } finally {
        final folder = await _folder(name);
        if (await folder.exists()) await folder.delete(recursive: true);
      }
    });
  }

  Future<T> _run<T>(Future<T> Function(_Files files) work) => _serial(() async {
        checkActive();
        final name = await _name();
        final folder = await _folder(name);
        final encoded = await _keys.read(key: name);
        final SecretKey key;
        if (encoded == null) {
          if (await File('${folder.path}/index').exists()) {
            throw StateError(t('mobile.field.offlineKey'));
          }
          key = await _cipher.newSecretKey();
          await _keys.write(
              key: name, value: base64Encode(await key.extractBytes()));
        } else {
          key = SecretKey(base64Decode(encoded));
        }
        await folder.create(recursive: true);
        final result = await work(_Files(folder, name, key));
        checkActive();
        return result;
      });

  Future<T> read<T>(T Function(Json index) select) =>
      _run((files) async => select(await files.index()));

  Future<void> update(void Function(Json index) edit) => _run((files) async {
        final index = await files.index();
        edit(index);
        await files.write('index', utf8.encode(jsonEncode(index)));
      });

  Future<void> writePhoto(String id, Uint8List bytes) =>
      _run((files) => files.write('photo-$id', bytes));

  Future<Uint8List> photo(String id) =>
      _run((files) async => Uint8List.fromList(await files.read('photo-$id')));

  Future<void> removePhoto(String id) => _run((files) async {
        final file = files.file('photo-$id');
        if (await file.exists()) await file.delete();
      });
}

class _Files {
  _Files(this.folder, this.scope, this.key);
  final Directory folder;
  final String scope;
  final SecretKey key;

  File file(String id) {
    if (!RegExp(r'^[a-zA-Z0-9-]+$').hasMatch(id)) {
      throw ArgumentError(t('mobile.field.invalidId'));
    }
    return File('${folder.path}/$id');
  }

  Future<Json> index() async {
    if (!await file('index').exists()) return {};
    return jsonDecode(utf8.decode(await read('index'))) as Json;
  }

  Future<List<int>> read(String id) async {
    final bytes = await file(id).readAsBytes();
    final box =
        SecretBox.fromConcatenation(bytes, nonceLength: 12, macLength: 16);
    return FieldVault._cipher
        .decrypt(box, secretKey: key, aad: utf8.encode('$scope/$id'));
  }

  Future<void> write(String id, List<int> bytes) async {
    final box = await FieldVault._cipher
        .encrypt(bytes, secretKey: key, aad: utf8.encode('$scope/$id'));
    final target = file(id);
    final temp = File('${target.path}.new');
    await temp.writeAsBytes(box.concatenation(), flush: true);
    await temp.rename(target.path);
  }
}
