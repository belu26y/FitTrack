package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "tokens_recuperacion_contrasena")
public class TokenRecuperacionContrasena {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_token")
    private Long idToken;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;
    @Column(name = "fecha_creacion", nullable = false)
    private OffsetDateTime fechaCreacion;
    @Column(name = "fecha_expiracion", nullable = false)
    private OffsetDateTime fechaExpiracion;
    @Column(name = "fecha_utilizacion")
    private OffsetDateTime fechaUtilizacion;
    @Column(name = "fecha_invalidacion")
    private OffsetDateTime fechaInvalidacion;
    protected TokenRecuperacionContrasena() {}
    public TokenRecuperacionContrasena(Usuario usuario, String hash, OffsetDateTime ahora, OffsetDateTime expiracion) {
        this.usuario = usuario; this.tokenHash = hash; this.fechaCreacion = ahora; this.fechaExpiracion = expiracion;
    }
    public Usuario getUsuario() { return usuario; }
    public String getTokenHash() { return tokenHash; }
    public OffsetDateTime getFechaCreacion() { return fechaCreacion; }
    public OffsetDateTime getFechaExpiracion() { return fechaExpiracion; }
    public OffsetDateTime getFechaUtilizacion() { return fechaUtilizacion; }
    public OffsetDateTime getFechaInvalidacion() { return fechaInvalidacion; }
    public void utilizar(OffsetDateTime ahora) { fechaUtilizacion = ahora; }
    public void invalidar(OffsetDateTime ahora) { fechaInvalidacion = ahora; }
    public boolean activo(OffsetDateTime ahora) {
        return fechaUtilizacion == null && fechaInvalidacion == null && fechaExpiracion.isAfter(ahora);
    }
}
