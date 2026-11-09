package com.fittrack.backend.usuarios;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TokenVerificacionCorreoRepository extends JpaRepository<TokenVerificacionCorreo, Long> {
    Optional<TokenVerificacionCorreo> findByTokenHash(String hash);
    @org.springframework.data.jpa.repository.Query("select t.usuario.correo from TokenVerificacionCorreo t where t.tokenHash = :hash")
    Optional<String> findCorreoByHash(@org.springframework.data.repository.query.Param("hash") String hash);
    List<TokenVerificacionCorreo> findByUsuarioOrderByFechaCreacionDesc(Usuario usuario);
}
