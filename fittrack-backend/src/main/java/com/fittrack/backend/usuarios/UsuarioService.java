package com.fittrack.backend.usuarios;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UsuarioService {
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final PasswordEncoder encoder;
    private final PasswordBlocklistService blocklist;
    private final VerificacionCorreoService verificacion;

    public UsuarioService(UsuarioRepository usuarios, RolRepository roles, PasswordEncoder encoder, PasswordBlocklistService blocklist, VerificacionCorreoService verificacion) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.encoder = encoder;
        this.blocklist = blocklist;
        this.verificacion = verificacion;
    }

    @Transactional
    public RegistroResponse registrar(RegistroRequest solicitud) {
        blocklist.validar(solicitud.contrasena());
        if (usuarios.existsByCorreoIgnoreCase(solicitud.correo())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El correo ya esta registrado.");
        }
        Rol rol = roles.findByNombre("USUARIO").filter(Rol::isActivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "El rol USUARIO no esta disponible para registro."));
        Usuario usuario = new Usuario();
        usuario.setCorreo(solicitud.correo());
        usuario.setContrasenaHash(encoder.encode(solicitud.contrasena()));
        usuario.setRol(rol);
        usuario.setEstado(EstadoUsuario.ACTIVO);
        usuario.setCorreoVerificado(false);
        // Todos los registros públicos guardan correo normalizado; UNIQUE resuelve carreras entre ellos.
        usuario = usuarios.saveAndFlush(usuario);
        verificacion.crear(usuario, java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
        return new RegistroResponse(usuario.getIdUsuario(), usuario.getCorreo(), usuario.getEstado(),
                rol.getNombre(), usuario.isCorreoVerificado());
    }
}
