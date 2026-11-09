package com.fittrack.backend.usuarios;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TokenRecuperacionContrasenaRepository extends JpaRepository<TokenRecuperacionContrasena, Long> {
    Optional<TokenRecuperacionContrasena> findByTokenHash(String hash);
    @org.springframework.data.jpa.repository.Query("select t.usuario.correo from TokenRecuperacionContrasena t where t.tokenHash = :hash")
    Optional<String> findCorreoByHash(@org.springframework.data.repository.query.Param("hash") String hash);
    List<TokenRecuperacionContrasena> findByUsuarioOrderByFechaCreacionDesc(Usuario usuario);
}
