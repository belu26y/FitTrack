package com.fittrack.backend.perfiles;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObjetivoRepository extends JpaRepository<Objetivo, Long> {
    List<Objetivo> findByActivoTrueOrderByIdAsc();
    Optional<Objetivo> findByIdAndActivoTrue(Long id);
}
