package com.fittrack.backend.usuarios;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "identidades_federadas", uniqueConstraints = {
        @UniqueConstraint(name = "uq_identidades_subject", columnNames = {"proveedor", "subject_proveedor"}),
        @UniqueConstraint(name = "uq_identidades_usuario_proveedor", columnNames = {"id_usuario", "proveedor"})})
public class IdentidadFederada {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_identidad")
    private Long idIdentidad;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;
    @Enumerated(EnumType.STRING)
    @Column(name = "proveedor", nullable = false, length = 30)
    private ProveedorIdentidad proveedor;
    @Column(name = "subject_proveedor", nullable = false, length = 255)
    private String subjectProveedor;
    @Column(name = "correo_proveedor", length = 150)
    private String correoProveedor;
    @Column(name = "email_verificado_proveedor", nullable = false)
    private boolean emailVerificadoProveedor;
    @Column(name = "fecha_vinculacion", nullable = false, updatable = false)
    private OffsetDateTime fechaVinculacion;
    @Column(name = "ultimo_login")
    private OffsetDateTime ultimoLogin;

    protected IdentidadFederada() {}
    public IdentidadFederada(Usuario usuario, GoogleIdentityClaims claims, OffsetDateTime ahora) {
        this.usuario = usuario;
        proveedor = ProveedorIdentidad.GOOGLE;
        subjectProveedor = claims.subject();
        fechaVinculacion = ahora;
        registrarLogin(claims, ahora);
    }
    public void registrarLogin(GoogleIdentityClaims claims, OffsetDateTime ahora) {
        correoProveedor = claims.email();
        emailVerificadoProveedor = claims.emailVerified();
        ultimoLogin = ahora;
    }
    public Long getIdIdentidad() { return idIdentidad; }
    public Usuario getUsuario() { return usuario; }
    public ProveedorIdentidad getProveedor() { return proveedor; }
    public String getSubjectProveedor() { return subjectProveedor; }
    public String getCorreoProveedor() { return correoProveedor; }
    public boolean isEmailVerificadoProveedor() { return emailVerificadoProveedor; }
    public OffsetDateTime getFechaVinculacion() { return fechaVinculacion; }
    public OffsetDateTime getUltimoLogin() { return ultimoLogin; }
}
