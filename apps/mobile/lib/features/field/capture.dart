import 'dart:io';
import 'dart:typed_data';

import 'package:aquasense_mobile/core/i18n/i18n.dart';
import 'package:flutter/material.dart';
import 'package:geolocator/geolocator.dart';
import 'package:image_picker/image_picker.dart';
import 'package:url_launcher/url_launcher.dart';

import 'vault.dart';
import 'work.dart';

Future<Json> capturePosition() async {
  if (!await Geolocator.isLocationServiceEnabled()) {
    throw FieldIssue(t('mobile.field.locationServices'));
  }
  var permission = await Geolocator.checkPermission();
  if (permission == LocationPermission.denied) {
    permission = await Geolocator.requestPermission();
  }
  if (permission != LocationPermission.whileInUse &&
      permission != LocationPermission.always) {
    throw FieldIssue(t('mobile.field.locationPermission'));
  }
  try {
    final position = await Geolocator.getCurrentPosition(
        desiredAccuracy: LocationAccuracy.high,
        timeLimit: const Duration(seconds: 30));
    if (!position.latitude.isFinite ||
        position.latitude.abs() > 90 ||
        !position.longitude.isFinite ||
        position.longitude.abs() > 180) {
      throw FieldIssue(t('mobile.field.invalidCoordinates'));
    }
    return {
      'latitude': position.latitude,
      'longitude': position.longitude,
      if (position.accuracy.isFinite && position.accuracy >= 0)
        'accuracyMeters': position.accuracy,
    };
  } catch (_) {
    throw FieldIssue(t('mobile.field.locationUnavailable'));
  }
}

Future<Uint8List?> capturePhoto() async {
  final XFile? image;
  try {
    image = await ImagePicker().pickImage(
        source: ImageSource.camera,
        maxWidth: 1800,
        maxHeight: 1800,
        imageQuality: 85,
        requestFullMetadata: false);
  } catch (_) {
    throw FieldIssue(t('mobile.field.cameraUnavailable'));
  }
  if (image == null) return null;
  try {
    if (await image.length() > 10 * 1024 * 1024) {
      throw FieldIssue(t('mobile.field.photoTooLarge'));
    }
    final bytes = await image.readAsBytes();
    if (bytes.length < 3 || bytes[0] != 0xff || bytes[1] != 0xd8) {
      throw FieldIssue(t('mobile.field.jpegRequired'));
    }
    return bytes;
  } finally {
    // Only delete the transient camera output, never a user's gallery file.
    final temp = File(image.path);
    if (await temp.exists()) await temp.delete();
  }
}

Future<void> openMap(Work work) async {
  final lat = work.data['siteLatitude'];
  final lon = work.data['siteLongitude'];
  final destination = lat != null && lon != null ? '$lat,$lon' : work.address;
  final uri = Platform.isIOS
      ? Uri.https('maps.apple.com', '/', {'q': destination})
      : Uri.parse('geo:0,0?q=${Uri.encodeComponent(destination)}');
  if (!await launchUrl(uri, mode: LaunchMode.externalApplication)) {
    throw FieldIssue(t('mobile.field.noMaps'));
  }
}

class PhotoTile extends StatefulWidget {
  const PhotoTile(
      {super.key, required this.vault, required this.id, this.remove});
  final FieldVault vault;
  final String id;
  final VoidCallback? remove;

  @override
  State<PhotoTile> createState() => _PhotoTileState();
}

class _PhotoTileState extends State<PhotoTile> {
  late final Future<Uint8List> bytes = widget.vault.photo(widget.id);

  @override
  Widget build(BuildContext context) => SizedBox(
      width: 112,
      child: Column(children: [
        FutureBuilder<Uint8List>(
            future: bytes,
            builder: (context, snapshot) {
              if (snapshot.hasError) {
                return Text(t('mobile.field.photoUnavailable'));
              }
              if (!snapshot.hasData) return const LinearProgressIndicator();
              return ClipRRect(
                  borderRadius: BorderRadius.circular(12),
                  child: Image.memory(
                    snapshot.requireData,
                    width: 110,
                    height: 110,
                    fit: BoxFit.cover,
                    cacheWidth: 260,
                    errorBuilder: (_, __, ___) =>
                        Text(t('mobile.field.cannotPreview')),
                  ));
            }),
        if (widget.remove != null)
          TextButton(
              onPressed: widget.remove,
              child: Text(t('mobile.field.removePhoto'))),
      ]));
}
