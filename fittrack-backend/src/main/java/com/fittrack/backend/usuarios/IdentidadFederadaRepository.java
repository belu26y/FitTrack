package com.fittrack.backend.usuarios;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IdentidadFederadaRepository extends JpaRepository<IdentidadFederada, Long> {
    Optional<IdentidadFederada> findByProveedorAndSubjectProveedor(ProveedorIdentidad proveedor, String subject);
    boolean existsByUsuario_IdUsuarioAndProveedor(Long idUsuario, ProveedorIdentidad proveedor);
}
