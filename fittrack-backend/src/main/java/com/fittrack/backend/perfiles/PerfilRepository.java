package com.fittrack.backend.perfiles;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PerfilRepository extends JpaRepository<Perfil, Long> {
    Optional<Perfil> findByIdUsuario(Long idUsuario);
}
