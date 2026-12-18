import 'package:material_ui/material_ui.dart';

import '../profile/profile_repository.dart';
import 'training_repository.dart';

class ExperienceFeedback extends StatefulWidget {
  const ExperienceFeedback(this.repository, this.sessionId, {super.key});
  final TrainingRepository repository;
  final int sessionId;

  @override
  State<ExperienceFeedback> createState() => _ExperienceFeedbackState();
}

class _ExperienceFeedbackState extends State<ExperienceFeedback> {
  Json? form;
  bool working = false, hidden = false, failed = false, sent = false;
  bool authorized = false;
  int? stars;
  final ratings = <String, String>{};
  String get path => 'sesiones/${widget.sessionId}/evaluacion-ia';

  Future<void> change({bool send = false}) async {
    setState(() {
      working = true;
      failed = false;
    });
    try {
      if (send) {
        await widget.repository.request(
          path,
          method: 'PUT',
          body: {
            'estrellas': stars,
            'autorizar': authorized,
            'ejercicios': ratings,
          },
        );
        if (mounted) setState(() => sent = true);
      } else {
        final value = await widget.repository.object(path);
        if (mounted) {
          setState(() {
            form = value;
            hidden = value['registrada'] == true;
          });
        }
      }
    } catch (_) {
      if (mounted) setState(() => failed = true);
    } finally {
      if (mounted) setState(() => working = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final english = Localizations.localeOf(context).languageCode == 'en';
    String text(String es, String en) => english ? en : es;
    if (hidden) return const SizedBox.shrink();
    if (sent)
      return Text(
        text('Gracias por tu evaluación.', 'Thank you for your feedback.'),
      );
    final options = {
      'FACIL': text('Demasiado fácil', 'Too easy'),
      'ADECUADO': text('Adecuado para mí', 'Right for me'),
      'DIFICIL': text('Demasiado difícil', 'Too difficult'),
      'INCOMODO': text('No me resultó cómodo', 'Not comfortable'),
    };
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (form == null)
          TextButton(
            onPressed: working ? null : change,
            child: Text(
              text('Evaluar rutina (opcional)', 'Rate routine (optional)'),
            ),
          )
        else ...[
          Text(
            text(
              '¿Qué tan adecuada fue tu rutina?',
              'How well did this routine suit you?',
            ),
          ),
          Text(
            text(
              'La evaluación es voluntaria. Tu entrenamiento ya está guardado.',
              'Feedback is optional. Your workout is already saved.',
            ),
          ),
          Wrap(
            children: [
              for (var value = 1; value <= 5; value++)
                IconButton(
                  tooltip: text(
                    '$value de 5 estrellas',
                    '$value out of 5 stars',
                  ),
                  onPressed: working
                      ? null
                      : () => setState(
                          () => stars = stars == value ? null : value,
                        ),
                  icon: Icon(
                    value <= (stars ?? 0) ? Icons.star : Icons.star_border,
                  ),
                ),
            ],
          ),
          for (final exercise in (form!['ejercicios'] as List).cast<Json>())
            DropdownButtonFormField<String>(
              key: ValueKey(exercise['id']),
              decoration: InputDecoration(
                labelText: exercise['sustitucion'] == true
                    ? '${exercise['nombre']} → ${exercise['realizado']}'
                    : exercise['nombre'] as String,
              ),
              isExpanded: true,
              items: [
                DropdownMenuItem(
                  value: '',
                  child: Text(text('Sin evaluar', 'Not rated')),
                ),
                for (final option in options.entries)
                  DropdownMenuItem(
                    value: option.key,
                    child: Text(option.value),
                  ),
              ],
              onChanged: working
                  ? null
                  : (value) => setState(() {
                      final id = exercise['id'].toString();
                      if (value == null || value.isEmpty) {
                        ratings.remove(id);
                      } else {
                        ratings[id] = value;
                      }
                    }),
            ),
          CheckboxListTile(
            contentPadding: EdgeInsets.zero,
            value: authorized,
            onChanged: working
                ? null
                : (value) => setState(() => authorized = value ?? false),
            title: Text(
              text(
                'Autorizo usar esta experiencia sin datos identificativos directos para mejorar futuros modelos.',
                'I agree to let FITTRACK use this experience without direct identifiers to improve future models.',
              ),
            ),
            subtitle: Text(
              text(
                'Puedes retirar el permiso desde tu perfil.',
                'You can withdraw permission from your profile.',
              ),
            ),
          ),
          FilledButton(
            onPressed: working || (stars == null && ratings.isEmpty)
                ? null
                : () => change(send: true),
            child: Text(text('Enviar evaluación', 'Send feedback')),
          ),
          TextButton(
            onPressed: working ? null : () => setState(() => hidden = true),
            child: Text(text('Omitir por ahora', 'Skip for now')),
          ),
        ],
        if (failed)
          Text(
            text(
              'No se pudo enviar o cargar la evaluación. Puedes volver a intentar.',
              'Feedback could not be sent or loaded. You can try again.',
            ),
          ),
      ],
    );
  }
}
