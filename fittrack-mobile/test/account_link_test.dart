import 'package:fittrack_mobile/features/auth/auth_screen.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('Acepta el código y el enlace del flujo correspondiente', () {
    final code = 'a' * 43;
    expect(verificationCode(code, reset: false), code);
    expect(
      verificationCode(
        'https://fittrack.example.invalid/verificar-correo.html#token=$code',
        reset: false,
      ),
      code,
    );
    expect(
      verificationCode(
        'https://fittrack.example.invalid/restablecer-contrasena.html#token=$code',
        reset: true,
      ),
      code,
    );
    expect(
      verificationCode(
        'https://fittrack.example.invalid/restablecer-contrasena.html#token=$code',
        reset: false,
      ),
      isNull,
    );
    expect(
      verificationCode(
        'https://fittrack.example.invalid/verificar-correo.html?token=$code',
        reset: false,
      ),
      isNull,
    );
  });
}
