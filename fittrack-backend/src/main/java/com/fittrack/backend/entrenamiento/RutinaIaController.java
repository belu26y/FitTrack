package com.fittrack.backend.entrenamiento;

import com.fittrack.backend.CantidadJson;
import com.fittrack.backend.perfiles.PerfilEntrenamientoController;
import com.fittrack.backend.perfiles.PerfilEntrenamientoController.Configuracion;
import com.fittrack.backend.perfiles.PerfilEntrenamientoController.Lugar;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import com.fittrack.backend.ml.*;
import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import static com.fittrack.backend.entrenamiento.EntrenamientoDto.*;

@RestController
@RequestMapping("/api/v1/rutinas/propuestas-ia")
public class RutinaIaController {
    private final EntrenamientoService training;
    private final MlClient ml;
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final PerfilEntrenamientoController preferenciasPerfil;

    public RutinaIaController(EntrenamientoService training, MlClient ml, JdbcTemplate db, ObjectMapper json, PerfilEntrenamientoController preferenciasPerfil) {
        this.training = training;
        this.ml = ml;
        this.db = db;
        this.json = json;
        this.preferenciasPerfil = preferenciasPerfil;
    }

    public record Preferencias(@Positive long objetivo, @Positive long grupo, int minutos,
                               @NotNull @Size(max=30) List<@NotBlank String> equipos) {}

    public record Jornada(@NotEmpty @Size(max=10) List<@NotNull @Positive Long> objetivos,
                          @NotEmpty @Size(max=15) List<@NotNull @Positive Long> grupos,
                          @JsonDeserialize(using=CantidadJson.Entera.class) @Min(20) @Max(180) int minutos) {}

    @PostMapping("/jornada")
    public Map<String,Object> jornada(@AuthenticationPrincipal UsuarioResumen user,@Valid @RequestBody Jornada solicitud) {
        var perfil = training.contextoIa(user);
        ContextoFisicoJornada.exigirPerfil(perfil.faltantes());
        if (perfil.experiencia() == null)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"Completa el nivel de tu perfil.");
        return construirJornada(user, solicitud, perfil.experiencia(), null, null, null);
    }

    public enum Energia { CON_ENERGIA, NORMAL, MENOS_ENERGIA }

    public record JornadaAutomatica(@Positive long objetivo, @JsonDeserialize(using=CantidadJson.Entera.class) @Min(20) @Max(180) Integer minutos,
            @NotBlank @Pattern(regexp="PRINCIPIANTE|INTERMEDIO|AVANZADO") String nivel,
            @Size(max=15) List<@NotNull @Positive Long> grupos,
            @Size(max=100) List<@NotNull @Positive Long> sesionesReconocidas,
            @Size(max=9) List<@NotNull @Positive Long> objetivosAdicionales, Lugar lugar, Energia energia) {
        public JornadaAutomatica(long objetivo, int minutos, String nivel, List<Long> grupos,
                List<Long> sesionesReconocidas, List<Long> objetivosAdicionales) {
            this(objetivo,minutos,nivel,grupos,sesionesReconocidas,objetivosAdicionales,null,null);
        }
    }

    @GetMapping("/avisos-ayer")
    public List<EntrenamientoRepository.AvisoAyer> avisosAyer(@AuthenticationPrincipal UsuarioResumen user,
            @RequestParam String zona,@RequestParam List<Long> grupos) {
        if (grupos.size()>15 || grupos.stream().anyMatch(id->id<=0))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Grupos inválidos.");
        return training.avisosAyer(user.idUsuario(),zona,grupos);
    }

    @PostMapping("/jornada-automatica")
    public Map<String,Object> jornadaAutomatica(@AuthenticationPrincipal UsuarioResumen user,
            @Valid @RequestBody JornadaAutomatica solicitud, @RequestParam String zona) {
        var contexto = training.contextoAutomatico(user, zona);
        ContextoFisicoJornada.exigirPerfil(contexto);
        var grupos = solicitud.grupos()==null?List.<Long>of():solicitud.grupos();
        var reconocidas = solicitud.sesionesReconocidas()==null?List.<Long>of():solicitud.sesionesReconocidas();
        if (training.avisosAyer(user.idUsuario(),zona,grupos).stream()
                .anyMatch(aviso->aviso.sesion()!=null && !reconocidas.contains(aviso.sesion())))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Revisa tus entrenamientos pendientes de ayer.");
        var configuracion=preferenciasPerfil.buscar(user.idUsuario());
        Integer minutos=solicitud.minutos();
        Lugar lugar=solicitud.lugar();
        String nivel=solicitud.nivel();
        if(configuracion!=null) {
            var fecha=contexto.ahora().toLocalDate();
            var dias=configuracion.dias(fecha);
            var previo=contexto.perfil();
            var perfil=new com.fittrack.backend.perfiles.PerfilResponse(previo.identidad(),previo.nombre(),previo.apellidos(),
                previo.nombreUsuario(),previo.fechaNacimiento(),previo.edad(),previo.estaturaCm(),previo.pesoKg(),
                previo.nivelExperiencia(),dias.size(),previo.objetivos(),previo.genero(),previo.perfilCompleto());
            contexto=new PersonalizacionJornada.Contexto(contexto.ahora(),perfil,contexto.exposiciones(),contexto.plan(),
                contexto.cargas(),contexto.grupos(),!dias.containsKey(fecha.getDayOfWeek()),contexto.inicioGradual(),
                contexto.limitarEquipo(),contexto.fechaPeso());

            if(minutos==null) minutos=configuracion.dias(fecha).get(fecha.getDayOfWeek());
            if(lugar==null && configuracion.lugar()!=Lugar.AMBOS) lugar=configuracion.lugar();
            if(lugar==null || lugar==Lugar.AMBOS || (configuracion.lugar()!=Lugar.AMBOS && lugar!=configuracion.lugar()))
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"Confirma el lugar de esta rutina.");
            if(grupos.isEmpty() && !configuracion.prioridades().isEmpty()) {
                int limite=configuracion.organizacion()==PerfilEntrenamientoController.Organizacion.ESPECIFICO ? 1
                        : configuracion.organizacion()==PerfilEntrenamientoController.Organizacion.COMPLETO ? 3 : 2;
                grupos=configuracion.prioridades().stream().distinct().limit(limite).toList();
            }
            if(configuracion.constancia()==PerfilEntrenamientoController.Constancia.RETOMANDO
                    || configuracion.constancia()==PerfilEntrenamientoController.Constancia.COMENZANDO
                    || configuracion.antiguedad()==PerfilEntrenamientoController.Antiguedad.MENOS_6)
                nivel="PRINCIPIANTE";
        }
        if(minutos==null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"Confirma el tiempo de esta sesión.");
        if(solicitud.energia()==Energia.MENOS_ENERGIA) minutos=Math.min(minutos,30);
        var objetivos = new ArrayList<Long>();
        objetivos.add(solicitud.objetivo());
        if (configuracion==null && solicitud.objetivosAdicionales()!=null) objetivos.addAll(solicitud.objetivosAdicionales());
        return construirJornada(user, new Jornada(objetivos, grupos, minutos),
                nivel, contexto, configuracion, lugar);
    }

    private Map<String,Object> construirJornada(UsuarioResumen user, Jornada solicitud, String nivel,
            PersonalizacionJornada.Contexto contexto, Configuracion configuracion, Lugar lugar) {
        var objetivos = new LinkedHashSet<String>();
        for (Long id : solicitud.objetivos()) {
            var filas = db.queryForList("select nombre from objetivos where activo and id_objetivo=?",String.class,id);
            if (filas.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Objetivo no disponible.");
            String codigo = filas.getFirst();
            String directo = CatalogoRutinaIa.objetivo(codigo);
            if (directo.isEmpty() && !Set.of("PERDER_PESO","MEJORAR_CONDICION","MANTENER_ACTIVIDAD").contains(codigo))
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"Objetivo sin estrategia de rutina.");
            objetivos.add(directo.isEmpty() ? codigo : directo);
        }
        List<Map<String,Object>> catalogo = db.query("""
                select e.id_ejercicio,e.codigo_dataset,e.nombre,e.nivel_dificultad,
                coalesce(array_agg(case when g.codigo='CORE' then 'ABDOMINALES' else g.codigo end)
                    filter(where m.tipo_participacion='PRINCIPAL' and g.codigo is not null),array[]::varchar[]) principales,
                coalesce(array_agg(case when g.codigo='CORE' then 'ABDOMINALES' else g.codigo end)
                    filter(where m.tipo_participacion='SECUNDARIO' and g.codigo is not null),array[]::varchar[]) secundarios
                from ejercicios e join ejercicios_musculos m using(id_ejercicio)
                join grupos_musculares g using(id_grupo_muscular)
                where e.activo and e.es_catalogo_sistema and e.nivel_dificultad is not null
                AND (NOT ? OR (
                    EXISTS (SELECT 1 FROM ejercicios_equipamientos q WHERE q.id_ejercicio=e.id_ejercicio)
                    AND NOT EXISTS (
                        SELECT 1 FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento)
                        WHERE q.id_ejercicio=e.id_ejercicio AND eq.codigo IS DISTINCT FROM 'CORPORAL'
                        AND NOT EXISTS (SELECT 1 FROM preferencias_entrenamiento_web pref
                            WHERE pref.id_usuario=? AND q.id_equipamiento=ANY(pref.equipos))
                    )
                ))
                group by e.id_ejercicio order by e.id_ejercicio
                """, (r,i) -> {
            var fila = new LinkedHashMap<String,Object>();
            fila.put("id",r.getLong("id_ejercicio")); fila.put("codigo",r.getString("codigo_dataset"));
            fila.put("nombre",r.getString("nombre")); fila.put("dificultad",r.getString("nivel_dificultad"));
            fila.put("principales",r.getArray("principales").getArray()); fila.put("secundarios",r.getArray("secundarios").getArray());
            return fila;
        }, contexto != null && contexto.limitarEquipo() && configuracion==null, user.idUsuario());
        var configuracionAplicada=new LinkedHashMap<String,Object>();
        if(configuracion!=null) {
            var equipo=lugar==Lugar.CASA ? configuracion.casa() : configuracion.gimnasio();
            var ids=new LinkedHashSet<>(equipo.ids());
            if(equipo.otro()!=null && !equipo.otro().isBlank()) {
                String otro=sinAcentos(equipo.otro());
                db.queryForList("SELECT id_equipamiento,codigo,nombre FROM equipamientos WHERE activo").stream()
                    .filter(eq -> sinAcentos(eq.get("nombre").toString()).equals(otro)
                            || sinAcentos(eq.get("codigo").toString()).equals(otro)
                            || (otro.equals("maquina smith") && eq.get("codigo").equals("SMITH")))
                    .forEach(eq->ids.add(((Number)eq.get("id_equipamiento")).longValue()));
            }
            Long[] sinEquipo=ids.toArray(Long[]::new);
            var permitidos=new HashSet<>(db.queryForList("""
                SELECT e.id_ejercicio FROM ejercicios e
                WHERE EXISTS(SELECT 1 FROM ejercicios_equipamientos q WHERE q.id_ejercicio=e.id_ejercicio)
                AND NOT EXISTS(
                    SELECT 1 FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento)
                    WHERE q.id_ejercicio=e.id_ejercicio AND (NOT eq.activo OR
                         (eq.codigo <> 'CORPORAL' AND NOT (eq.id_equipamiento=ANY(?))))
                )
                """,Long.class,(Object)sinEquipo));
            catalogo=catalogo.stream().filter(e->permitidos.contains(e.get("id")))
                .filter(e->!configuracion.evitar().contains(e.get("id")) && !configuracion.desconocidos().contains(e.get("id"))).toList();
            if(configuracion.modalidad()==PerfilEntrenamientoController.Modalidad.LIBRES
                    || configuracion.modalidad()==PerfilEntrenamientoController.Modalidad.MAQUINAS) {
                var codigos=configuracion.modalidad()==PerfilEntrenamientoController.Modalidad.LIBRES
                    ? new String[]{"MANCUERNAS","BARRA","KETTLEBELL"} : new String[]{"MAQUINA","POLEA","SMITH"};
                var preferidos=new HashSet<>(db.queryForList("""
                    SELECT DISTINCT q.id_ejercicio FROM ejercicios_equipamientos q JOIN equipamientos e USING(id_equipamiento)
                    WHERE e.codigo=ANY(?)
                    """,Long.class,(Object)codigos));
                for(var ejercicio:catalogo) if(preferidos.contains(ejercicio.get("id"))) ejercicio.put("preferencia",1);
            }
            configuracionAplicada.put("lugar",lugar);
            configuracionAplicada.put("minutos",solicitud.minutos());
            configuracionAplicada.put("equipos",ids);
            configuracionAplicada.put("evitados",configuracion.evitar().size()+configuracion.desconocidos().size());
        }
        var catalogoPrevio = List.copyOf(catalogo);
        var equipoExcluido = contexto != null && contexto.limitarEquipo() ? db.queryForList("""
                SELECT e.id_ejercicio FROM ejercicios e
                WHERE e.activo AND e.es_catalogo_sistema AND e.nivel_dificultad IS NOT NULL
                AND (NOT EXISTS (SELECT 1 FROM ejercicios_equipamientos q WHERE q.id_ejercicio=e.id_ejercicio)
                  OR EXISTS (SELECT 1 FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento)
                    WHERE q.id_ejercicio=e.id_ejercicio AND eq.codigo IS DISTINCT FROM 'CORPORAL'
                    AND NOT EXISTS (SELECT 1 FROM preferencias_entrenamiento_web p
                      WHERE p.id_usuario=? AND q.id_equipamiento=ANY(p.equipos))))
                ORDER BY e.id_ejercicio
                """,Long.class,user.idUsuario()) : List.<Long>of();
        var evaluacion = contexto == null ? null : EvaluacionJornada.aplicar(db,user.idUsuario(),catalogo,contexto.ahora(),
                contexto.perfil().estaturaCm(),ContextoFisicoJornada.pesoVerificable(contexto)?contexto.perfil().pesoKg():null);
        if(evaluacion!=null)catalogo=evaluacion.candidatos();
        var fisica = contexto == null ? null : ContextoFisicoJornada.evaluar(contexto,evaluacion.traza(),nivel);
        if(fisica!=null)contexto=fisica.contexto();
        String nivelAplicado = contexto == null ? nivel : ContextoFisicoJornada.nivelAplicado(contexto.perfil().nivelExperiencia(), nivel);
        var seleccion = contexto == null ? null : PersonalizacionJornada.seleccionar(contexto, catalogo, nivelAplicado, solicitud.minutos(),solicitud.grupos());
        if(seleccion!=null) {
            var motivos=new ArrayList<>(seleccion.motivos());
            motivos.addAll(evaluacion.motivos());
            seleccion=new PersonalizacionJornada.Seleccion(seleccion.grupos(),seleccion.candidatos(),List.copyOf(motivos));
        }
        if (seleccion != null && seleccion.grupos().isEmpty())
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "No hay candidatos compatibles con el nivel, el equipo y tu evaluación. Revisa tus preferencias; no se omiten restricciones.");
        if (seleccion != null) catalogo = seleccion.candidatos();
        if(configuracion!=null) {
            for(var ejercicio:catalogo) {
                long idEjercicio=(Long)ejercicio.get("id");
                if(configuracion.favoritos().contains(idEjercicio)) ejercicio.put("preferencia",2);
                else if(configuracion.variedad()==PerfilEntrenamientoController.Variedad.HABITUALES
                        && contexto.cargas().stream().anyMatch(registro->registro.ejercicio()==idEjercicio))
                    ejercicio.put("preferencia",2);
            }
        }
        var idsGrupos = seleccion == null ? solicitud.grupos().stream().distinct().toList() : seleccion.grupos();
        var grupos = new ArrayList<String>();
        for (Long id : idsGrupos) {
            var filas = db.queryForList("select codigo from grupos_musculares where id_grupo_muscular=?",String.class,id);
            if (filas.isEmpty() || filas.getFirst() == null)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Grupo muscular no disponible.");
            grupos.add("CORE".equals(filas.getFirst()) ? "ABDOMINALES" : filas.getFirst());
        }
        var porId = new HashMap<Long,Map<String,Object>>();
        catalogo.forEach(e -> porId.put((Long)e.get("id"),e));
        var preferencias = Map.of("objetivos",objetivos,"grupos",grupos,"nivel",nivelAplicado,"minutos",solicitud.minutos());
        var input = new LinkedHashMap<String,Object>(preferencias);
        input.put("candidatos",catalogo);
        var traza = new LinkedHashMap<String,Object>(Map.of("solicitud",preferencias,
                "idsObjetivos",solicitud.objetivos(),"idsGrupos",idsGrupos));
        if (seleccion != null) traza.put("personalizacion", Map.of("version",PersonalizacionJornada.VERSION,
                "motivos",seleccion.motivos()));
        if(evaluacion!=null)traza.put("evaluacion",evaluacion.traza());
        if(!configuracionAplicada.isEmpty()) traza.put("preferenciasPerfil",configuracionAplicada);
        if(contexto!=null) {
            traza.put("contextoIndividual",TrazabilidadJornada.contexto(contexto));
            var candidatosFinales=new HashSet<Long>();
            catalogo.forEach(e->candidatosFinales.add((Long)e.get("id")));
            var evaluados=new HashSet<Long>();
            evaluacion.candidatos().forEach(e->evaluados.add((Long)e.get("id")));
            var exclusiones=new TreeMap<Long,String>();
            equipoExcluido.forEach(e->exclusiones.put(e,"EQUIPO_NO_DISPONIBLE"));
            catalogoPrevio.stream().filter(e->evaluados.contains((Long)e.get("id")))
                .filter(e->!candidatosFinales.contains((Long)e.get("id"))).forEach(e->exclusiones.put((Long)e.get("id"),
                    List.of("PRINCIPIANTE","INTERMEDIO","AVANZADO").indexOf(e.get("dificultad"))
                      > List.of("PRINCIPIANTE","INTERMEDIO","AVANZADO").indexOf(nivelAplicado)
                      ? "DIFICULTAD" : "GRUPOS_O_SOLAPAMIENTO"));
            traza.put("exclusionesSeleccion",exclusiones);
            traza.put("preferenciasEnviadas",catalogo.stream().filter(e->e.containsKey("preferencia"))
                .map(e->Map.of("ejercicio",e.get("id"),"preferencia",e.get("preferencia"))).toList());
        }
        Long id = db.queryForObject("""
                insert into solicitudes_rutina_ia(id_usuario,id_grupo_muscular_solicitado,datos_entrada,estado)
                values (?,?,cast(? as jsonb),'PROCESANDO') returning id_solicitud
                """,Long.class,user.idUsuario(),seleccion == null ? idsGrupos.getFirst() : null,
                json.writeValueAsString(traza));
        try {
            var salida = ml.generarJornada(input);
            if (salida == null || !salida.path("version").asString("").matches("[a-f0-9]{64}")
                    || !"random_forest_prioridad".equals(salida.path("modelo").asString())
                    || !salida.path("ejercicios").isArray()
                    || !salida.path("modeloAplicado").isBoolean()
                    || !"jornada-v1".equals(salida.path("reglas").asString()))
                throw new RestClientException("Contrato de jornada inválido");
            if (seleccion != null && (!salida.path("gruposSinCobertura").isArray()
                    || !salida.path("minutosEstimados").isIntegralNumber()
                    || !salida.path("cantidadSolicitada").isIntegralNumber()
                    || !salida.path("cantidadGenerada").isIntegralNumber()))
                throw new RestClientException("Metadatos de jornada inválidos");
            if (contexto != null && catalogo.stream().anyMatch(e -> e.containsKey("preferencia"))
                    && !"evaluacion-v1".equals(salida.path("reglasPreferencias").asString()))
                throw new RestClientException("El servicio ML no confirma el soporte de preferencias de evaluación.");
            var ejercicios = new ArrayList<Map<String,Object>>();
            var usados = new HashSet<Long>();
            int segundos = 300;
            int segundosAdaptados = 300;
            for (var e : salida.path("ejercicios")) {
                var seleccionado = porId.get(e.path("idEjercicio").asLong());
                long ejercicio = e.path("idEjercicio").asLong();
                int series=e.path("series").asInt(), min=e.path("repsMin").asInt(), max=e.path("repsMax").asInt(), descanso=e.path("descanso").asInt(-1);
                if (seleccionado == null || !usados.add(ejercicio) || series<1 || series>4 || min<1 || max<min || max>20
                        || descanso<0 || descanso>180 || java.util.stream.Stream.concat(
                                Arrays.stream((Object[])seleccionado.get("principales")),
                                Arrays.stream((Object[])seleccionado.get("secundarios"))).noneMatch(grupos::contains))
                    throw new RestClientException("Ejercicio de jornada inválido");
                segundos += series * max * 4 + (series - 1) * descanso + 90;
                int adaptadas = contexto == null ? series : PersonalizacionJornada.seriesOrientativas(contexto,series);
                segundosAdaptados += adaptadas * max * 4 + (adaptadas - 1) * descanso + 90;
                ejercicios.add(Map.of("idEjercicio",ejercicio,"nombre",seleccionado.get("nombre"),"series",adaptadas,
                        "repsMin",min,"repsMax",max,"descanso",descanso,"unidad","KG","notas",""));
            }
            int estimados = salida.path("minutosEstimados").asInt();
            int solicitados = salida.path("cantidadSolicitada").asInt();
            if (solicitados<1 || solicitados>10 || ejercicios.size()>solicitados
                    || ejercicios.size()!=salida.path("cantidadGenerada").asInt(-1)
                    || estimados>solicitud.minutos() || (!ejercicios.isEmpty() && estimados!=(segundos+59)/60))
                throw new RestClientException("Duración de jornada inválida");
            if (ejercicios.isEmpty()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"No hay ejercicios compatibles con el nivel y grupos.");
            DosificacionJornada.Resultado dosis = null;
            if(contexto!=null) {
                for(var ejercicio:ejercicios) {
                    long ejercicioId=((Number)ejercicio.get("idEjercicio")).longValue();
                    porId.get(ejercicioId).put("corporal",Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento) WHERE q.id_ejercicio=? AND eq.codigo='CORPORAL')",Boolean.class,ejercicioId)));
                }
                dosis=DosificacionJornada.aplicar(contexto,objetivos,nivel,solicitud.minutos(),ejercicios,porId,evaluacion.traza());
                ejercicios=new ArrayList<>(dosis.ejercicios());segundosAdaptados=dosis.segundos();
                if(ejercicios.isEmpty())throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"No hay una propuesta compatible con el tiempo disponible.");
                traza.put("evaluacionFisica",fisica.traza(dosis));
                traza.put("dosificacion",dosis.detalle());traza.put("versionDosificacion",DosificacionJornada.VERSION);
                traza.put("omitidosPorTiempo",dosis.omitidos());
            }
            var cargas = new LinkedHashMap<Long,TrazabilidadJornada.Referencia>();
            var revisionCargas = new LinkedHashMap<Long,TrazabilidadJornada.RevisionCarga>();
            var explicaciones = new LinkedHashMap<Long,List<String>>();
            if (seleccion != null) for (var ejercicio : ejercicios) {
                long ejercicioId = (Long) ejercicio.get("idEjercicio");
                var razonesSeleccion = new ArrayList<>(dosis.detalle().get(ejercicioId).seleccion());
                razonesSeleccion.remove("ORDEN_RANKING_HIBRIDO");
                for (var ranking : salida.path("trazaRanking")) {
                    if (ranking.path("idEjercicio").asLong() == ejercicioId && !ranking.path("votosModelo").isEmpty()) {
                        razonesSeleccion.add("PRIORIDAD_MODELO");
                        break;
                    }
                }
                var motivosDosis = dosis.detalle().get(ejercicioId).motivos();
                for (String motivo : List.of("DESEMPENO_COMPARABLE_SIN_SUBIR_KG",
                        "PUNTO_INICIAL_SIN_EVIDENCIA_SUFICIENTE", "EJERCICIO_NO_PROBADO", "EXPOSICION_RECIENTE",
                        "INICIO_GRADUAL")) {
                    if (motivosDosis.contains(motivo)) razonesSeleccion.add(motivo);
                }
                explicaciones.put(ejercicioId, List.copyOf(razonesSeleccion));
                boolean corporal=Boolean.TRUE.equals(db.queryForObject("""
                    SELECT EXISTS(SELECT 1 FROM ejercicios_equipamientos q JOIN equipamientos eq USING(id_equipamiento)
                        WHERE q.id_ejercicio=? AND eq.codigo='CORPORAL')
                    """,Boolean.class,ejercicioId));
                var revision = TrazabilidadJornada.carga(contexto,ejercicioId,(Integer)ejercicio.get("repsMax"),nivelAplicado,corporal);
                if(dosis.detalle().get(ejercicioId).historial().estado().equals("CONFIGURACION_ACTUAL_DISTINTA")) {
                    var razones=new ArrayList<>(revision.motivos());razones.add("CONFIGURACION_INCOMPATIBLE");
                    revision=new TrazabilidadJornada.RevisionCarga("ABSTENCION",List.copyOf(razones),revision.registrosEvaluados(),
                        revision.diasConRepeticiones(),revision.diasNecesarios(),null,revision.diasEjecucion());
                }
                revisionCargas.put(ejercicioId,revision);
                if(revision.referencia()!=null) cargas.put(ejercicioId,revision.referencia());
            }
            if(contexto!=null) {
                var atributos=new LinkedHashMap<String,Object>(TrazabilidadJornada.contexto(contexto));
                @SuppressWarnings("unchecked") var fisicos=new LinkedHashMap<String,Object>((Map<String,Object>)atributos.get("atributosFisicos"));
                @SuppressWarnings("unchecked") var peso=new LinkedHashMap<String,Object>((Map<String,Object>)fisicos.get("peso"));
                boolean cambioPeso=dosis.detalle().values().stream().anyMatch(d->d.historial().estado().equals("PESO_ACTUAL_DISTINTO"));
                boolean corporalConsultado=ejercicios.stream().anyMatch(e->Boolean.TRUE.equals(porId.get(((Number)e.get("idEjercicio")).longValue()).get("corporal")));
                boolean pesoFechado=ContextoFisicoJornada.pesoVerificable(contexto);
                peso.put("relevante",corporalConsultado && pesoFechado);
                peso.put("decisionEvaluada","COMPARABILIDAD_PARA_DOSIFICACION");
                peso.put("reglaEjecutada",corporalConsultado?"COMPARABILIDAD_CORPORAL_FECHADA":"SIN_EJERCICIO_CORPORAL");
                peso.put("decisionModificada",cambioPeso);
                fisicos.put("peso",peso);atributos.put("atributosFisicos",fisicos);
                traza.put("contextoIndividual",atributos);
                traza.put("presupuestoTiempo",Map.of("criterio","LIMITE_MAXIMO","disponibles",solicitud.minutos(),
                    "estimados",(segundosAdaptados+59)/60,"candidatosCompatibles",catalogo.size(),
                    "candidatosNoSeleccionados",Math.max(0,catalogo.size()-ejercicios.size()),
                    "limiteMotor",solicitados,"motivo","SELECCION_ACOTADA_Y_DOSIFICACION_INDIVIDUAL"));
                traza.put("revisionCargas",revisionCargas);
                traza.put("explicacionesEjercicios",explicaciones);
                traza.put("decisionMotor",Map.of("modeloAplicado",salida.path("modeloAplicado").asBoolean(),
                    "versionModelo",salida.path("version").asString(),"reglasFastApi",salida.path("reglas").asString(),
                    "responsabilidadRF","PRIORIDAD_EJERCICIOS_NUEVE_PREDICTORES",
                    "responsabilidadReglas","GRUPOS_RESTRICCIONES_COBERTURA_TIEMPO_SERIES_REFERENCIAS",
                    "seleccionados",ejercicios.stream().map(e->e.get("idEjercicio")).toList()));
                db.update("UPDATE solicitudes_rutina_ia SET datos_entrada=cast(? as jsonb) WHERE id_solicitud=?",
                    json.writeValueAsString(traza),id);
            }
            var rutina = Map.of("nombre","Rutina orientativa · "+String.join(" / ",grupos.stream().limit(4).toList()),"descripcion","",
                    "grupos",idsGrupos,"ejercicios",ejercicios);
            db.update("""
                    update solicitudes_rutina_ia set estado='GENERADA',modelo_ia=?,resultado_generado=cast(? as jsonb),
                    fecha_finalizacion=current_timestamp where id_solicitud=?
                    """,salida.path("modelo").asString(),json.writeValueAsString(seleccion == null ? Map.of("ml",salida,"rutina",rutina)
                            : Map.of("ml",salida,"rutina",rutina,"cargasOrientativas",cargas)),id);
            var respuesta = new LinkedHashMap<String,Object>(Map.of("id",id,"dias",List.of(rutina),"version",salida.path("version").asString(),
                    "cantidadSolicitada",solicitados,"cantidadGenerada",ejercicios.size(),"minutosEstimados",(segundosAdaptados+59)/60,
                    "modeloAplicado",salida.path("modeloAplicado").asBoolean(),"gruposSinCobertura",salida.path("gruposSinCobertura")));
            if (seleccion != null) {
                respuesta.put("evaluacionFisica",fisica.respuesta(dosis));
                var ajustesEstatura = new TreeMap<Long,Map<String,String>>();
                for (var ejercicio : ejercicios) {
                    long ejercicioId = ((Number)ejercicio.get("idEjercicio")).longValue();
                    var ajuste = evaluacion.ajustesEstatura().get(ejercicioId);
                    if (ajuste != null) ajustesEstatura.put(ejercicioId, ajuste);
                }
                respuesta.put("ajustesEstatura", ajustesEstatura);
                respuesta.put("presupuestoTiempo",traza.get("presupuestoTiempo"));
                respuesta.put("dosificacion",dosis.detalle());
                respuesta.put("explicacionesEjercicios",explicaciones);
                if(!configuracionAplicada.isEmpty()) respuesta.put("perfilAplicado",configuracionAplicada);
                respuesta.put("versionDosificacion",DosificacionJornada.VERSION);
                respuesta.put("omitidosPorTiempo",dosis.omitidos());
                var cubiertos=new HashSet<String>();
                for(var e:ejercicios)for(String campo:List.of("principales","secundarios"))
                    for(Object g:(Object[])porId.get(((Number)e.get("idEjercicio")).longValue()).get(campo))cubiertos.add(g.toString());
                respuesta.put("gruposSinCobertura",grupos.stream().filter(g->!cubiertos.contains(g)).toList());
                respuesta.put("motivos", seleccion.motivos());
                respuesta.put("reglasPersonalizacion", PersonalizacionJornada.VERSION);
                respuesta.put("cargasOrientativas", cargas);
                respuesta.put("revisionCargas", revisionCargas);
                respuesta.put("contextoIndividual", traza.get("contextoIndividual"));
            }
            return respuesta;
        } catch (RuntimeException error) {
            db.update("update solicitudes_rutina_ia set estado='ERROR',fecha_finalizacion=current_timestamp where id_solicitud=?",id);
            if (error instanceof ResourceAccessException)
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"FitTrack ML no está disponible.");
            if (error instanceof RestClientException)
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"FitTrack ML devolvió una respuesta inválida.");
            throw error;
        }
    }

    private static String sinAcentos(String valor) {
        return java.text.Normalizer.normalize(valor.strip().toLowerCase(Locale.ROOT),java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}","");
    }

    @PostMapping
    public Map<String,Object> generar(@AuthenticationPrincipal UsuarioResumen user,
                                      @Valid @RequestBody Preferencias preferencias) {
        var perfil = training.contextoIa(user);
        ContextoFisicoJornada.exigirPerfil(perfil.faltantes());
        var objetivo = perfil.objetivos().stream().filter(o -> o.idObjetivo() == preferencias.objetivo())
                .findFirst().map(o -> CatalogoRutinaIa.objetivo(o.nombre())).orElse("");
        if (objetivo.isEmpty() || perfil.experiencia() == null || perfil.disponibilidad() == null
                || perfil.disponibilidad() < 1 || !Set.of(30,45,60,90).contains(preferencias.minutos()))
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "Se requiere un objetivo compatible, nivel, disponibilidad y duración válida.");
        var grupos = db.queryForList("select codigo from grupos_musculares where id_grupo_muscular=?",
                String.class, preferencias.grupo());
        if (grupos.isEmpty() || grupos.getFirst() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Grupo muscular inválido.");
        var input = new MlRoutineRequest(objetivo, perfil.experiencia(), CatalogoRutinaIa.grupo(grupos.getFirst()),
                preferencias.minutos(), preferencias.equipos().stream().map(CatalogoRutinaIa::equipo).distinct().toList());
        var id = db.queryForObject("""
                insert into solicitudes_rutina_ia(id_usuario,id_grupo_muscular_solicitado,datos_entrada,estado)
                values (?,?,cast(? as jsonb),'PROCESANDO') returning id_solicitud
                """, Long.class,user.idUsuario(),preferencias.grupo(),
                json.writeValueAsString(Map.of("solicitud",input,"disponibilidad",perfil.disponibilidad())));
        try {
            var salida = ml.generarRutina(input);
            if (salida.modelo() == null || salida.modelo().isBlank() || salida.modelo().length() > 100
                    || salida.version() == null || !salida.version().matches("[a-f0-9]{64}")
                    || salida.cantidadGenerada() != salida.rutina().size()
                    || salida.rutina().size() > 6)
                throw new RestClientException("Contrato ML inválido");
            var ejercicios = new ArrayList<Map<String,Object>>();
            var usados = new HashSet<Long>();
            for (var ejercicio : salida.rutina()) {
                var catalogo = db.queryForList("""
                        select id_ejercicio as id, nombre from ejercicios
                        where codigo_dataset=? and es_catalogo_sistema and activo
                        """, ejercicio.idEjercicio());
                if (catalogo.isEmpty()) throw new RestClientException("Código ML fuera del catálogo activo");
                var item = catalogo.getFirst();
                var ejercicioId = ((Number)item.get("id")).longValue();
                if (!usados.add(ejercicioId) || !ejercicio.repeticiones().matches("[1-9][0-9]?-[1-9][0-9]?")
                        || ejercicio.series() < 1 || ejercicio.series() > 50)
                    throw new RestClientException("Ejercicio ML inválido");
                var reps = ejercicio.repeticiones().split("-");
                int min = Integer.parseInt(reps[0]), max = Integer.parseInt(reps[1]);
                if (max < min) throw new RestClientException("Rango ML inválido");
                ejercicios.add(Map.of("idEjercicio",ejercicioId,"nombre",item.get("nombre"),"series",ejercicio.series(),
                        "repsMin",min,"repsMax",max,"descanso",objetivo.equals("FUERZA") ? 180 : 90,
                        "unidad","KG","notas",""));
            }
            if (ejercicios.isEmpty()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "No hay ejercicios compatibles con esas preferencias.");
            var rutina = Map.of("nombre","Rutina orientativa · "+grupos.getFirst(),"descripcion","",
                    "grupos",List.of(preferencias.grupo()),"ejercicios",ejercicios);
            db.update("""
                    update solicitudes_rutina_ia set estado='GENERADA',modelo_ia=?,resultado_generado=cast(? as jsonb),
                    fecha_finalizacion=current_timestamp where id_solicitud=?
                    """, salida.modelo(),json.writeValueAsString(Map.of("ml",salida,"rutina",rutina)),id);
            return Map.of("id",id,"objetivo",objetivo,"dias",List.of(rutina),"version",salida.version(),
                    "cantidadSolicitada",salida.cantidadSolicitada(),"cantidadGenerada",salida.cantidadGenerada());
        } catch (RuntimeException error) {
            db.update("update solicitudes_rutina_ia set estado='ERROR',fecha_finalizacion=current_timestamp where id_solicitud=?",id);
            if (error instanceof ResourceAccessException)
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"FitTrack ML no respondió a tiempo o no está disponible.");
            if (error instanceof RestClientException)
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"FitTrack ML devolvió una respuesta inválida.");
            throw error;
        }
    }

    @PostMapping("/{id}/guardar")
    @Transactional
    public Map<String,Object> guardar(@AuthenticationPrincipal UsuarioResumen user,@PathVariable long id,
                                      @Valid @RequestBody Rutina rutina) {
        decidir(user.idUsuario(),id,"DESCARTADA");
        var exclusiones = json.readTree(db.queryForObject("""
                select coalesce(datos_entrada #> '{evaluacion,motivosExclusion}', '{}'::jsonb)::text
                from solicitudes_rutina_ia where id_solicitud=? and id_usuario=?
                """, String.class,id,user.idUsuario()));
        for (var ejercicio : rutina.ejercicios()) {
            for (var motivo : exclusiones.path(Long.toString(ejercicio.idEjercicio()))) {
                if (Set.of("ESTATURA_SUPERA_LIMITE_EQUIPO","PESO_SUPERA_LIMITE_EQUIPO").contains(motivo.asString()))
                    throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                            "El ejercicio supera un límite de la máquina. Elige otra variante.");
            }
        }
        var guardada = training.saveRoutine(user.idUsuario(),null,rutina);
        db.update("""
            update solicitudes_rutina_ia set decision_usuario='GUARDADA',id_rutina_guardada=?,
                rutina_aceptada=cast(? as jsonb) where id_solicitud=?
            """,guardada.get("id"),json.writeValueAsString(Map.of("ejercicios",rutina.ejercicios().stream()
                .map(e -> new DosisGuardada(e.idEjercicio(),e.series(),e.repsMin(),e.repsMax(),e.descanso())).toList())),id);
        return guardada;
    }

    private record DosisGuardada(long idEjercicio, int series, Integer repsMin, Integer repsMax, int descanso) {}

    @PostMapping("/{id}/descartar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void descartar(@AuthenticationPrincipal UsuarioResumen user,@PathVariable long id) {
        decidir(user.idUsuario(),id,"DESCARTADA");
    }

    private void decidir(long usuario,long id,String decision) {
        if (db.update("""
                update solicitudes_rutina_ia set decision_usuario=?,decision_en=current_timestamp where id_solicitud=? and id_usuario=?
                and estado='GENERADA' and decision_usuario is null
                """,decision,id,usuario) != 1)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Propuesta no disponible.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public org.springframework.http.ProblemDetail error(ResponseStatusException error) {
        return org.springframework.http.ProblemDetail.forStatusAndDetail(error.getStatusCode(),error.getReason());
    }
}
