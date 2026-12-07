package com.fittrack.backend.ejercicios;

import java.util.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import static com.fittrack.backend.ejercicios.EjercicioResponse.*;

@Repository
public class CatalogoRepository {
    private final NamedParameterJdbcTemplate jdbc;
    private static final String BUSQUEDA_NOMBRE =
            " AND (strpos(lower(e.nombre),lower(:texto))>0 OR strpos(lower(COALESCE(e.nombre_en,'')),lower(:texto))>0)";
    public CatalogoRepository(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record ResumenCatalogo(long id, String nombre, String nombreAlternativo, List<Opcion> principales) {}

    public List<ResumenCatalogo> catalogoAdmin(long usuario, String texto, boolean ingles, boolean archivados) {
        return resumen(usuario,texto,ingles,archivados,true);
    }

    public List<ResumenCatalogo> resumen(long usuario, String texto, boolean ingles, boolean archivados, boolean sistema) {
        return jdbc.query("""
            SELECT e.id_ejercicio, CASE WHEN :ingles THEN COALESCE(e.nombre_en,e.nombre) ELSE e.nombre END AS nombre,
                   CASE WHEN :ingles THEN e.nombre ELSE e.nombre_en END AS alternativo,
                   g.id_grupo_muscular,g.codigo,g.nombre AS musculo
            FROM ejercicios e
            LEFT JOIN (ejercicios_musculos m JOIN grupos_musculares g ON g.id_grupo_muscular=m.id_grupo_muscular
                       AND g.activo AND (g.es_catalogo_sistema OR g.id_creador_usuario=:usuario))
              ON m.id_ejercicio=e.id_ejercicio AND m.tipo_participacion='PRINCIPAL'
            WHERE e.activo = :activo AND e.es_catalogo_sistema=:sistema AND (:sistema OR e.id_creador_usuario=:usuario)
            """ + (texto.isEmpty() ? "" : BUSQUEDA_NOMBRE) + " ORDER BY e.id_ejercicio,g.id_grupo_muscular",
            Map.of("usuario", usuario, "texto", texto, "ingles", ingles, "activo", !archivados, "sistema", sistema), rows -> {
                Map<Long, ResumenCatalogo> ejercicios = new LinkedHashMap<>();
                while (rows.next()) {
                    long id = rows.getLong("id_ejercicio");
                    var ejercicio = ejercicios.get(id);
                    if (ejercicio == null) {
                        ejercicio = new ResumenCatalogo(id, rows.getString("nombre"), rows.getString("alternativo"), new ArrayList<>());
                        ejercicios.put(id, ejercicio);
                    }
                    long grupo = rows.getLong("id_grupo_muscular");
                    if (!rows.wasNull()) ejercicio.principales().add(new Opcion(grupo, rows.getString("codigo"), rows.getString("musculo")));
                }
                return List.copyOf(ejercicios.values());
            });
    }
    public Metadata metadata(long usuario) {
        var p = Map.of("usuario", usuario);
        return new Metadata(jdbc.query("SELECT id_grupo_muscular,codigo,nombre FROM grupos_musculares WHERE activo AND (es_catalogo_sistema OR id_creador_usuario=:usuario) ORDER BY nombre", p,
                (r,n) -> new Opcion(r.getLong(1),r.getString(2),r.getString(3))),
                jdbc.query("SELECT id_equipamiento,codigo,nombre FROM equipamientos WHERE activo ORDER BY nombre", p,
                (r,n) -> new Opcion(r.getLong(1),r.getString(2),r.getString(3))));
    }
    public Pagina listar(long usuario, String texto, Long grupo, Long equipo, String dificultad,
            String origen, int pagina, int tamano, Long id, boolean ingles) {
        return listar(usuario,texto,grupo,equipo,dificultad,origen,pagina,tamano,id,ingles,false);
    }
    Pagina listar(long usuario, String texto, Long grupo, Long equipo, String dificultad,
            String origen, int pagina, int tamano, Long id, boolean ingles, boolean detalleAdmin) {
        Map<String,Object> p = new HashMap<>(); p.put("usuario",usuario);
        String where = detalleAdmin ? " WHERE e.es_catalogo_sistema"
                : " WHERE e.activo AND (e.es_catalogo_sistema OR e.id_creador_usuario=:usuario)";
        if (id != null) { where += " AND e.id_ejercicio=:id"; p.put("id",id); }
        if (texto != null && !texto.isBlank()) {
            where += BUSQUEDA_NOMBRE; p.put("texto",texto.strip());
        }
        if (grupo != null) { where += " AND EXISTS (SELECT 1 FROM ejercicios_musculos m WHERE m.id_ejercicio=e.id_ejercicio AND m.id_grupo_muscular=:grupo)"; p.put("grupo",grupo); }
        if (equipo != null) { where += " AND EXISTS (SELECT 1 FROM ejercicios_equipamientos q WHERE q.id_ejercicio=e.id_ejercicio AND q.id_equipamiento=:equipo)"; p.put("equipo",equipo); }
        if (dificultad != null) { where += " AND e.nivel_dificultad=:dificultad"; p.put("dificultad",dificultad); }
        if ("SISTEMA".equals(origen)) where += " AND e.es_catalogo_sistema";
        if ("PERSONALIZADO".equals(origen)) where += " AND NOT e.es_catalogo_sistema";
        long total = jdbc.queryForObject("SELECT count(*) FROM ejercicios e"+where,p,Long.class);
        p.put("limite",tamano); p.put("offset",(long) pagina*tamano);
        String name = ingles ? "COALESCE(e.nombre_en,e.nombre)" : "e.nombre";
        String detail = id == null ? "NULL AS descripcion,NULL AS instrucciones" : ingles
                ? "COALESCE(e.descripcion_en,e.descripcion) AS descripcion,COALESCE(e.instrucciones_en,e.instrucciones) AS instrucciones" : "e.descripcion,e.instrucciones";
        var base = jdbc.queryForList("SELECT e.id_ejercicio,"+name+" AS nombre,"+detail+",e.nivel_dificultad,e.es_catalogo_sistema,e.icono FROM ejercicios e"+where+" ORDER BY lower("+name+"),e.id_ejercicio LIMIT :limite OFFSET :offset",p);
        if (base.isEmpty()) return new Pagina(List.of(),total,pagina,tamano);
        p.put("ids",base.stream().map(r -> r.get("id_ejercicio")).toList());
        Map<Long,List<Opcion>> main = new HashMap<>(), secondary = new HashMap<>(), equipment = new HashMap<>();
        Map<Long,String> customEquipment = new HashMap<>();
        Map<Long,List<Recurso>> media = new HashMap<>();
        jdbc.query("SELECT m.id_ejercicio,m.tipo_participacion,g.id_grupo_muscular,g.codigo,g.nombre FROM ejercicios_musculos m JOIN grupos_musculares g USING(id_grupo_muscular) WHERE m.id_ejercicio IN (:ids) AND g.activo AND (g.es_catalogo_sistema OR g.id_creador_usuario=:usuario) ORDER BY g.nombre",p,r -> {
            var target = "PRINCIPAL".equals(r.getString(2)) ? main : secondary;
            target.computeIfAbsent(r.getLong(1), k -> new ArrayList<>()).add(new Opcion(r.getLong(3),r.getString(4),r.getString(5)));
        });
        jdbc.query("SELECT q.id_ejercicio,e.id_equipamiento,e.codigo,e.nombre,q.nombre_personalizado FROM ejercicios_equipamientos q JOIN equipamientos e USING(id_equipamiento) WHERE q.id_ejercicio IN (:ids) AND e.activo ORDER BY e.nombre",p,r -> {
            equipment.computeIfAbsent(r.getLong(1),k -> new ArrayList<>()).add(new Opcion(r.getLong(2),r.getString(3),r.getString(4)));
            if ("OTRO".equals(r.getString(3)) && r.getString(5) != null) customEquipment.put(r.getLong(1),r.getString(5));
        });
        // Se conservan los recursos para priorizar siempre la imagen personalizada sobre referencias externas.
        jdbc.query("SELECT id_ejercicio,tipo,recurso_url,descripcion,orden FROM ejercicios_multimedia WHERE activo AND id_ejercicio IN (:ids) ORDER BY orden,id_multimedia",p,r -> {
            media.computeIfAbsent(r.getLong(1),k -> new ArrayList<>()).add(new Recurso(r.getString(2),r.getString(3),r.getString(4),r.getInt(5)));
        });
        var content = base.stream().map(r -> {
            long key = ((Number)r.get("id_ejercicio")).longValue(); boolean system = (boolean)r.get("es_catalogo_sistema");
            return new EjercicioResponse(key,(String)r.get("nombre"),(String)r.get("descripcion"),(String)r.get("instrucciones"),
                    (String)r.get("nivel_dificultad"),system ? "SISTEMA" : "PERSONALIZADO",!system,
                    main.getOrDefault(key,List.of()),secondary.getOrDefault(key,List.of()),equipment.getOrDefault(key,List.of()),media.getOrDefault(key,List.of()),
                    IconoEjercicio.resolver((String)r.get("icono"),main.getOrDefault(key,List.of()).stream().map(Opcion::codigo).toList(),equipment.getOrDefault(key,List.of()).stream().map(Opcion::codigo).toList()),(String)r.get("icono"),customEquipment.get(key));
        }).toList();
        return new Pagina(content,total,pagina,tamano);
    }
    void auditar(long usuario, long ejercicio, String accion) {
        jdbc.update("INSERT INTO auditoria_catalogo_general(id_administrador,id_ejercicio,accion) VALUES (:usuario,:ejercicio,:accion)",
                Map.of("usuario",usuario,"ejercicio",ejercicio,"accion",accion));
    }
    boolean recursoPropio(long user,Long exercise,String url) {
        return exercise!=null && jdbc.queryForObject("SELECT count(*) FROM ejercicios_multimedia m JOIN ejercicios e USING(id_ejercicio) WHERE e.id_ejercicio=:id AND e.id_creador_usuario=:usuario AND m.activo AND m.recurso_url=:url",Map.of("id",exercise,"usuario",user,"url",url),Integer.class)>0;
    }
    void relaciones(long id, EjercicioRequest r, Long otro, String nombreOtro) {
        var p = Map.of("id",id);
        jdbc.update("DELETE FROM ejercicios_musculos WHERE id_ejercicio=:id",p);
        jdbc.update("DELETE FROM ejercicios_equipamientos WHERE id_ejercicio=:id AND id_equipamiento NOT IN (:equipos)",Map.of("id",id,"equipos",r.equipamientos()));
        // Conservar recursos anteriores como inactivos permite referencias históricas futuras.
        jdbc.update("UPDATE ejercicios_multimedia SET activo=false WHERE id_ejercicio=:id",p);
        for (var group : r.principales()) musculo(id,group,"PRINCIPAL");
        for (var group : r.secundarios()) musculo(id,group,"SECUNDARIO");
        // Los clientes anteriores omiten el nombre. Mantenerlo si conservan la opción Otro.
        for (var equipment : r.equipamientos()) {
            var values = new org.springframework.jdbc.core.namedparam.MapSqlParameterSource()
                .addValue("id",id).addValue("equipo",equipment)
                .addValue("nombre",equipment.equals(otro) ? nombreOtro : null);
            jdbc.update("""
                INSERT INTO ejercicios_equipamientos(id_ejercicio,id_equipamiento,nombre_personalizado)
                VALUES (:id,:equipo,:nombre)
                ON CONFLICT (id_ejercicio,id_equipamiento) DO UPDATE
                SET nombre_personalizado=COALESCE(EXCLUDED.nombre_personalizado,ejercicios_equipamientos.nombre_personalizado)
                """,values);
        }
        int order = 0;
        for (var media : r.multimedia()) {
            Map<String,Object> values = new HashMap<>(); values.put("id",id); values.put("tipo",media.tipo().name());
            values.put("url",media.recursoUrl()); values.put("descripcion",media.descripcion()); values.put("orden",++order);
            jdbc.update("INSERT INTO ejercicios_multimedia(id_ejercicio,tipo,recurso_url,descripcion,orden) VALUES (:id,:tipo,:url,:descripcion,:orden)",values);
        }
    }
    private void musculo(long id,long grupo,String tipo) {
        jdbc.update("INSERT INTO ejercicios_musculos(id_ejercicio,id_grupo_muscular,tipo_participacion) VALUES (:id,:grupo,:tipo)",Map.of("id",id,"grupo",grupo,"tipo",tipo));
    }
}
