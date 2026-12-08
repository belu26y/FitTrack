package com.fittrack.backend.perfiles;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import jakarta.persistence.*;
import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import com.fittrack.backend.usuarios.Usuario;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PerfilService {
    private final PerfilRepository perfiles;
    private final MedicionCorporalRepository mediciones;
    private final ObjetivoRepository objetivos;
    private final UsuarioObjetivoRepository usuariosObjetivos;
    private final EntityManager em;
    public PerfilService(PerfilRepository perfiles, MedicionCorporalRepository mediciones,
            ObjetivoRepository objetivos, UsuarioObjetivoRepository usuariosObjetivos, EntityManager em) {
        this.perfiles = perfiles; this.mediciones = mediciones; this.objetivos = objetivos;
        this.usuariosObjetivos = usuariosObjetivos; this.em = em;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PerfilResponse consultar(UsuarioResumen usuario) {
        return respuesta(usuario, perfiles.findByIdUsuario(usuario.idUsuario()).orElse(null));
    }

    @Transactional
    public void actualizarNombre(UsuarioResumen usuario, String nombre, String apellidos) {
        var perfil = perfiles.findByIdUsuario(usuario.idUsuario())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "La cuenta aún no tiene un perfil registrado."));
        perfil.nombre = nombre;
        perfil.apellidos = apellidos;
        perfil.fechaActualizacion = OffsetDateTime.now(ZoneOffset.UTC);
    }

    @Transactional(readOnly = true)
    public List<ObjetivoResponse> objetivosActivos() {
        return objetivos.findByActivoTrueOrderByIdAsc().stream().map(Objetivo::respuesta).toList();
    }

    @Transactional
    public PerfilResponse guardar(UsuarioResumen usuario, PerfilRequest r) {
        if (r.fechaNacimiento().isBefore(LocalDate.now().minusYears(120)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha de nacimiento debe estar dentro de los últimos 120 años.");
        // Bloquear la cuenta también serializa el primer PUT, cuando aún no existe perfil.
        if (em.find(Usuario.class, usuario.idUsuario(), LockModeType.PESSIMISTIC_WRITE) == null)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Autenticación requerida.");
        Set<Long> seleccion = r.idsObjetivos() == null ? Set.of() : new HashSet<>(r.idsObjetivos());
        var validos = objetivos.findByActivoTrueOrderByIdAsc().stream()
                .filter(o -> seleccion.contains(o.id)).map(Objetivo::respuesta).toList();
        if (validos.size() != seleccion.size())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uno o más objetivos no están disponibles.");
        var perfil = perfiles.findByIdUsuario(usuario.idUsuario()).orElseGet(() -> new Perfil(usuario.idUsuario()));
        perfil.actualizar(r);
        var anteriores = usuariosObjetivos.findByIdUsuarioAndActivoTrueOrderByIdObjetivoAsc(usuario.idUsuario());
        Set<Long> existentes = new HashSet<>();
        for (var anterior : anteriores) {
            if (anterior.idObjetivo == null) continue;
            existentes.add(anterior.idObjetivo);
            if (!seleccion.contains(anterior.idObjetivo)) anterior.finalizar();
        }
        usuariosObjetivos.flush();
        for (Long id : seleccion)
            if (!existentes.contains(id)) usuariosObjetivos.save(new UsuarioObjetivo(usuario.idUsuario(), id));
        BigDecimal pesoActual = pesoActual(usuario.idUsuario());
        if (r.pesoKg() != null && (pesoActual == null || r.pesoKg().compareTo(pesoActual) != 0)) {
            mediciones.save(new MedicionCorporal(usuario.idUsuario(), r.pesoKg()));
            pesoActual = r.pesoKg();
        }
        perfil.perfilCompleto = perfil.completo(pesoActual, validos);
        perfiles.saveAndFlush(perfil);
        return respuesta(usuario, perfil);
    }

    private BigDecimal pesoActual(Long usuario) {
        return mediciones.findFirstByIdUsuarioOrderByFechaMedicionDescIdDesc(usuario).map(m -> m.pesoKg).orElse(null);
    }
    private PerfilResponse respuesta(UsuarioResumen usuario, Perfil p) {
        BigDecimal peso = pesoActual(usuario.idUsuario());
        var seleccionados = usuariosObjetivos.findByIdUsuarioAndActivoTrueOrderByIdObjetivoAsc(usuario.idUsuario()).stream()
                .filter(o -> o.idObjetivo != null).map(o -> o.idObjetivo).collect(java.util.stream.Collectors.toSet());
        var catalogo = objetivos.findByActivoTrueOrderByIdAsc().stream()
                .filter(o -> seleccionados.contains(o.id)).map(Objetivo::respuesta).toList();
        if (p == null) return new PerfilResponse(usuario, null, null, null, null, null, null,
                peso, null, null, catalogo, null, false);
        return new PerfilResponse(usuario, p.nombre, p.apellidos, p.nombreUsuario, p.fechaNacimiento,
                Period.between(p.fechaNacimiento, LocalDate.now()).getYears(), p.estaturaCm, peso,
                p.nivelExperiencia, p.disponibilidadSemanal == null ? null : p.disponibilidadSemanal.intValue(),
                catalogo, p.genero, p.completo(peso, catalogo));
    }
}
