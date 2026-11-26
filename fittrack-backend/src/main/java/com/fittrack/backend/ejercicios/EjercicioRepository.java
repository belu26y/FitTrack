package com.fittrack.backend.ejercicios;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface EjercicioRepository extends JpaRepository<Ejercicio, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Ejercicio e where e.id=:id and e.creador=:usuario and e.sistema=false")
    Optional<Ejercicio> propio(@Param("id") long id, @Param("usuario") long usuario);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Ejercicio e where e.id=:id and e.sistema=true")
    Optional<Ejercicio> sistema(@Param("id") long id);
}
