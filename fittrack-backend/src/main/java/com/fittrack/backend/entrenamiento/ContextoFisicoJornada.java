package com.fittrack.backend.entrenamiento;

import java.math.BigDecimal;
import java.time.Period;
import java.util.*;
import com.fittrack.backend.perfiles.PerfilResponse;
import static com.fittrack.backend.entrenamiento.PersonalizacionJornada.*;

/** Validates the physical context before selection; no age/sex strength estimates or anthropometric cutoffs. */
final class ContextoFisicoJornada {
    static final String VERSION="contexto-fisico-v1";
    private static final List<String> NIVELES = List.of("PRINCIPIANTE", "INTERMEDIO", "AVANZADO");

    static String nivelAplicado(String registrado, String confirmado) {
        int perfil = registrado == null ? -1 : NIVELES.indexOf(registrado);
        return NIVELES.get(Math.max(0, Math.min(perfil, NIVELES.indexOf(confirmado))));
    }

    record Evaluacion(Contexto contexto, Map<String,Object> atributos, Map<String,Object> declaraciones, String nivel) {
        Map<String,Object> respuesta(DosificacionJornada.Resultado dosis) {
            var evaluados=new LinkedHashMap<String,Object>();
            atributos.forEach((nombre,valor)->{
                @SuppressWarnings("unchecked") var atributo=new LinkedHashMap<>((Map<String,Object>)valor);
                var afectados=new ArrayList<Long>();
                if(nombre.equals("peso") && dosis!=null)dosis.detalle().forEach((id,d)->{
                    if(Set.of("PESO_ACTUAL_DISTINTO","PESO_ACTUAL_NO_VERIFICABLE").contains(d.historial().estado()))afectados.add(id);
                });
                if (nombre.equals("estatura")) {
                    if (declaraciones.get("ajusteEstaturaExcluido") instanceof Collection<?> ids)
                        ids.forEach(id->afectados.add(((Number)id).longValue()));
                    if (declaraciones.get("ajusteEstaturaEvaluado") instanceof Collection<?> ids && !ids.isEmpty()) {
                        atributo.put("ejerciciosEvaluados",ids);
                        atributo.put("regla",afectados.isEmpty()?"RANGO_DOCUMENTADO_COMPATIBLE":"ESTATURA_FUERA_RANGO_DOCUMENTADO");
                    }
                }
                atributo.put("decisionEvaluada",switch(nombre) {
                    case "peso" -> "COMPARABILIDAD_CORPORAL";
                    case "estatura" -> "AJUSTE_ERGONOMICO";
                    default -> "INFERENCIA_DE_CAPACIDAD";
                });
                atributo.put("decisionModificada",!afectados.isEmpty());atributo.put("ejerciciosAfectados",afectados);
                if(nombre.equals("peso") && !afectados.isEmpty())atributo.put("regla",pesoVerificable(contexto)?"PESO_CORPORAL_DISTINTO":"PESO_ACTUAL_NO_VERIFICABLE");
                if (nombre.equals("peso") && declaraciones.get("ajustePesoExcluido") instanceof Collection<?> ids && !ids.isEmpty()) {
                    ids.forEach(id->afectados.add(((Number)id).longValue()));
                    atributo.put("regla","PESO_SUPERA_LIMITE_EQUIPO");
                    atributo.put("decisionEvaluada","COMPATIBILIDAD_EQUIPO_Y_AUTOCARGA");
                    atributo.put("decisionModificada",true);
                }
                if(nombre.equals("peso") && afectados.isEmpty() && dosis!=null
                        && dosis.detalle().values().stream().anyMatch(d->d.motivos().contains("PESO_CORPORAL_COMPATIBLE")))
                    atributo.put("regla","PESO_CORPORAL_COMPATIBLE");
                evaluados.put(nombre,atributo);
            });
            var reglas=new LinkedHashSet<String>();
            if(dosis!=null)dosis.detalle().values().forEach(d->reglas.addAll(d.motivos()));
            var resultado=new LinkedHashMap<String,Object>();
            resultado.put("version",VERSION);resultado.put("fase","ANTES_SELECCION_Y_DOSIFICACION");resultado.put("atributos",evaluados);
            resultado.put("experienciaRegistrada",Objects.toString(contexto.perfil().nivelExperiencia(),"DESCONOCIDA"));
            resultado.put("nivelConfirmado",nivel);
            resultado.put("nivelAplicado",nivelAplicado(contexto.perfil().nivelExperiencia(),nivel));
            resultado.put("declaraciones",declaraciones.getOrDefault("declaraciones",List.of()));
            resultado.put("exclusiones",declaraciones.getOrDefault("motivosExclusion",Map.of()));
            resultado.put("equipoLimitado",contexto.limitarEquipo());resultado.put("seriesHistoricasConsultadas",contexto.cargas().size());
            resultado.put("exposicionesConsultadas",contexto.exposiciones().stream().filter(e->exposicionValida(contexto,e)).count());
            resultado.put("reglasDosificacion",reglas);
            return resultado;
        }
        Map<String,Object> traza(DosificacionJornada.Resultado dosis) {
            var resultado=respuesta(dosis);var anonimos=new LinkedHashMap<String,Object>();
            @SuppressWarnings("unchecked") var fisicos=(Map<String,Object>)resultado.get("atributos");
            fisicos.forEach((k,v)->{ @SuppressWarnings("unchecked") var copia=new LinkedHashMap<>((Map<String,Object>)v);copia.remove("valor");anonimos.put(k,copia); });
            resultado.put("atributos",anonimos);return resultado; // Values remain in the authenticated response, not duplicated in the request audit.
        }
    }
    static Evaluacion evaluar(Contexto original,Map<String,Object> declaraciones,String nivel) {
        var p=original.perfil();var hoy=original.ahora().toLocalDate();
        boolean nacimiento=nacimientoValido(p.fechaNacimiento(),hoy);
        Integer edad=nacimiento?Period.between(p.fechaNacimiento(),hoy).getYears():null;
        boolean peso=numeroValido(p.pesoKg(),"1","500"),talla=numeroValido(p.estaturaCm(),"50","300");
        boolean genero=p.genero()!=null && Set.of("HOMBRE","MUJER","NO_BINARIO","OTRO","NO_ESPECIFICADO").contains(p.genero());
        String experiencia=Set.of("PRINCIPIANTE","INTERMEDIO","AVANZADO").contains(Objects.toString(p.nivelExperiencia(),""))?p.nivelExperiencia():null;
        var validado=new PerfilResponse(p.identidad(),p.nombre(),p.apellidos(),p.nombreUsuario(),nacimiento?p.fechaNacimiento():null,edad,
            talla?p.estaturaCm():null,peso?p.pesoKg():null,experiencia,p.disponibilidadSemanal(),p.objetivos(),genero?p.genero():null,p.perfilCompleto());
        var c=new Contexto(original.ahora(),validado,original.exposiciones(),original.plan(),original.cargas(),original.grupos(),
            original.descansoHoy(),original.inicioGradual(),original.limitarEquipo(),original.fechaPeso());
        var atributos=new LinkedHashMap<String,Object>();
        atributos.put("edad",atributo(edad,p.fechaNacimiento()==null?"AUSENTE":nacimiento?"VALIDO":"INVALIDO","EXPERIENCIA_CAPACIDAD_NO_EDAD"));
        var masa=atributo(peso?p.pesoKg():null,p.pesoKg()==null?"AUSENTE":!peso?"INVALIDO":original.fechaPeso()==null?"SIN_FECHA":
            original.fechaPeso().toInstant().isAfter(original.ahora().toInstant())?"FECHA_FUTURA":pesoVerificable(c)?"VALIDO":"ANTIGUO","PESO_SOLO_COMPARABILIDAD");
        if(original.fechaPeso()!=null)masa.put("fecha",original.fechaPeso().toString());atributos.put("peso",masa);
        atributos.put("estatura",atributo(talla?p.estaturaCm():null,p.estaturaCm()==null?"AUSENTE":talla?"VALIDO":"INVALIDO","SIN_DIMENSIONES_EQUIPO_USAR_AJUSTE_DECLARADO"));
        atributos.put("genero",atributo(genero?p.genero():null,p.genero()==null || "NO_ESPECIFICADO".equals(p.genero())?"AUSENTE":genero?"VALIDO":"INVALIDO","GENERO_NO_DETERMINA_CAPACIDAD"));
        return new Evaluacion(c,atributos,declaraciones,nivel);
    }
    private static Map<String,Object> atributo(Object valor,String estado,String regla) {
        var r=new LinkedHashMap<String,Object>();if(valor!=null)r.put("valor",valor);r.put("estado",estado);r.put("regla",regla);return r;
    }
    private static boolean numeroValido(BigDecimal n,String min,String max){return n!=null && n.compareTo(new BigDecimal(min))>=0 && n.compareTo(new BigDecimal(max))<=0;}
    private static boolean nacimientoValido(java.time.LocalDate fecha,java.time.LocalDate hoy) {
        return fecha!=null && !fecha.isAfter(hoy) && !fecha.isBefore(hoy.minusYears(120));
    }
    static void exigirPerfil(Contexto contexto) {
        exigirPerfil(faltantesPerfil(contexto.perfil(),contexto.ahora().toLocalDate()));
    }
    static List<String> faltantesPerfil(PerfilResponse datos,java.time.LocalDate hoy) {
        var faltantes = new ArrayList<String>();
        if (!nacimientoValido(datos.fechaNacimiento(),hoy)) faltantes.add("fechaNacimiento");
        if (!numeroValido(datos.pesoKg(),"1","500")) faltantes.add("pesoKg");
        if (!numeroValido(datos.estaturaCm(),"50","300")) faltantes.add("estaturaCm");
        if (!List.of("HOMBRE","MUJER","NO_BINARIO","OTRO").contains(Objects.toString(datos.genero(),""))) faltantes.add("genero");
        if (!List.of("PRINCIPIANTE","INTERMEDIO","AVANZADO").contains(Objects.toString(datos.nivelExperiencia(),""))) faltantes.add("nivelExperiencia");
        return List.copyOf(faltantes);
    }
    static void exigirPerfil(List<String> faltantes) {
        if (!faltantes.isEmpty()) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.PRECONDITION_REQUIRED,String.join(",",faltantes));
    }
    static boolean pesoVerificable(Contexto c) {
        return numeroValido(c.perfil().pesoKg(),"1","500") && c.fechaPeso()!=null
            && !c.fechaPeso().toInstant().isAfter(c.ahora().toInstant()) && !c.fechaPeso().toInstant().isBefore(c.ahora().minusDays(42).toInstant());
    }
    private ContextoFisicoJornada() {}
}
