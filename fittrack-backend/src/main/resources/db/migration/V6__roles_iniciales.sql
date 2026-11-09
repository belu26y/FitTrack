INSERT INTO roles (nombre, descripcion, activo)
VALUES
    ('USUARIO', 'Rol estándar para registrar entrenamientos, gestionar rutinas y consultar el progreso.', TRUE),
    ('ADMINISTRADOR', 'Rol reservado para futuras funciones administrativas del sistema.', TRUE)
ON CONFLICT (nombre) DO NOTHING;
