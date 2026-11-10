package com.fittrack.backend.perfiles;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicionCorporalRepository extends JpaRepository<MedicionCorporal, Long> {
    Optional<MedicionCorporal> findFirstByIdUsuarioOrderByFechaMedicionDescIdDesc(Long idUsuario);
}
