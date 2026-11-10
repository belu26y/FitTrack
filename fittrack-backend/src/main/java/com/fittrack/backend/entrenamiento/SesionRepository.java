package com.fittrack.backend.entrenamiento;

import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;

public interface SesionRepository extends JpaRepository<SesionEntity,Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SesionEntity> findByIdAndUsuario(long id,long usuario);
}
