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
    private final com.fittrack.backend.perfiles.PerfilEntrenamientoController preferencias;
    private final com.fittrack.backend.perfiles.PerfilService perfiles;
    public record ContextoIa(java.util.List<com.fittrack.backend.perfiles.ObjetivoResponse> objetivos,String experiencia,Integer disponibilidad,boolean disponible,boolean orientativa,List<String> faltantes) {}
    private final org.springframework.context.ApplicationEventPublisher eventos;
    public EntrenamientoService(EntrenamientoRepository repository,com.fittrack.backend.perfiles.PerfilService perfiles,
                                org.springframework.context.ApplicationEventPublisher eventos,
                                com.fittrack.backend.perfiles.PerfilEntrenamientoController preferencias) {
        this.repository=repository;
        this.perfiles=perfiles;
        this.eventos=eventos;
        this.preferencias=preferencias;
    }
    LocalDate date(String zone) {
        try { return LocalDate.now(ZoneId.of(zone)); }
        catch(DateTimeException e) { throw EntrenamientoRepository.invalid(); }
    }
    public List<Map<String,Object>> routines(long u) { return repository.routines(u); }
    public List<Map<String,Object>> archivedRoutines(long u) { return repository.routines(u,true); }
    @Transactional public void changeRoutineArchive(long u,long id,boolean archived) {
        repository.changeRoutineArchive(u,id,archived);
    }
    public Map<String,Object> routine(long u,long id) { return repository.routine(u,id); }
    @Transactional public Map<String,Object> saveRoutine(long u,Long id,Rutina r) { return repository.saveRoutine(u,id,r); }
    @Transactional public void archive(long u,long id,String zone) { repository.archiveRoutine(u,id,date(zone)); }
    public Map<String,Object> plan(long u,String zone) { return repository.planView(u,date(zone)); }
    @Transactional public Map<String,Object> savePlan(long u,Plan p,String zone) { return repository.savePlan(u,p,date(zone)); }
    public Map<String,Object> today(long u,String zone) {
        var fecha=date(zone);
        var resumen=new LinkedHashMap<>(repository.today(u,fecha));
        resumen.put("racha",repository.streak(u,fecha));
        return resumen;
    }
    public Map<String,Object> current(long u) { return repository.withPreviousSets(u, repository.current(u)); }
    public List<Map<String,Object>> personalRecords(long u) { return repository.personalRecords(u); }
    public Map<String,Object> constancy(long u,String zone,LocalDate month) {
        var today = date(zone);
        var start = (month == null ? today : month).withDayOfMonth(1);
        if (start.isAfter(today) || start.isBefore(LocalDate.of(1900,1,1))) throw EntrenamientoRepository.invalid();
        var calendario=repository.constancy(u,today,start,zone);
        var perfil=preferencias.buscar(u);
        if(perfil!=null && calendario.get("dias") instanceof List<?> dias) {
            for(var valor:dias) {
                if(!(valor instanceof Map<?,?> fila) || !"INCUMPLIDO".equals(fila.get("estado"))) continue;
                var fecha=LocalDate.parse(fila.get("fecha").toString());
                if(!perfil.dias(fecha).containsKey(fecha.getDayOfWeek())) {
                    @SuppressWarnings("unchecked") var dia=(Map<String,Object>)fila;
                    dia.put("estado",perfil.flexible()?"SIN_REGISTRO":"DESCANSO");
                    dia.put("rutina",null);
                    dia.put("gruposProgramados",null);
                }
            }
        }
        return calendario;
    }
    @Transactional public Map<String,Object> start(long u,String zone,String idioma) {
        if(!Set.of("es","en").contains(idioma)) throw EntrenamientoRepository.invalid();
        return repository.withPreviousSets(u, repository.start(u,date(zone),zone,"en".equals(idioma)));
    }
    public Map<String,Object> session(long u,long id) { return repository.withPreviousSets(u, repository.session(u,id)); }
    @Transactional public Map<String,Object> set(long u,long id,long exercise,int number,Serie r) { return repository.saveSet(u,id,exercise,number,r); }
    @Transactional public Map<String,Object> substitute(long u,long id,long exercise,Sustitucion r) {
        return repository.withPreviousSets(u, repository.substitute(u,id,exercise,r.idEjercicio()));
    }
    @Transactional public Map<String,Object> close(long u,long id,Cierre r) {
        var cierre = repository.close(u,id,r.estado());
        if(cierre.completadoNuevo())
            eventos.publishEvent(new com.fittrack.backend.notificaciones.RecordatorioRecuperacion.EntrenamientoCompletado(u,id));
        return cierre.sesion();
    }
    @Transactional public Map<String,Object> extra(long u,long id,long exercise) { return repository.extra(u,id,exercise); }
    @Transactional public Map<String,Object> remove(long u,long id,long exercise,int number) { return repository.remove(u,id,exercise,number); }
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
        var ayer=date(zona).minusDays(1);
        var perfil=preferencias.buscar(usuario);
        var avisos=repository.avisosAyer(usuario,ayer,grupos);
        if(perfil==null || perfil.dias(ayer).containsKey(ayer.getDayOfWeek())) return avisos;
        return avisos.stream().filter(aviso->!"PROGRAMADO".equals(aviso.estado())).toList();
    }
    public PersonalizacionJornada.Contexto contextoAutomatico(
            com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen usuario, String zona) {
        ZoneId zone;
        try { zone = ZoneId.of(zona); }
        catch (DateTimeException e) { throw EntrenamientoRepository.invalid(); }
        return repository.contextoAutomatico(usuario.idUsuario(), perfiles.consultar(usuario), ZonedDateTime.now(zone));
    }
    public enum AlcanceProgreso { DIA, SEMANA, MES, HISTORICO, ULTIMO }

    public Map<String,Object> dashboard(long usuario, String zona, AlcanceProgreso alcance, LocalDate fecha, Long ejercicio, Long antes) {
        LocalDate hoy = date(zona);
        if (antes != null) {
            if (antes < 1 || alcance != AlcanceProgreso.HISTORICO || ejercicio != null) throw EntrenamientoRepository.invalid();
            return Map.of("historial", repository.historialProgreso(usuario, antes));
        }
        LocalDate seleccionada = fecha == null ? hoy : fecha;
        if (seleccionada.isAfter(hoy) || seleccionada.getYear() < 1 || (ejercicio != null && ejercicio < 1))
            throw EntrenamientoRepository.invalid();
        if (alcance == AlcanceProgreso.ULTIMO) seleccionada = repository.ultimoDiaCompletado(usuario, hoy);
        var lunes = seleccionada.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var mes = seleccionada.withDayOfMonth(1);
        var inicio = switch (alcance) {
            case SEMANA -> lunes;
            case MES -> mes;
            case HISTORICO -> LocalDate.of(1, 1, 1);
            default -> seleccionada;
        };
        var fin = switch (alcance) {
            case SEMANA -> lunes.plusDays(6);
            case MES -> mes.plusMonths(1).minusDays(1);
            case HISTORICO -> hoy;
            default -> seleccionada;
        };
        if (fin.isAfter(hoy)) fin = hoy;
        var rango = new ComparacionProgreso.Periodo(inicio, fin);
        ComparacionProgreso.Ventana comparacion = ejercicio != null ? null : switch (alcance) {
            case SEMANA -> new ComparacionProgreso.Ventana("semana", new ComparacionProgreso.Periodo(inicio.minusWeeks(1), fin.minusWeeks(1)), rango);
            case MES -> ComparacionProgreso.meses(seleccionada, hoy);
            case HISTORICO -> ComparacionProgreso.meses(fecha == null ? repository.ultimoDiaCompletado(usuario, hoy) : seleccionada, hoy);
            default -> null;
        };
        return repository.dashboard(usuario, zona, hoy, alcance, rango, comparacion, ejercicio);
    }

    public Map<String,Object> progress(long u,String zone) { return repository.progress(u,date(zone)); }
}
