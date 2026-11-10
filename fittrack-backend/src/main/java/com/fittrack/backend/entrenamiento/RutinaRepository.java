package com.fittrack.backend.entrenamiento;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RutinaRepository extends JpaRepository<RutinaEntity,Long> {
    Optional<RutinaEntity> findByIdAndUsuarioAndActivaTrue(long id,long usuario);
}
