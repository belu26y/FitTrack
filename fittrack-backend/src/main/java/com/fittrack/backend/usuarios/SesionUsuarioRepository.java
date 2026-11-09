package com.fittrack.backend.usuarios;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SesionUsuarioRepository extends JpaRepository<SesionUsuario, Long> {
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update SesionUsuario s set s.fechaRevocacion = :ahora "
            + "where s.usuario = :usuario and s.fechaRevocacion is null")
    int revocarActivas(@org.springframework.data.repository.query.Param("usuario") Usuario usuario,
                      @org.springframework.data.repository.query.Param("ahora") java.time.OffsetDateTime ahora);
}
