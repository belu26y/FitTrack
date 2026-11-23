package com.fittrack.backend.entrenamiento;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import static com.fittrack.backend.entrenamiento.EntrenamientoDto.*;

@Service
@Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
public class EntrenamientoService {
    private final EntrenamientoRepository repository;
    private final com.fittrack.backend.perfiles.PerfilService perfiles;
    public record ContextoIa(java.util.List<com.fittrack.backend.perfiles.ObjetivoResponse> objetivos,String experiencia,Integer disponibilidad,boolean disponible,boolean orientativa,List<String> faltantes) {}
    private final org.springframework.context.ApplicationEventPublisher eventos;
    public EntrenamientoService(EntrenamientoRepository repository,com.fittrack.backend.perfiles.PerfilService perfiles,
                                org.springframework.context.ApplicationEventPublisher eventos) {
        this.repository=repository;
        this.perfiles=perfiles;
        this.eventos=eventos;
    }
    LocalDate date(String zone) {
        try { return LocalDate.now(ZoneId.of(zone)); }
        catch(DateTimeException e) { throw EntrenamientoRepository.invalid(); }
    }
    public List<Map<String,Object>> routines(long u) { return repository.routines(u); }
    public Map<String,Object> routine(long u,long id) { return repository.routine(u,id); }
    @Transactional public Map<String,Object> saveRoutine(long u,Long id,Rutina r) { return repository.saveRoutine(u,id,r); }
    @Transactional public void archive(long u,long id) { repository.archiveRoutine(u,id); }
    public Map<String,Object> plan(long u) { return repository.plan(u); }
    @Transactional public Map<String,Object> savePlan(long u,Plan p,String zone) { return repository.savePlan(u,p,date(zone)); }
    public Map<String,Object> today(long u,String zone) { return repository.today(u,date(zone)); }
    public Map<String,Object> current(long u) { return repository.current(u); }
    @Transactional public Map<String,Object> start(long u,String zone,String idioma) { if(!Set.of("es","en").contains(idioma)) throw EntrenamientoRepository.invalid(); return repository.start(u,date(zone),zone,"en".equals(idioma)); }
    public Map<String,Object> session(long u,long id) { return repository.session(u,id); }
    @Transactional public Map<String,Object> set(long u,long id,long exercise,int number,Serie r) { return repository.saveSet(u,id,exercise,number,r); }
    @Transactional public Map<String,Object> substitute(long u,long id,long exercise,Sustitucion r) { return repository.substitute(u,id,exercise,r.idEjercicio()); }
    @Transactional public Map<String,Object> close(long u,long id,Cierre r) {
        var cierre = repository.close(u,id,r.estado());
        if(cierre.completadoNuevo())
            eventos.publishEvent(new com.fittrack.backend.notificaciones.RecordatorioRecuperacion.EntrenamientoCompletado(u,id));
        return cierre.sesion();
    }
    @Transactional public Map<String,Object> extra(long u,long id,long exercise) { return repository.extra(u,id,exercise); }
    public List<Map<String,Object>> loadHistory(long u,long exercise) { return repository.loadHistory(u,exercise); }
    public ContextoIa contextoIa(com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen u) {
        return contextoIa(u, false);
    }
    public ContextoIa contextoIa(com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen u, boolean permitirSinObjetivos) {
        var p=perfiles.consultar(u);
        if(!permitirSinObjetivos && p.objetivos().isEmpty()) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Completa tus objetivos en tu perfil para generar una rutina asistida por IA.");
        return new ContextoIa(p.objetivos(),p.nivelExperiencia(),p.disponibilidadSemanal(),false,true,
                ContextoFisicoJornada.faltantesPerfil(p,date("America/La_Paz")));
    }
    List<EntrenamientoRepository.AvisoAyer> avisosAyer(long usuario,String zona,List<Long> grupos) {
        return repository.avisosAyer(usuario,date(zona).minusDays(1),grupos);
    }
    public PersonalizacionJornada.Contexto contextoAutomatico(
            com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen usuario, String zona) {
        ZoneId zone;
        try { zone = ZoneId.of(zona); }
        catch (DateTimeException e) { throw EntrenamientoRepository.invalid(); }
        return repository.contextoAutomatico(usuario.idUsuario(), perfiles.consultar(usuario), ZonedDateTime.now(zone));
    }
    public Map<String,Object> progress(long u,String zone) { return repository.progress(u,date(zone)); }
}
