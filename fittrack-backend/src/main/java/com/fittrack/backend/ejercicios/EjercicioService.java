package com.fittrack.backend.ejercicios;

import java.net.URI;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static com.fittrack.backend.ejercicios.EjercicioResponse.*;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class EjercicioService {
    private final EjercicioRepository ejercicios;
    private final CatalogoRepository catalogo;
    public EjercicioService(EjercicioRepository ejercicios, CatalogoRepository catalogo) {
        this.ejercicios = ejercicios; this.catalogo = catalogo;
    }
    public Metadata metadata(long usuario) { return catalogo.metadata(usuario); }
    public List<CatalogoRepository.ResumenCatalogo> catalogoAdmin(long usuario, String texto, String idioma, boolean archivados) {
        if (texto.length() > 150 || !Set.of("es","en").contains(idioma)) throw invalido();
        return catalogo.catalogoAdmin(usuario, texto.strip(), "en".equals(idioma), archivados);
    }
    public Pagina listar(long usuario,String texto,Long grupo,Long equipo,EjercicioRequest.Dificultad dificultad,String origen,int pagina,int tamano,String idioma) {
        if (pagina < 0 || tamano < 1 || tamano > 60 || (texto != null && texto.length()>150)
                || !Set.of("es","en").contains(idioma) || !Set.of("TODOS","SISTEMA","PERSONALIZADO").contains(origen)) throw invalido();
        return catalogo.listar(usuario,texto,grupo,equipo,dificultad == null ? null : dificultad.name(),origen,pagina,tamano,null,"en".equals(idioma));
    }
    public EjercicioResponse detalle(long usuario,long id,String idioma) {
        if (!Set.of("es","en").contains(idioma)) throw invalido();
        return catalogo.listar(usuario,null,null,null,null,"TODOS",0,1,id,"en".equals(idioma)).contenido().stream().findFirst().orElseThrow(EjercicioService::ausente);
    }
    @Transactional
    public EjercicioResponse guardar(long usuario,Long id,EjercicioRequest r) {
        Ejercicio e = id == null ? new Ejercicio(usuario) : ejercicios.propio(id,usuario).orElseThrow(EjercicioService::ausente);
        return guardarEjercicio(usuario, e, r);
    }
    @Transactional
    public EjercicioResponse crearEnCatalogo(long usuario, EjercicioRequest r) {
        var ejercicio = guardarEjercicio(usuario, Ejercicio.deCatalogo(), r);
        catalogo.auditar(usuario, ejercicio.id(), "CREAR");
        return ejercicio;
    }
    public EjercicioResponse detalleAdmin(long usuario, long id) {
        return catalogo.listar(usuario,null,null,null,null,"SISTEMA",0,1,id,false,true)
                .contenido().stream().findFirst().orElseThrow(EjercicioService::ausente);
    }
    @Transactional
    public EjercicioResponse editarCatalogo(long usuario, long id, EjercicioRequest r) {
        var ejercicio = guardarEjercicio(usuario, ejercicios.sistema(id).orElseThrow(EjercicioService::ausente), r);
        catalogo.auditar(usuario, id, "EDITAR");
        return ejercicio;
    }
    @Transactional
    public void cambiarDisponibilidad(long usuario, long id, boolean activo) {
        var ejercicio = ejercicios.sistema(id).orElseThrow(EjercicioService::ausente);
        if (ejercicio.activo == activo) return;
        ejercicio.activo = activo;
        ejercicio.actualizado = Instant.now();
        ejercicios.flush();
        catalogo.auditar(usuario,id,activo ? "RESTAURAR" : "ARCHIVAR");
    }
    private EjercicioResponse guardarEjercicio(long usuario, Ejercicio e, EjercicioRequest r) {
        if (!e.activo) throw ausente();
        var metadata = metadata(usuario);
        validar(metadata,r,e.id,usuario);
        var otro = metadata.equipamientos().stream()
            .filter(opcion -> "OTRO".equals(opcion.codigo()) && r.equipamientos().contains(opcion.id()))
            .findFirst().orElse(null);
        String nombreOtro = r.otroEquipamiento() == null ? null : r.otroEquipamiento().replaceAll("(?U)\\s+", " ").strip();
        if (nombreOtro != null && (otro == null || nombreOtro.isEmpty() || nombreOtro.length() > 100
                || nombreOtro.codePoints().anyMatch(Character::isISOControl)
                || nombreOtro.equalsIgnoreCase("Other")
                || metadata.equipamientos().stream().anyMatch(opcion -> nombreOtro.equalsIgnoreCase(opcion.nombre()))))
            throw equipamientoInvalido();
        e.actualizar(r); ejercicios.saveAndFlush(e); catalogo.relaciones(e.id,r,otro == null ? null : otro.id(),nombreOtro);
        return detalle(usuario,e.id,"es");
    }
    @Transactional
    public void archivar(long usuario,long id) {
        var e = ejercicios.propio(id,usuario).orElseThrow(EjercicioService::ausente);
        if (e.activo) { e.activo=false; e.actualizado=Instant.now(); }
    }
    public List<CatalogoRepository.ResumenCatalogo> archivados(long usuario, String idioma) {
        return catalogo.resumen(usuario,"","en".equals(idioma),true,false);
    }
    @Transactional
    public void restaurar(long usuario,long id) {
        var e=ejercicios.propio(id,usuario).orElseThrow(EjercicioService::ausente);
        if (!e.activo) { e.activo=true; e.actualizado=Instant.now(); }
    }
    private void validar(Metadata m,EjercicioRequest r,Long exercise,long usuario) {
        var ids = new HashSet<>(r.principales());
        if (ids.size()!=r.principales().size() || !Collections.disjoint(ids,r.secundarios())) throw invalido();
        ids.addAll(r.secundarios());
        if (new HashSet<>(r.secundarios()).size()!=r.secundarios().size()
                || !m.grupos().stream().map(Opcion::id).toList().containsAll(ids)
                || new HashSet<>(r.equipamientos()).size()!=r.equipamientos().size()
                || !m.equipamientos().stream().map(Opcion::id).toList().containsAll(r.equipamientos())) throw invalido();
        for (var media : r.multimedia()) if (!recursoSeguro(media.recursoUrl()) && !(media.recursoUrl().startsWith("/api/v1/ejercicios/") && catalogo.recursoPropio(usuario,exercise,media.recursoUrl()))) throw invalido();
    }
    static boolean recursoSeguro(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost()!=null && uri.getUserInfo()==null;
        } catch (IllegalArgumentException ex) { return false; }
    }
    static ResponseStatusException ausente() { return new ResponseStatusException(HttpStatus.NOT_FOUND,"Ejercicio no disponible."); }
    static ResponseStatusException invalido() { return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Revisa los campos, músculos, equipamientos y recursos del ejercicio."); }
    private static ResponseStatusException equipamientoInvalido() {
        var error = new ResponseStatusException(HttpStatus.BAD_REQUEST,"Escribe un nombre de equipamiento válido que no esté en la lista, de hasta 100 caracteres.");
        error.getBody().setProperty("codigo", "EQUIPAMIENTO_PERSONALIZADO_INVALIDO");
        return error;
    }
}
