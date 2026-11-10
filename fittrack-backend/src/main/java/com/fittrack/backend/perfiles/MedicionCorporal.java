package com.fittrack.backend.perfiles;

import java.math.BigDecimal;
import java.time.*;
import jakarta.persistence.*;

@Entity @Table(name = "mediciones_corporales")
public class MedicionCorporal {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "id_medicion") Long id;
    @Column(name = "id_usuario", nullable = false) Long idUsuario;
    @Column(name = "peso_kg", nullable = false, precision = 6, scale = 2) BigDecimal pesoKg;
    @Column(name = "fecha_medicion", nullable = false) OffsetDateTime fechaMedicion;
    protected MedicionCorporal() {}
    MedicionCorporal(Long usuario, BigDecimal peso) {
        idUsuario = usuario; pesoKg = peso; fechaMedicion = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
