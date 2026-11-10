package com.fittrack.backend.perfiles;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioObjetivoRepository extends JpaRepository<UsuarioObjetivo, Long> {
    List<UsuarioObjetivo> findByIdUsuarioAndActivoTrueOrderByIdObjetivoAsc(Long idUsuario);
}
