import 'package:google_sign_in/google_sign_in.dart';
import 'package:flutter/services.dart';
import 'package:material_ui/material_ui.dart';

import '../../core/fittrack_theme.dart';
import '../../l10n/generated/app_localizations.dart';
import '../settings/settings_screen.dart';
import '../settings/settings_view_model.dart';
import 'session_view_model.dart';
import 'auth_repository.dart';

enum AccountPage { register, recover, verify, reset, resend }

class AuthScreen extends StatefulWidget {
  const AuthScreen(this.settings, this.session, {super.key});

  final SettingsViewModel settings;
  final SessionViewModel session;

  @override
  State<AuthScreen> createState() => _AuthScreenState();
}

class _AuthScreenState extends State<AuthScreen> {
  final email = TextEditingController();
  final password = TextEditingController();
  final confirmation = TextEditingController();
  final token = TextEditingController();
  AccountPage? page;
  bool visible = false;
  bool invalid = false;
  bool working = false;
  bool googleFailed = false;
  static const googleClient = String.fromEnvironment(
    'FITTRACK_GOOGLE_SERVER_CLIENT_ID',
  );
  static Future<void>? googleInitialization;

  Future<void> signInWithGoogle() async {
    if (working || widget.session.busy || googleClient.isEmpty) return;
    setState(() {
      working = true;
      googleFailed = false;
    });
    try {
      final google = GoogleSignIn.instance;
      await (googleInitialization ??= google.initialize(
        serverClientId: googleClient,
      ));
      final account = await google.authenticate();
      final token = account.authentication.idToken;
      if (!mounted) return;
      if (token == null || token.isEmpty) {
        setState(() => googleFailed = true);
        return;
      }
      await widget.session.loginGoogle(token);
    } on GoogleSignInException catch (error) {
      if (mounted && error.code != GoogleSignInExceptionCode.canceled) {
        setState(() => googleFailed = true);
      }
    } catch (_) {
      if (mounted) setState(() => googleFailed = true);
    } finally {
      if (mounted) setState(() => working = false);
    }
  }

  bool failed = false;
  bool invalidToken = false;
  bool done = false;
  String? unverifiedEmail;

  @override
  void dispose() {
    email.dispose();
    password.dispose();
    confirmation.dispose();
    token.dispose();
    super.dispose();
  }

  void go(AccountPage? next) => setState(() {
    page = next;
    unverifiedEmail = null;
    password.clear();
    confirmation.clear();
    token.clear();
    visible = invalid = failed = done = invalidToken = false;
  });

  bool get hasPassword =>
      page == null || page == AccountPage.register || page == AccountPage.reset;
  bool get hasEmail =>
      page == null ||
      page == AccountPage.register ||
      page == AccountPage.recover ||
      page == AccountPage.resend;
  bool get hasToken => page == AccountPage.verify || page == AccountPage.reset;

  Future<void> submit() async {
    if (working || widget.session.busy) return;
    final address = email.text.trim();
    final secret = password.text;
    final code = verificationCode(token.text, reset: page == AccountPage.reset);
    final strong =
        secret.runes.length >= 15 &&
        secret.runes.length <= 128 &&
        RegExp(r'\p{Lu}', unicode: true).hasMatch(secret) &&
        RegExp(r'\p{Ll}', unicode: true).hasMatch(secret) &&
        RegExp(r'\p{Nd}', unicode: true).hasMatch(secret) &&
        RegExp(r'[\p{P}\p{S}]', unicode: true).hasMatch(secret);
    setState(() {
      failed = invalidToken = false;
      invalid =
          (hasEmail &&
              !RegExp(r'^[^\s@]+@[^\s@]+\.[^\s@]+$').hasMatch(address)) ||
          (hasPassword &&
              (secret.isEmpty ||
                  (page != null &&
                      (!strong || confirmation.text != secret)))) ||
          (hasToken && code == null);
    });
    if (invalid) return;
    if (page == null) {
      await widget.session.login(address, secret);
      if (mounted) {
        password.clear();
        setState(() {
          unverifiedEmail =
              widget.session.issue == LoginIssue.unverified &&
                  email.text.trim() == address
              ? address
              : null;
        });
      }
      return;
    }
    final (path, body) = switch (page!) {
      AccountPage.register => (
        'registro',
        {'correo': address, 'contrasena': secret},
      ),
      AccountPage.resend => ('reenviar-verificacion', {'correo': address}),
      AccountPage.recover => (
        'contrasena/recuperacion/solicitar',
        {'correo': address},
      ),
      AccountPage.verify => ('verificar-correo', {'token': code!}),
      AccountPage.reset => (
        'contrasena/recuperacion/restablecer',
        {'token': code!, 'nuevaContrasena': secret},
      ),
    };
    await accountRequest(path, body);
  }

  Future<void> accountRequest(String path, Map<String, String> body) async {
    setState(() {
      working = true;
      failed = invalidToken = false;
    });
    try {
      await widget.session.repository.api.request(path, body: body);
      if (mounted) setState(() => done = true);
    } on ApiFailure catch (error) {
      if (mounted) {
        setState(() {
          invalidToken = hasToken && error.status == 400;
          failed = !invalidToken;
        });
      }
    } catch (_) {
      if (mounted) setState(() => failed = true);
    } finally {
      if (mounted) {
        password.clear();
        confirmation.clear();
        setState(() => working = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    final session = widget.session;
    final busy = session.busy || working;
    final configured = session.repository.api.configured;
    final title = switch (page) {
      null => s.welcome,
      AccountPage.register => s.register,
      AccountPage.recover => s.recover,
      AccountPage.verify => s.verify,
      AccountPage.reset => s.reset,
      AccountPage.resend => s.resend,
    };
    final issue = switch (session.issue) {
      LoginIssue.credentials => s.credentials,
      LoginIssue.connection => s.connection,
      LoginIssue.unverified => s.emailNotVerified,
      LoginIssue.expired => s.sessionExpired,
      LoginIssue.googleLinkRequired => s.googleLinkRequired,
      null => null,
    };
    final error = !configured
        ? s.apiMissing
        : invalid
        ? s.validation
        : invalidToken
        ? s.accountInvalidToken
        : failed
        ? s.connection
        : page == null
        ? issue
        : null;

    return PopScope(
      canPop: page == null || busy,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop && page != null && !busy) go(null);
      },
      child: Scaffold(
        body: SafeArea(
          child: Center(
            child: ConstrainedBox(
              constraints: const BoxConstraints(maxWidth: 560),
              child: ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  Container(
                    padding: const EdgeInsets.all(24),
                    decoration: BoxDecoration(
                      gradient: const LinearGradient(
                        colors: [Color(0xFF15112F), Color(0xFF291146)],
                      ),
                      borderRadius: BorderRadius.circular(20),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Image.asset(
                          'assets/fittrack-monogram.png',
                          width: 180,
                          semanticLabel: 'FITTRACK',
                        ),
                        const SizedBox(height: 16),
                        Text.rich(
                          TextSpan(
                            text: '${s.headline} ',
                            children: [
                              TextSpan(
                                text: s.headlineAccent,
                                style: const TextStyle(
                                  color: Color(0xFFC4A6FF),
                                ),
                              ),
                            ],
                          ),
                          style: theme.textTheme.headlineMedium?.copyWith(
                            color: const Color(0xFFF5F2FF),
                            fontWeight: FontWeight.w800,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 12),
                  FittrackPanel(
                    child: AutofillGroup(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.stretch,
                        children: [
                          Row(
                            children: [
                              Expanded(
                                child: Text(
                                  s.space.toUpperCase(),
                                  style: theme.textTheme.labelLarge,
                                ),
                              ),
                              PreferencesButton(widget.settings),
                            ],
                          ),
                          Text(
                            title,
                            style: theme.textTheme.headlineSmall?.copyWith(
                              fontWeight: FontWeight.w800,
                            ),
                          ),
                          if (page == null) Text(s.subtitle),
                          const SizedBox(height: 18),
                          if (!done) ...[
                            if (hasEmail) ...[
                              Text(s.email, style: theme.textTheme.labelLarge),
                              const SizedBox(height: 6),
                              TextField(
                                key: const Key('email'),
                                enabled: !busy,
                                controller: email,
                                onChanged: (_) =>
                                    setState(() => unverifiedEmail = null),
                                keyboardType: TextInputType.emailAddress,
                                autofillHints: const [AutofillHints.username],
                                inputFormatters: [
                                  LengthLimitingTextInputFormatter(150),
                                ],
                                decoration: InputDecoration(
                                  hintText: s.emailPlaceholder,
                                ),
                              ),
                              const SizedBox(height: 14),
                            ],
                            if (hasToken) ...[
                              TextField(
                                enabled: !busy,
                                controller: token,
                                autocorrect: false,
                                inputFormatters: [
                                  LengthLimitingTextInputFormatter(2048),
                                ],
                                decoration: InputDecoration(
                                  labelText: s.accountLinkOrCode,
                                ),
                              ),
                              const SizedBox(height: 14),
                            ],
                            if (hasPassword) ...[
                              Text(
                                s.password,
                                style: theme.textTheme.labelLarge,
                              ),
                              const SizedBox(height: 6),
                              TextField(
                                key: const Key('password'),
                                enabled: !busy,
                                controller: password,
                                obscureText: !visible,
                                autocorrect: false,
                                enableSuggestions: false,
                                autofillHints: [
                                  page == null
                                      ? AutofillHints.password
                                      : AutofillHints.newPassword,
                                ],
                                inputFormatters: [
                                  LengthLimitingTextInputFormatter(256),
                                ],
                                onSubmitted: page == null && configured
                                    ? (_) => submit()
                                    : null,
                                decoration: InputDecoration(
                                  suffixIcon: TextButton(
                                    onPressed: busy
                                        ? null
                                        : () => setState(
                                            () => visible = !visible,
                                          ),
                                    child: Text(visible ? s.hide : s.show),
                                  ),
                                ),
                              ),
                              if (page != null) ...[
                                const SizedBox(height: 14),
                                TextField(
                                  enabled: !busy,
                                  controller: confirmation,
                                  obscureText: !visible,
                                  decoration: InputDecoration(
                                    labelText: s.confirmPassword,
                                  ),
                                ),
                              ],
                              const SizedBox(height: 14),
                            ],
                            if (error != null)
                              Semantics(
                                liveRegion: true,
                                child: Text(
                                  error,
                                  style: TextStyle(
                                    color: theme.colorScheme.error,
                                  ),
                                ),
                              ),
                            if (busy) const LinearProgressIndicator(),
                            FilledButton(
                              onPressed: configured && !busy ? submit : null,
                              child: Text(
                                page == null
                                    ? (busy ? s.submitting : s.submit)
                                    : s.apply,
                              ),
                            ),
                            if (page == null && unverifiedEmail != null)
                              TextButton(
                                onPressed: busy
                                    ? null
                                    : () => accountRequest(
                                        'reenviar-verificacion',
                                        {'correo': unverifiedEmail!},
                                      ),
                                child: Text(s.resend),
                              ),
                          ] else
                            Semantics(
                              liveRegion: true,
                              child: Text(
                                page == AccountPage.verify ||
                                        page == AccountPage.reset
                                    ? s.accountDone
                                    : s.accountSent,
                              ),
                            ),
                          const SizedBox(height: 12),
                          if (page == null && !done) ...[
                            Center(child: Text(s.orLabel)),
                            OutlinedButton(
                              onPressed:
                                  configured && !busy && googleClient.isNotEmpty
                                  ? signInWithGoogle
                                  : null,
                              child: Text(
                                googleClient.isEmpty
                                    ? s.googlePending
                                    : s.googleButton,
                              ),
                            ),
                            if (googleFailed)
                              Semantics(
                                liveRegion: true,
                                child: Text(s.googleError),
                              ),
                            Wrap(
                              children: [
                                TextButton(
                                  onPressed: busy
                                      ? null
                                      : () => go(AccountPage.register),
                                  child: Text(s.register),
                                ),
                                TextButton(
                                  onPressed: busy
                                      ? null
                                      : () => go(AccountPage.recover),
                                  child: Text(s.recover),
                                ),
                              ],
                            ),
                            Wrap(
                              children: [
                                TextButton(
                                  onPressed: busy
                                      ? null
                                      : () => go(AccountPage.verify),
                                  child: Text(s.verify),
                                ),
                                TextButton(
                                  onPressed: busy
                                      ? null
                                      : () => go(AccountPage.resend),
                                  child: Text(s.resend),
                                ),
                              ],
                            ),
                            Text(
                              s.sessionNote,
                              style: theme.textTheme.bodySmall,
                            ),
                          ] else ...[
                            if (page == AccountPage.register ||
                                (page == null && done))
                              TextButton(
                                onPressed: busy
                                    ? null
                                    : () => go(AccountPage.verify),
                                child: Text(s.verify),
                              ),
                            if (page == AccountPage.recover)
                              TextButton(
                                onPressed: busy
                                    ? null
                                    : () => go(AccountPage.reset),
                                child: Text(s.reset),
                              ),
                            TextButton(
                              onPressed: busy ? null : () => go(null),
                              child: Text(s.backLogin),
                            ),
                          ],
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}

String? verificationCode(String input, {required bool reset}) {
  final value = input.trim();
  final pattern = RegExp(r'^[A-Za-z0-9_-]{43}$');
  if (pattern.hasMatch(value)) return value;
  final uri = Uri.tryParse(value);
  if (uri == null ||
      !uri.hasAuthority ||
      !const ['https', 'http'].contains(uri.scheme)) {
    return null;
  }
  final path = reset ? '/restablecer-contrasena' : '/verificar-correo';
  if (uri.path != path && uri.path != '$path.html') return null;
  final code = RegExp(r'^token=([A-Za-z0-9_-]{43})$').firstMatch(uri.fragment);
  return code?.group(1);
}
