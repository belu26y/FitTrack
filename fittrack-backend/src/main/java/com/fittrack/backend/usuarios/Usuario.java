package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

@Entity
@Table(name = "usuarios")
public class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_usuario", nullable = false)
    private Long idUsuario;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "id_rol", nullable = false)
    private Rol rol;

    @Column(name = "correo", length = 150, nullable = false, unique = true)
    private String correo;

    @Column(name = "contrasena_hash", length = 255)
    private String contrasenaHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", length = 20, nullable = false)
    private EstadoUsuario estado = EstadoUsuario.ACTIVO;

    @Column(name = "correo_verificado", nullable = false)
    private boolean correoVerificado;

    @Generated(event = EventType.INSERT)
    @Column(name = "fecha_creacion", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime fechaCreacion;

    @Column(name = "ultimo_acceso")
    private OffsetDateTime ultimoAcceso;

    @Column(name = "intentos_login_fallidos", nullable = false)
    private int intentosLoginFallidos;
    @Column(name = "ultimo_intento_login_fallido")
    private OffsetDateTime ultimoIntentoLoginFallido;
    @Column(name = "bloqueado_hasta")
    private OffsetDateTime bloqueadoHasta;
    @Column(name = "version_acceso", nullable = false)
    private long versionAcceso;

    public long getVersionAcceso() { return versionAcceso; }

    void cambiarCorreoVerificado(String nuevo) {
        correo = nuevo;
        versionAcceso++;
    }
    public int getIntentosLoginFallidos() { return intentosLoginFallidos; }
    public OffsetDateTime getUltimoIntentoLoginFallido() { return ultimoIntentoLoginFallido; }
    public OffsetDateTime getBloqueadoHasta() { return bloqueadoHasta; }
    public void falloLogin(OffsetDateTime ahora, int limite, java.time.Duration bloqueo) {
        intentosLoginFallidos++;
        ultimoIntentoLoginFallido = ahora;
        if (intentosLoginFallidos >= limite) bloqueadoHasta = ahora.plus(bloqueo);
    }
    public void reiniciarIntentos() { intentosLoginFallidos = 0; bloqueadoHasta = null; }

    public Long getIdUsuario() { return idUsuario; }
    public Rol getRol() { return rol; }
    public void setRol(Rol rol) { this.rol = rol; }
    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }
    public String getContrasenaHash() { return contrasenaHash; }
    public void setContrasenaHash(String contrasenaHash) { this.contrasenaHash = contrasenaHash; }
    public EstadoUsuario getEstado() { return estado; }
    public void setEstado(EstadoUsuario estado) { this.estado = estado; }
    public boolean isCorreoVerificado() { return correoVerificado; }
    public void setCorreoVerificado(boolean correoVerificado) { this.correoVerificado = correoVerificado; }
    public OffsetDateTime getFechaCreacion() { return fechaCreacion; }
    public OffsetDateTime getUltimoAcceso() { return ultimoAcceso; }
    public void setUltimoAcceso(OffsetDateTime ultimoAcceso) { this.ultimoAcceso = ultimoAcceso; }
}
