package com.fittrack.backend.usuarios;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SesionUsuarioRepository extends JpaRepository<SesionUsuario, Long> {
    boolean existsByIdSesionAndUsuario_IdUsuarioAndFechaRevocacionIsNullAndFechaExpiracionAfter(
            long idSesion, long idUsuario, java.time.OffsetDateTime ahora);

    @org.springframework.data.jpa.repository.Query("select s.usuario.correo from SesionUsuario s where s.refreshTokenHash = :hash")
    java.util.Optional<String> findCorreoByHash(@org.springframework.data.repository.query.Param("hash") String hash);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from SesionUsuario s where s.refreshTokenHash = :hash")
    java.util.Optional<SesionUsuario> findByHashForUpdate(@org.springframework.data.repository.query.Param("hash") String hash);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update SesionUsuario s set s.fechaRevocacion = :ahora "
            + "where s.usuario = :usuario and s.fechaRevocacion is null")
    int revocarActivas(@org.springframework.data.repository.query.Param("usuario") Usuario usuario,
                      @org.springframework.data.repository.query.Param("ahora") java.time.OffsetDateTime ahora);
}
