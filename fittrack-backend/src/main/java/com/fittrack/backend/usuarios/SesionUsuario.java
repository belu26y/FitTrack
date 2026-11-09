package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "sesiones_usuario")
public class SesionUsuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_sesion", nullable = false)
    private Long idSesion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    @Column(name = "refresh_token_hash", length = 255, nullable = false, unique = true)
    private String refreshTokenHash;

    @Column(name = "dispositivo", length = 150)
    private String dispositivo;

    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private OffsetDateTime fechaCreacion;

    @Column(name = "fecha_expiracion", nullable = false)
    private OffsetDateTime fechaExpiracion;

    @Column(name = "fecha_revocacion")
    private OffsetDateTime fechaRevocacion;

    protected SesionUsuario() {}

    public SesionUsuario(Usuario usuario, String hash, String dispositivo,
                         OffsetDateTime creacion, OffsetDateTime expiracion) {
        this.usuario = usuario;
        this.refreshTokenHash = hash;
        this.dispositivo = dispositivo;
        this.fechaCreacion = creacion;
        this.fechaExpiracion = expiracion;
    }

    public Long getIdSesion() { return idSesion; }
    public boolean activa(OffsetDateTime ahora) {
        return fechaRevocacion == null && fechaExpiracion.isAfter(ahora);
    }
    public void rotar(String hash) { refreshTokenHash = hash; }
    public void revocar(OffsetDateTime ahora) {
        if (fechaRevocacion == null) fechaRevocacion = ahora;
    }
    public Usuario getUsuario() { return usuario; }
    public String getRefreshTokenHash() { return refreshTokenHash; }
    public String getDispositivo() { return dispositivo; }
    public OffsetDateTime getFechaCreacion() { return fechaCreacion; }
    public OffsetDateTime getFechaExpiracion() { return fechaExpiracion; }
    public OffsetDateTime getFechaRevocacion() { return fechaRevocacion; }
}
