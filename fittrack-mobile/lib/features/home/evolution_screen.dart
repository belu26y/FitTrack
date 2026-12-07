import 'dart:convert';
import 'dart:io';
import 'dart:math' as math;
import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:image_picker/image_picker.dart';
import 'package:intl/intl.dart';
import 'package:material_ui/material_ui.dart';
import 'package:path_provider/path_provider.dart';

import '../../l10n/generated/app_localizations.dart';
import '../auth/session_view_model.dart';
import '../training/routines_screen.dart';

typedef AlbumPhoto = ({DateTime date, String caption, int? session});

class EvolutionScreen extends StatefulWidget {
  const EvolutionScreen(this.session, {this.sessionId, super.key});

  final SessionViewModel session;
  final int? sessionId;

  @override
  State<EvolutionScreen> createState() => _EvolutionScreenState();
}

class _EvolutionScreenState extends State<EvolutionScreen> {
  final picker = ImagePicker();
  late final userId = widget.session.user?.id;
  Directory? album;
  List<AlbumPhoto> photos = [];
  DateTime? first, second;
  bool busy = true, failed = false;

  @override
  void initState() {
    super.initState();
    if (userId != null) load();
    widget.session.addListener(checkAccount);
  }

  @override
  void dispose() {
    widget.session.removeListener(checkAccount);
    super.dispose();
  }

  bool get authorized => userId != null && widget.session.user?.id == userId;

  void checkAccount() {
    if (authorized || !mounted) return;
    setState(() => photos = []);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final route = ModalRoute.of(context);
      if (route != null && route.isActive) {
        final navigator = Navigator.of(context);
        navigator.popUntil((candidate) => candidate == route);
        navigator.pop();
      }
    });
  }

  File image(DateTime date) =>
      File('${album!.path}/${date.microsecondsSinceEpoch}.png');

  File details(DateTime date) =>
      File('${album!.path}/${date.microsecondsSinceEpoch}.json');

  Future<void> load() async {
    try {
      final support = await getApplicationSupportDirectory();
      album = await Directory('${support.path}/evolution/$userId')
          .create(recursive: true);
      final records = <AlbumPhoto>[];
      await for (final file in album!.list(followLinks: false)) {
        if (file is! File || !file.path.endsWith('.json')) continue;
        final stem = file.uri.pathSegments.last.split('.').first;
        final micros = int.tryParse(stem);
        if (micros == null) continue;
        final date = DateTime.fromMicrosecondsSinceEpoch(micros);
        if (!await image(date).exists()) continue;
        final data = jsonDecode(await file.readAsString()) as Map;
        records.add((
          date: date,
          caption: data['caption'] as String? ?? '',
          session: data['session'] as int?,
        ));
      }
      if (!mounted || !authorized) return;
      records.sort((a, b) => b.date.compareTo(a.date));
      setState(() => photos = records);
    } catch (_) {
      if (mounted) setState(() => failed = true);
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> saveDetails(AlbumPhoto photo) async {
    final target = details(photo.date);
    final pending = File('${target.path}.tmp');
    await pending.writeAsString(
      jsonEncode({'caption': photo.caption, 'session': photo.session}),
      flush: true,
    );
    await pending.rename(target.path);
  }

  Future<void> act(Future<void> Function() task) async {
    if (busy || !authorized) return;
    setState(() => busy = true);
    try {
      await task();
    } catch (_) {
      if (mounted) {
        final s = AppLocalizations.of(context)!;
        ScaffoldMessenger.of(context)
            .showSnackBar(SnackBar(content: Text(s.albumError)));
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> capture(ImageSource source) => act(() async {
    final s = AppLocalizations.of(context)!;
    while (mounted) {
      final file = await picker.pickImage(
        source: source,
        maxWidth: 1280,
        maxHeight: 1280,
        imageQuality: 85,
        requestFullMetadata: false,
      );
      if (!mounted || !authorized || file == null) return;
      if (await file.length() > 12 * 1024 * 1024) {
        throw const FormatException();
      }
      final buffer = await ui.ImmutableBuffer.fromUint8List(
        await file.readAsBytes(),
      );
      ui.ImageDescriptor? descriptor;
      ui.Codec? codec;
      ui.Image? decoded;
      late final Uint8List bytes;
      try {
        descriptor = await ui.ImageDescriptor.encoded(buffer);
        if (descriptor.width * descriptor.height > 16000000) {
          throw const FormatException();
        }
        final scale = math.min(
          1.0,
          1280 / math.max(descriptor.width, descriptor.height),
        );
        codec = await descriptor.instantiateCodec(
          targetWidth: math.max(1, (descriptor.width * scale).round()),
          targetHeight: math.max(1, (descriptor.height * scale).round()),
        );
        decoded = (await codec.getNextFrame()).image;
        bytes = (await decoded.toByteData(format: ui.ImageByteFormat.png))!
            .buffer
            .asUint8List();
      } finally {
        decoded?.dispose();
        codec?.dispose();
        descriptor?.dispose();
        buffer.dispose();
      }
      if (!mounted || !authorized) return;
      final result = await showDialog<String>(
        context: context,
        builder: (dialog) => AlertDialog(
          title: Text(s.albumPreview),
          scrollable: true,
          content: Image.memory(bytes, height: 250, fit: BoxFit.contain),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialog),
              child: Text(s.trainex_cancel),
            ),
            if (source == ImageSource.camera)
              TextButton(
                onPressed: () => Navigator.pop(dialog, 'retry'),
                child: Text(s.albumRetake),
              ),
            FilledButton(
              onPressed: () => Navigator.pop(dialog, 'save'),
              child: Text(s.profilePhotoSave),
            ),
          ],
        ),
      );
      if (!mounted || !authorized) return;
      if (result == 'retry') continue;
      if (result != 'save') return;
      if (photos.length >= 100) throw const FormatException();
      final record = (
        date: DateTime.now(),
        caption: '',
        session: widget.sessionId,
      );
      final target = image(record.date);
      await target.writeAsBytes(bytes, flush: true);
      try {
        await saveDetails(record);
      } catch (_) {
        await target.delete();
        rethrow;
      }
      if (mounted) setState(() => photos = [record, ...photos]);
      return;
    }
  });

  String dateLabel(DateTime date, AppLocalizations s) =>
      DateFormat.yMMMd(s.localeName).format(date);

  Future<void> openPhoto(AlbumPhoto photo, AppLocalizations s) async {
    final action = await showDialog<String>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(dateLabel(photo.date, s)),
        scrollable: true,
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            SizedBox(
              height: 320,
              child: InteractiveViewer(child: Image.file(image(photo.date))),
            ),
            if (photo.caption.isNotEmpty) Text(photo.caption),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog, 'edit'),
            child: Text(s.albumDescription),
          ),
          TextButton(
            onPressed: () => Navigator.pop(dialog, 'delete'),
            child: Text(s.profilePhotoRemove),
          ),
        ],
      ),
    );
    if (!mounted) return;
    if (action == 'delete' &&
        await confirm(context, s.albumConfirmDelete) &&
        mounted) {
      await act(() async {
        await details(photo.date).delete();
        if (mounted) {
          setState(() {
            photos.remove(photo);
            if (first == photo.date) first = null;
            if (second == photo.date) second = null;
          });
        }
        await image(photo.date).delete();
      });
    }
    if (action != 'edit') return;
    var caption = photo.caption;
    final save = await showDialog<bool>(
      context: context,
      builder: (dialog) => AlertDialog(
        title: Text(s.albumDescription),
        content: TextFormField(
          initialValue: caption,
          maxLength: 200,
          onChanged: (value) => caption = value,
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(dialog),
            child: Text(s.trainex_cancel),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(dialog, true),
            child: Text(s.trainround_saveChanges),
          ),
        ],
      ),
    );
    if (save != true || !mounted) return;
    await act(() async {
      final updated = (
        date: photo.date,
        caption: caption.trim(),
        session: photo.session,
      );
      await saveDetails(updated);
      if (mounted) setState(() => photos[photos.indexOf(photo)] = updated);
    });
  }

  Widget choosePhoto(
    AppLocalizations s,
    DateTime? value,
    DateTime? other,
    ValueChanged<DateTime?> select,
  ) => Column(
    children: [
      DropdownButton<DateTime>(
        isExpanded: true,
        value: value,
        hint: Text(s.albumChoose),
        items: [
          for (final photo in photos)
            DropdownMenuItem(
              value: photo.date,
              enabled: photo.date != other,
              child: Text(dateLabel(photo.date, s)),
            ),
        ],
        onChanged: select,
      ),
      if (value != null)
        InkWell(
          onTap: () =>
              openPhoto(photos.firstWhere((photo) => photo.date == value), s),
          child: Image.file(image(value), height: 220, fit: BoxFit.contain),
        ),
    ],
  );

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    if (!authorized)
      return Scaffold(appBar: AppBar(title: Text(s.evolutionTitle)));
    return DefaultTabController(
      length: 2,
      child: Scaffold(
        appBar: AppBar(
          title: Text(s.evolutionTitle),
          bottom: TabBar(
            tabs: [
              Tab(text: s.albumTitle),
              Tab(text: s.albumCompare),
            ],
          ),
        ),
        body: TabBarView(
          children: [
            ListView(
              padding: const EdgeInsets.all(16),
              children: [
                Text(s.albumIntro),
                const SizedBox(height: 8),
                Text(s.albumPrivacy),
                const SizedBox(height: 8),
                if (busy) const LinearProgressIndicator(),
                if (failed)
                  Text(s.albumError)
                else ...[
                  Wrap(
                    spacing: 8,
                    children: [
                      FilledButton(
                        onPressed: busy
                            ? null
                            : () => capture(ImageSource.camera),
                        child: Text(s.albumCamera),
                      ),
                      OutlinedButton(
                        onPressed: busy
                            ? null
                            : () => capture(ImageSource.gallery),
                        child: Text(s.albumGallery),
                      ),
                    ],
                  ),
                  if (photos.isEmpty && !busy) Text(s.albumEmpty),
                  GridView.builder(
                    shrinkWrap: true,
                    physics: const NeverScrollableScrollPhysics(),
                    gridDelegate:
                        const SliverGridDelegateWithMaxCrossAxisExtent(
                          maxCrossAxisExtent: 180,
                          crossAxisSpacing: 8,
                          mainAxisSpacing: 8,
                        ),
                    itemCount: photos.length,
                    itemBuilder: (_, index) {
                      final photo = photos[index];
                      return InkWell(
                        onTap: busy ? null : () => openPhoto(photo, s),
                        child: GridTile(
                          footer: GridTileBar(
                            backgroundColor: Colors.black54,
                            title: Text(dateLabel(photo.date, s)),
                          ),
                          child: Image.file(
                            image(photo.date),
                            cacheWidth: 360,
                            fit: BoxFit.cover,
                          ),
                        ),
                      );
                    },
                  ),
                ],
              ],
            ),
            ListView(
              padding: const EdgeInsets.all(16),
              children: [
                if (photos.length < 2)
                  Text(s.albumNeedTwo)
                else ...[
                  Row(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Expanded(
                        child: choosePhoto(
                          s,
                          first,
                          second,
                          (date) => setState(() => first = date),
                        ),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: choosePhoto(
                          s,
                          second,
                          first,
                          (date) => setState(() => second = date),
                        ),
                      ),
                    ],
                  ),
                  if (first != null && second != null)
                    Text(
                      s.albumDays(
                        DateTime.utc(first!.year, first!.month, first!.day)
                            .difference(
                              DateTime.utc(
                                second!.year,
                                second!.month,
                                second!.day,
                              ),
                            )
                            .inDays
                            .abs(),
                      ),
                    ),
                ],
              ],
            ),
          ],
        ),
      ),
    );
  }
}
