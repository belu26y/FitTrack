"""Importación demo transaccional. No escribe Excel ni cambia el esquema SQL."""
import argparse
from collections import Counter
from datetime import datetime, time, timezone, timedelta
from decimal import Decimal
from hashlib import sha256
import importlib.util
import json
import os
from pathlib import Path
import sys
import unicodedata
import psycopg
from psycopg.rows import dict_row
from psycopg import sql
from argon2 import PasswordHasher, Type

ROOT = Path(__file__).resolve().parent
TAG = "FITTRACK_DEMO_DATASET2_V1"
ORIGINAL_HASH = "db59d1130873ea2db71a6f2090075dddec05e36a6680b1336696e8288e528ca3"
EXTENSION = "DEMO_SINTETICO_20261218"
BACKFILL = "DEMO_SINTETICO_20261221"
EXTENDED_HASH = "6c519be74775f51170c61e1aca8d4f10307ad9e9f2e4b1adf95d8fb4b41dcaad"
ZONE = timezone(timedelta(hours=-4))
GOALS = {"HIPERTROFIA":"GANAR_MASA_MUSCULAR", "FUERZA":"AUMENTAR_FUERZA",
         "RESISTENCIA_MUSCULAR":"MEJORAR_CONDICION"}
STATES = {"COMPLETADA":"COMPLETADO", "CANCELADA":"CANCELADO"}
spec = importlib.util.spec_from_file_location("validar_historial_demo", ROOT/"21_validar_dataset_historial.py")
validator = importlib.util.module_from_spec(spec)
spec.loader.exec_module(validator)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def password_hash(password):
    password = unicodedata.normalize("NFC", password)
    require(12 <= len(password) <= 128, "FITTRACK_DEMO_PASSWORD debe tener 12–128 caracteres")
    return PasswordHasher(time_cost=2, memory_cost=19456, parallelism=1,
                          hash_len=32, salt_len=16, type=Type.ID).hash(password)


def connection_options(env):
    url = env.get("FITTRACK_DB_URL", "").removeprefix("jdbc:")
    require(url.startswith(("postgresql://", "postgres://")) and env.get("FITTRACK_DB_USER")
            and env.get("FITTRACK_DB_PASSWORD"), "Defina FITTRACK_DB_URL, FITTRACK_DB_USER y FITTRACK_DB_PASSWORD")
    return dict(conninfo=url, user=env["FITTRACK_DB_USER"], password=env["FITTRACK_DB_PASSWORD"],
                connect_timeout=10, row_factory=dict_row)


def load_dataset():
    paths = sorted(validator.DATA.glob("*.xlsx")) + [ROOT/"dataset_fittrack_v1_final.xlsx"]
    hashes = {p:sha256(p.read_bytes()).hexdigest() for p in paths}
    audit = validator.Audit()
    audit.report = lambda *args: None  # No regenerar el reporte ni escribir en el paquete.
    require(audit.run()==0, "Dataset inválido: "+"; ".join(audit.errors[:10]))
    users=[]
    for user in audit.users:
        path=next(p for p in paths if p.name.startswith(user["id"]+"_"))
        sheets, epoch=audit.workbook(path,set(validator.SCHEMA)|{"PERFIL"})
        tables={name:audit.table(sheets,name,cols) for name,cols in validator.SCHEMA.items()}
        require(all(r['SUSTITUCION']=='NO' for r in tables['EJECUCIONES']),
                'Sustitución sin ID planificado fuente: no se puede reconstruir')
        profile=dict(user["profile"])
        profile["Fecha nacimiento"]=validator.as_date(profile["Fecha nacimiento"],epoch)
        email=profile["Correo demo"].lower()
        require(email.endswith("@fittrack-demo.test"), "Dominio demo inválido")
        users.append(dict(id=user["id"],email=email,profile=profile,tables=tables,first=user["first"]))
    require(all(sha256(p.read_bytes()).hexdigest()==h for p,h in hashes.items()), "El paquete cambió durante lectura")
    fingerprint=sha256("\n".join(f"{p.name}:{h}" for p,h in sorted(hashes.items())).encode()).hexdigest()
    return dict(users=users,audit=audit,hash=fingerprint,hashes=hashes)


def source_counts(data):
    counts=Counter(usuarios=len(data["users"]),perfiles=len(data["users"]),planes=0)
    for user in data["users"]:
        t=user["tables"]
        counts["objetivos"]+=len(user["profile"]["Objetivos"].split("|"))
        for sheet,label in (("MEDICIONES","mediciones"),("RUTINAS","rutinas"),
                            ("RUTINA_EJERCICIOS","rutina_ejercicios"),("SESIONES","sesiones"),("EJECUCIONES","ejercicios_sesion")):
            counts[label]+=len(t[sheet])
        counts["series"]+=sum(len(validator.series(r)) for r in t["EJECUCIONES"])
        counts["completadas"]+=sum(r["ESTADO"]=="COMPLETADA" for r in t["SESIONES"])
        counts["canceladas"]+=sum(r["ESTADO"]=="CANCELADA" for r in t["SESIONES"])
        counts["dropset_indicador"]+=sum(r["DROPSET"]=="SI" for r in t["EJECUCIONES"])
    counts["adicionales"]=data["audit"].stats["adicionales"]
    return dict(counts)


def references(conn,data):
    codes={r["ID_EJERCICIO"] for u in data["users"] for sheet in ("RUTINA_EJERCICIOS","EJECUCIONES") for r in u["tables"][sheet]}
    exercises={r["codigo_dataset"]:r["id_ejercicio"] for r in conn.execute(
        "SELECT id_ejercicio,codigo_dataset FROM ejercicios WHERE activo AND es_catalogo_sistema AND codigo_dataset=ANY(%s)",(sorted(codes),))}
    require(codes==exercises.keys(), "Faltan ejercicios activos de sistema por codigo_dataset")
    goals={r["nombre"]:r["id_objetivo"] for r in conn.execute("SELECT id_objetivo,nombre FROM objetivos WHERE activo")}
    require(set(GOALS.values())<=goals.keys(), "Faltan objetivos de referencia")
    roles=conn.execute("SELECT id_rol FROM roles WHERE nombre='USUARIO' AND activo").fetchall()
    require(len(roles)==1, "Rol USUARIO ausente o ambiguo")
    groups={r["codigo"]:r["id_grupo_muscular"] for r in conn.execute("SELECT codigo,id_grupo_muscular FROM grupos_musculares WHERE es_catalogo_sistema AND activo")}
    return exercises,goals,roles[0]["id_rol"],groups


def marker(user,routine,fingerprint):
    return f"{TAG}|{user['id']}|{routine['ID_RUTINA']}|{fingerprint}|ciclo={routine['ORDEN_EN_CICLO']}"


def existing_users(conn,data,check_source=True):
    result={}
    for user in data["users"]:
        rows=conn.execute("SELECT u.id_usuario,u.correo,p.nombre_usuario,r.nombre AS rol FROM usuarios u LEFT JOIN perfiles p USING(id_usuario) JOIN roles r USING(id_rol) WHERE lower(u.correo)=lower(%s)",(user["email"],)).fetchall()
        require(len(rows)<=1, f"Correo ambiguo: {user['id']}")
        if not rows:
            require(conn.execute('SELECT count(*) n FROM perfiles WHERE lower(nombre_usuario)=%s',
                                 ('demo_'+user['id'].lower(),)).fetchone()['n']==0,
                    f"Nombre técnico demo ocupado por otra cuenta: {user['id']}")
            continue
        row=rows[0]
        descriptions=conn.execute("SELECT descripcion FROM rutinas WHERE id_usuario=%s",(row["id_usuario"],)).fetchall()
        actual=[r["descripcion"] for r in descriptions if r["descripcion"] and r["descripcion"].startswith(TAG+"|")]
        # El texto y el ciclo pueden editarse. Identificar el origen por paquete, usuario y fila fuente.
        origins=[tuple(s.split("|",4)[:4]) for s in actual]
        expected={tuple(marker(user,r,fingerprint).split("|",4)[:4]) for r in user["tables"]["RUTINAS"] for fingerprint in (data["hash"], ORIGINAL_HASH, EXTENDED_HASH)}
        require(row["nombre_usuario"] is not None and row["rol"]=="USUARIO" and
                (row["nombre_usuario"]=="demo_"+user["id"].lower() or (check_source and bool(expected.intersection(origins)))),
                f"Conflicto de propiedad demo: {user['id']}")
        require(len(origins)==len({o[:3] for o in origins}),f"Marcador de rutina duplicado: {user['id']}")
        require(set(origins)<=expected if check_source else actual and all(s.startswith(TAG+"|"+user["id"]+"|") for s in actual),
                f"Paquete diferente, parcial o sin marcador: {user['id']}")
        result[user["id"]]=row["id_usuario"]
    return result


def insert(conn,table,values,key):
    query=sql.SQL("INSERT INTO {} ({}) VALUES ({}) RETURNING {}").format(sql.Identifier(table),
        sql.SQL(",").join(map(sql.Identifier,values)),sql.SQL(",").join(sql.Placeholder() for _ in values),sql.Identifier(key))
    return conn.execute(query,tuple(values.values())).fetchone()[key]


def import_user(conn,user,data,refs,secret):
    exercises,goals,role,groups=refs
    p,t=user["profile"],user["tables"]
    uid=insert(conn,"usuarios",dict(id_rol=role,correo=user["email"],contrasena_hash=password_hash(secret),estado="ACTIVO",correo_verificado=True),"id_usuario")
    insert(conn,"perfiles",dict(id_usuario=uid,nombre=p["Nombre"],apellidos=p["Apellido"],nombre_usuario="demo_"+user["id"].lower(),
        fecha_nacimiento=p["Fecha nacimiento"],estatura_cm=p["Estatura cm"],nivel_experiencia=p["Nivel"],disponibilidad_semanal=p["Disponibilidad"],
        genero={"FEMENINO":"MUJER","MASCULINO":"HOMBRE"}[p["Género de perfil"]],fecha_inicio_entrenamiento=user["first"],perfil_completo=True),"id_perfil")
    for priority,goal in enumerate(p["Objetivos"].split("|"),1):
        insert(conn,"usuarios_objetivos",dict(id_usuario=uid,id_objetivo=goals[GOALS[goal]],objetivo_personalizado=goal,prioridad=priority,fecha_inicio=user["first"]),"id_usuario_objetivo")
    for row in t["MEDICIONES"]:
        insert(conn,"mediciones_corporales",dict(id_usuario=uid,peso_kg=row["PESO_KG"],fecha_medicion=datetime.combine(validator.as_date(row["FECHA"]),time(),ZONE)),"id_medicion")
    routines,names,planned={},{},{}
    for row in t["RUTINAS"]:
        rid=insert(conn,"rutinas",dict(id_usuario=uid,nombre=row["NOMBRE_RUTINA"],descripcion=marker(user,row,data["hash"]),tipo_rutina="MANUAL",activa=row["ESTADO"]=="ACTIVA"),"id_rutina")
        routines[row["ID_RUTINA"]]=rid
        names[row["NOMBRE_RUTINA"]]=row["ID_RUTINA"]
        routine_groups=set()
        for e in t["RUTINA_EJERCICIOS"]:
            if e["ID_RUTINA"]!=row["ID_RUTINA"]:
                continue
            reid=insert(conn,"rutina_ejercicios",dict(id_rutina=rid,id_ejercicio=exercises[e["ID_EJERCICIO"]],orden_ejercicio=e["ORDEN"],
                series_programadas=e["SERIES_PLAN"],repeticiones_min=e["REPS_MIN"],repeticiones_max=e["REPS_MAX"],unidad_carga_preferida="KG",descanso_segundos=e["DESCANSO_SEG"]),"id_rutina_ejercicio")
            planned[(row["ID_RUTINA"],e["ID_EJERCICIO"])]=(reid,e)
            group=e["GRUPO_PRINCIPAL"]
            routine_groups.add(groups["CORE" if group=="ABDOMINALES" else group])
        for group in routine_groups:
            insert(conn,"rutinas_grupos_musculares",dict(id_rutina=rid,id_grupo_muscular=group),"id_rutina_grupo")
    insert_history(conn, user, data, exercises, uid, routines, names, planned)
    return uid


def insert_history(conn,user,data,exercises,uid,routines,names,planned):
    t=user["tables"]
    sessions={}
    for r in t["SESIONES"]:
        sessions[r["ID_SESION"]]=insert(conn,"sesiones_entrenamiento",dict(id_usuario=uid,id_rutina_origen=routines[names[r["RUTINA"]]],
            fecha_entrenamiento=validator.as_date(r["FECHA"]),duracion_segundos=r["DURACION_MIN"]*60 if r["DURACION_MIN"] is not None else None,
            estado=STATES[r["ESTADO"]],nombre_rutina_snapshot=r["RUTINA"],notas=f"{TAG}|{r['ID_SESION']}|{r['NOTA']}"),"id_sesion")
    source_sessions={r["ID_SESION"]:r for r in t["SESIONES"]}
    series_rows=[]
    extras={r["ejecucion"] for r in data["audit"].additionals if r["usuario"]==user["id"]}
    for r in t["EJECUCIONES"]:
        eid=exercises[r["ID_EJERCICIO"]]
        require(r["SUSTITUCION"]=="NO", "Sustitución sin ID planificado fuente: no se puede reconstruir")
        plan=planned.get((names[source_sessions[r["ID_SESION"]]["RUTINA"]],r["ID_EJERCICIO"]))
        additional=r["ID_SESION_EJERCICIO"] in extras
        require(additional or plan is not None, "Adicional no demostrado")
        slots=validator.series(r)
        count=plan[1]["SERIES_PLAN"] if plan else None
        xid=insert(conn,"sesion_ejercicios",dict(id_sesion=sessions[r["ID_SESION"]],id_rutina_ejercicio_origen=None if additional else plan[0],
            id_ejercicio_planificado=None if additional else eid,id_ejercicio_realizado=eid,orden_ejercicio=r["ORDEN"],es_sustitucion=False,
            nombre_planificado_snapshot=None if additional else r["NOMBRE_EJERCICIO"],nombre_realizado_snapshot=r["NOMBRE_EJERCICIO"],
            series_programadas=count,series_adicionales=max(0,len(slots)-(count or 0)),
            repeticiones_min=plan[1]["REPS_MIN"] if plan else None,repeticiones_max=plan[1]["REPS_MAX"] if plan else None,
            descanso_segundos=plan[1]["DESCANSO_SEG"] if plan else None,unidad_programada="KG",
            notas=f"{TAG}|{r['ID_SESION_EJERCICIO']}|DROPSET={r['DROPSET']}"),"id_sesion_ejercicio")
        for i,load,reps in slots:
            series_rows.append((xid,i,load,load,reps))
    with conn.cursor() as cursor:
        cursor.executemany("""
            INSERT INTO series_entrenamiento(id_sesion_ejercicio,numero_serie,carga,unidad_carga,carga_kg_normalizada,repeticiones)
            VALUES (%s,%s,%s,'KG',%s,%s)
            """,series_rows)


def verify_initial(conn,data,existing,refs):
    require(len(existing)==len(data["users"]), "No están importados los 10 demos")
    results=Counter()
    for user in data["users"]:
        uid=existing[user["id"]]
        counts={"usuarios":1}
        for table,label in (("perfiles","perfiles"),("usuarios_objetivos","objetivos"),("mediciones_corporales","mediciones"),("rutinas","rutinas"),("sesiones_entrenamiento","sesiones")):
            counts[label]=conn.execute(sql.SQL("SELECT count(*) n FROM {} WHERE id_usuario=%s").format(sql.Identifier(table)),(uid,)).fetchone()["n"]
        counts.update(conn.execute("SELECT count(*) FILTER(WHERE estado='COMPLETADO') completadas,count(*) FILTER(WHERE estado='CANCELADO') canceladas FROM sesiones_entrenamiento WHERE id_usuario=%s",(uid,)).fetchone())
        executions=conn.execute("SELECT e.* FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion) WHERE s.id_usuario=%s",(uid,)).fetchall()
        # Evitar nombres de columnas duplicados al recuperar la clave fuente.
        series=conn.execute("SELECT e.notas AS fuente,st.numero_serie,st.carga,st.repeticiones,st.carga_kg_normalizada FROM series_entrenamiento st JOIN sesion_ejercicios e USING(id_sesion_ejercicio) JOIN sesiones_entrenamiento s USING(id_sesion) WHERE s.id_usuario=%s",(uid,)).fetchall()
        counts.update(ejercicios_sesion=len(executions),series=len(series))
        counts['rutina_ejercicios']=conn.execute('SELECT count(*) n FROM rutina_ejercicios e JOIN rutinas r USING(id_rutina) WHERE r.id_usuario=%s',(uid,)).fetchone()['n']
        expected=source_counts(dict(users=[user],audit=data["audit"]))
        require(all(count==expected[k] for k,count in counts.items()), f"{user['id']}: conteos alterados: {counts}")
        p=user['profile']
        profile=conn.execute('SELECT p.*,u.estado,u.correo_verificado FROM perfiles p JOIN usuarios u USING(id_usuario) WHERE p.id_usuario=%s',(uid,)).fetchone()
        wanted=dict(nombre=p['Nombre'],apellidos=p['Apellido'],nombre_usuario='demo_'+user['id'].lower(),
                    fecha_nacimiento=p['Fecha nacimiento'],estatura_cm=Decimal(str(p['Estatura cm'])),
                    nivel_experiencia=p['Nivel'],disponibilidad_semanal=p['Disponibilidad'],perfil_completo=True,
                    genero={'FEMENINO':'MUJER','MASCULINO':'HOMBRE'}[p['Género de perfil']],estado='ACTIVO',correo_verificado=True)
        require(all(profile[k]==v for k,v in wanted.items()),f"{user['id']}: perfil/cuenta alterado")
        actual_goals=conn.execute('SELECT id_objetivo,objetivo_personalizado,prioridad FROM usuarios_objetivos WHERE id_usuario=%s AND activo ORDER BY prioridad',(uid,)).fetchall()
        require([(r['id_objetivo'],r['objetivo_personalizado'],r['prioridad']) for r in actual_goals]==
                [(refs[1][GOALS[g]],g,i) for i,g in enumerate(p['Objetivos'].split('|'),1)],f"{user['id']}: objetivos alterados")
        actual_routines=conn.execute('SELECT id_rutina,nombre,descripcion,activa FROM rutinas WHERE id_usuario=%s',(uid,)).fetchall()
        require({(r['nombre'],r['descripcion'],r['activa']) for r in actual_routines}==
                {(r['NOMBRE_RUTINA'],marker(user,r,data['hash']),r['ESTADO']=='ACTIVA') for r in user['tables']['RUTINAS']},f"{user['id']}: rutinas alteradas")
        routine_keys={r['id_rutina']:r['descripcion'].split('|')[2] for r in actual_routines}
        actual_plan=conn.execute('SELECT e.* FROM rutina_ejercicios e JOIN rutinas r USING(id_rutina) WHERE r.id_usuario=%s',(uid,)).fetchall()
        require(Counter((routine_keys[r['id_rutina']],r['id_ejercicio'],r['orden_ejercicio'],r['series_programadas'],r['repeticiones_min'],r['repeticiones_max'],r['descanso_segundos']) for r in actual_plan)==
                Counter((r['ID_RUTINA'],refs[0][r['ID_EJERCICIO']],r['ORDEN'],r['SERIES_PLAN'],r['REPS_MIN'],r['REPS_MAX'],r['DESCANSO_SEG']) for r in user['tables']['RUTINA_EJERCICIOS']),f"{user['id']}: ejercicios planificados alterados")
        src={(r["ID_SESION_EJERCICIO"],i):(Decimal(str(load)),reps) for r in user["tables"]["EJECUCIONES"] for i,load,reps in validator.series(r)}
        actual={(r["fuente"].split("|")[1],r["numero_serie"]):(r["carga"],r["repeticiones"]) for r in series}
        require(actual==src and all(r["carga"]==r["carga_kg_normalizada"] for r in series), f"{user['id']}: series alteradas")
        source_executions={r["ID_SESION_EJERCICIO"]:r for r in user["tables"]["EJECUCIONES"]}
        extras={a["ejecucion"] for a in data["audit"].additionals}
        for r in executions:
            sid=r["notas"].split("|")[1]; source=source_executions[sid]
            require(r["id_ejercicio_realizado"]==refs[0][source["ID_EJERCICIO"]] and r["orden_ejercicio"]==source["ORDEN"] and not r["es_sustitucion"], f"{sid}: ejercicio/orden/sustitución alterado")
            require((r["id_ejercicio_planificado"] is None)==(sid in extras) and (r["id_rutina_ejercicio_origen"] is None)==(sid in extras), f"{sid}: adicional alterado")
        canceled=conn.execute("SELECT count(*) n FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion) WHERE s.id_usuario=%s AND s.estado='CANCELADO'",(uid,)).fetchone()["n"]
        require(canceled==0, "Cancelada con ejecuciones")
        actual=conn.execute("SELECT (fecha_medicion AT TIME ZONE 'America/La_Paz')::date fecha,peso_kg FROM mediciones_corporales WHERE id_usuario=%s",(uid,)).fetchall()
        require(Counter((r["fecha"],r["peso_kg"]) for r in actual)==Counter((validator.as_date(r["FECHA"]),Decimal(str(r["PESO_KG"]))) for r in user["tables"]["MEDICIONES"]), f"{user['id']}: mediciones alteradas")
        sessions=conn.execute("SELECT fecha_entrenamiento,estado,duracion_segundos,nombre_rutina_snapshot,notas FROM sesiones_entrenamiento WHERE id_usuario=%s",(uid,)).fetchall()
        sources={r["ID_SESION"]:r for r in user["tables"]["SESIONES"]}
        for row in sessions:
            s=sources[row["notas"].split("|")[1]]
            require((row["fecha_entrenamiento"],row["estado"],row["duracion_segundos"],row["nombre_rutina_snapshot"])==
                    (validator.as_date(s["FECHA"]),STATES[s["ESTADO"]],s["DURACION_MIN"]*60,s["RUTINA"]), f"{user['id']}: sesión alterada")
        results.update(counts)
    return dict(results)


def verify_live(conn,data,existing):
    results=Counter()
    for user in data["users"]:
        uid=existing[user["id"]]
        counts=conn.execute("""
            SELECT (SELECT count(*) FROM rutinas WHERE id_usuario=%s) rutinas,
                   (SELECT count(*) FROM sesiones_entrenamiento WHERE id_usuario=%s) sesiones,
                   (SELECT count(*) FROM sesiones_entrenamiento s
                    LEFT JOIN rutinas r ON r.id_rutina=s.id_rutina_origen
                    WHERE s.id_usuario=%s AND s.id_rutina_origen IS NOT NULL
                    AND r.id_usuario IS DISTINCT FROM s.id_usuario) conflictos,
                   (SELECT count(*) FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion)
                    LEFT JOIN rutina_ejercicios re ON re.id_rutina_ejercicio=e.id_rutina_ejercicio_origen
                    LEFT JOIN rutinas r ON r.id_rutina=re.id_rutina
                    WHERE s.id_usuario=%s AND e.id_rutina_ejercicio_origen IS NOT NULL
                    AND r.id_usuario IS DISTINCT FROM s.id_usuario) conflictos_ejercicio
            """,(uid,uid,uid,uid)).fetchone()
        require(not (counts["conflictos"] or counts["conflictos_ejercicio"]),
                f"Integridad referencial de historial: {user['id']}")
        for table,key,query in (
            ("SESIONES","ID_SESION","SELECT notas FROM sesiones_entrenamiento WHERE id_usuario=%s"),
            ("EJECUCIONES","ID_SESION_EJERCICIO","SELECT e.notas FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion) WHERE s.id_usuario=%s"),
        ):
            expected={r[key] for r in user["tables"][table]}
            seen=set()
            for row in conn.execute(query,(uid,)):
                notes=row["notas"] or ""
                if notes.startswith(TAG+"|"):
                    source=notes.split("|",2)[1]
                    require(source in expected and source not in seen,
                            f"Marcador desconocido o duplicado: {user['id']}/{table}")
                    seen.add(source)
        results.update(usuarios=1,perfiles=1,rutinas=counts["rutinas"],sesiones=counts["sesiones"])
    return dict(results)


def remove(conn,data,existing):
    require(existing, "No hay demos reconocidos para eliminar")
    # Validar todas las identidades antes del primer DELETE; nunca buscar por dominio amplio.
    for user in data["users"]:
        if user["id"] not in existing:
            continue
        uid=existing[user["id"]]
        row=conn.execute("SELECT correo FROM usuarios WHERE id_usuario=%s FOR UPDATE",(uid,)).fetchone()
        require(row and row["correo"]==user["email"], "Identidad demo cambió")
        require(conn.execute("SELECT count(*) n FROM ejercicios WHERE id_creador_usuario=%s",(uid,)).fetchone()["n"]==0,
                "Demo creó ejercicios privados: revisar manualmente antes de eliminar")
        require(conn.execute('SELECT count(*) n FROM grupos_musculares WHERE id_creador_usuario=%s',(uid,)).fetchone()['n']==0,
                'Demo creó grupos privados: revisar manualmente antes de eliminar')
        foreign=conn.execute('SELECT count(*) n FROM sesiones_entrenamiento s WHERE s.id_usuario<>%s AND s.id_rutina_origen IN (SELECT id_rutina FROM rutinas WHERE id_usuario=%s)',(uid,uid)).fetchone()['n']
        foreign+=conn.execute('SELECT count(*) n FROM sesion_ejercicios e JOIN sesiones_entrenamiento s USING(id_sesion) WHERE s.id_usuario<>%s AND e.id_rutina_ejercicio_origen IN (SELECT re.id_rutina_ejercicio FROM rutina_ejercicios re JOIN rutinas r USING(id_rutina) WHERE r.id_usuario=%s)',(uid,uid)).fetchone()['n']
        require(foreign==0,'Hay referencias de otro usuario: eliminación cancelada')
    for uid in existing.values():
        conn.execute("DELETE FROM usuarios WHERE id_usuario=%s",(uid,))
    return dict(usuarios_eliminados=len(existing))


def extend_history(conn, data, existing, backfill=False):
    require(len(existing) == 10, "Deben existir las diez cuentas demo originales")
    conn.execute("SELECT pg_advisory_xact_lock(hashtext(%s))", (TAG,))
    exercises = references(conn, data)[0]
    verify_live(conn, data, existing)
    results = {}
    for user in data["users"]:
        uid = existing[user["id"]]
        conn.execute("SELECT id_usuario FROM usuarios WHERE id_usuario=%s FOR UPDATE", (uid,))
        rows = conn.execute("SELECT fecha_entrenamiento, notas FROM sesiones_entrenamiento WHERE id_usuario=%s", (uid,)).fetchall()
        source = user["tables"]
        extension = [r for r in source["SESIONES"] if r["NOTA"] == (BACKFILL if backfill else EXTENSION)]
        seen = {(r["notas"] or "").split("|")[1] for r in rows if (r["notas"] or "").startswith(TAG+"|")}
        missing = [r for r in extension if r["ID_SESION"] not in seen]
        occupied = {r["fecha_entrenamiento"] for r in rows}
        latest_original = max((r["fecha_entrenamiento"] for r in rows
                               if not (r["notas"] or "").endswith("|"+EXTENSION)), default=None)
        require(not missing or latest_original, f"Sin sesiones originales: {user['id']}")
        pending = [r for r in missing if (validator.as_date(r["FECHA"]) not in occupied if backfill
                                          else validator.as_date(r["FECHA"]) > latest_original)]
        require(all(validator.as_date(r["FECHA"]) not in occupied for r in pending),
                f"Fecha de ampliación ocupada: {user['id']}")
        skipped = len(missing)-len(pending)
        missing = pending
        added_ids = {r["ID_SESION"] for r in missing}
        if missing:
            routines = {r["descripcion"].split("|")[2]: r["id_rutina"] for r in conn.execute(
                "SELECT id_rutina, descripcion FROM rutinas WHERE id_usuario=%s AND descripcion LIKE %s",
                (uid, TAG+"|"+user["id"]+"|%"))}
            names = {r["NOMBRE_RUTINA"]: r["ID_RUTINA"] for r in source["RUTINAS"]}
            planned = {}
            for r in source["RUTINA_EJERCICIOS"]:
                eid = exercises[r["ID_EJERCICIO"]]
                found = conn.execute(
                    "SELECT id_rutina_ejercicio FROM rutina_ejercicios WHERE id_rutina=%s AND id_ejercicio=%s AND orden_ejercicio=%s",
                    (routines.get(r["ID_RUTINA"]), eid, r["ORDEN"])).fetchall()
                require(len(found) == 1, f"Rutina demo alterada: {user['id']}/{r['ID_RUTINA']}")
                planned[r["ID_RUTINA"], r["ID_EJERCICIO"]] = (found[0]["id_rutina_ejercicio"], r)
            subset = dict(user, tables={"SESIONES": missing, "EJECUCIONES": [
                r for r in source["EJECUCIONES"] if r["ID_SESION"] in added_ids]})
            insert_history(conn, subset, data, exercises, uid, routines, names, planned)
        results[user["id"]] = dict(anteriores=len(rows), agregadas=len(missing), actuales=len(rows)+len(missing), omitidas_por_historial=skipped)
    verify_live(conn, data, existing)
    return results


def seed_training_profiles(conn, data, existing):
    """Configura solo las diez cuentas sintéticas identificadas y preserva ajustes previos."""
    require(len(existing)==10, "Deben existir las diez cuentas demo originales")
    equipment={r["codigo"]:r["id_equipamiento"] for r in conn.execute("SELECT id_equipamiento,codigo FROM equipamientos WHERE activo")}
    muscle={r["codigo"]:r["id_grupo_muscular"] for r in conn.execute(
        "SELECT id_grupo_muscular,codigo FROM grupos_musculares WHERE activo AND es_catalogo_sistema")}
    names=("MONDAY","TUESDAY","WEDNESDAY","THURSDAY","FRIDAY","SATURDAY","SUNDAY")
    count=0
    for user in data["users"]:
        uid=user["id"]
        rows=user["tables"]["SESIONES"]
        dates=Counter(validator.as_date(r["FECHA"]).weekday() for r in rows if r["ESTADO"]=="COMPLETADA")
        chosen=dates.most_common(user["profile"]["Frecuencia objetivo"])
        number=int(uid[1:])
        habitual={names[day]:(30,45,60,90)[(number+index)%4] for index,(day,_) in enumerate(chosen)}
        muscles=Counter(r["GRUPO_PRINCIPAL"] for r in user["tables"]["EJECUCIONES"])
        priorities=[muscle[code] for group,_ in muscles.most_common(3)
                    if (code:="CORE" if group=="ABDOMINALES" else group) in muscle]
        flexible=number in {4,5,8}
        gym=[identity for code,identity in equipment.items() if code!="OTRO"]
        home=[equipment[code] for code in ("CORPORAL","MANCUERNAS","BANDAS","BANCO") if code in equipment]
        config=dict(antiguedad={"PRINCIPIANTE":"MENOS_6","INTERMEDIO":"DE_1_A_2","AVANZADO":"MAS_2"}[user["profile"]["Nivel"]],
                    constancia="INTERMITENTE" if number in {4,8} else "RETOMANDO" if number==5 else "CONSTANTE",
                    lugar="AMBOS" if number in {4,6,9} else "GIMNASIO",
                    habitual=habitual,flexible=flexible,
                    semanas={"2026-12-21":{} if number==5 else habitual} if flexible else {},
                    casa=dict(ids=home,otro=""),gimnasio=dict(ids=gym,otro="Máquina Smith" if number==1 else ""),
                    prioridades=priorities[:1] if number in {2,8} else [],
                    modalidad="LIBRES" if number in {1,2,6} else "SIN_PREFERENCIA",
                    variedad="VARIEDAD" if number in {4,9} else "EQUILIBRIO",
                    organizacion="ESPECIFICO" if number in {2,8} else "AUTOMATICA",
                    favoritos=[],evitar=[],desconocidos=[])
        count+=conn.execute("""
            INSERT INTO perfil_entrenamiento(id_usuario,configuracion) VALUES (%s,%s::jsonb)
            ON CONFLICT (id_usuario) DO NOTHING
            """,(existing[uid],json.dumps(config))).rowcount
    return count


def execute(conn,data,mode,secret=None):
    existing=existing_users(conn,data,check_source=mode!="remove")
    if mode in ("extend","backfill"):
        return extend_history(conn,data,existing,backfill=mode=="backfill")
    if mode=="remove":
        return remove(conn,data,existing)
    if existing:
        require(len(existing)==len(data["users"]), "Paquete parcialmente presente: abortar sin reemplazar")
        counts=verify_live(conn,data,existing)
        return dict(estado="YA_IMPORTADO",existentes=len(existing),insertados=0,conteos=counts,mapping_usuarios=existing)
    require(mode!="verify", "Paquete demo aún no importado")
    refs=references(conn,data)
    if mode=="dry-run":
        return dict(estado="APROBADO",existentes=0,conflictos=0,errores=0,insertaria=source_counts(data))
    require(mode=="apply" and secret, "Defina FITTRACK_DEMO_PASSWORD para --apply")
    conn.execute("SELECT pg_advisory_xact_lock(hashtext(%s))",(TAG,))
    require(not existing_users(conn,data), "Otra importación terminó; repetir para verificar")
    existing={u["id"]:import_user(conn,u,data,refs,secret) for u in data["users"]}
    return dict(estado="IMPORTADO",existentes=0,insertados=len(existing),conteos=verify_initial(conn,data,existing,refs),mapping_usuarios=existing)


def main(argv=None):
    parser=argparse.ArgumentParser(description=__doc__)
    modes=parser.add_mutually_exclusive_group(required=True)
    for mode in ("dry-run","apply","verify","remove","extend","backfill"):
        modes.add_argument("--"+mode,action="store_true")
    args=parser.parse_args(argv)
    mode=next(m for m in ("dry-run","apply","verify","remove","extend","backfill") if getattr(args,m.replace("-","_")))
    try:
        data=load_dataset()
        with psycopg.connect(**connection_options(os.environ)) as conn:
            if mode in ("dry-run","verify"):
                conn.execute("SET TRANSACTION READ ONLY")
            result=execute(conn,data,mode,os.environ.get("FITTRACK_DEMO_PASSWORD"))
        print(json.dumps(result,ensure_ascii=False,indent=2,default=str))
        print("ADVERTENCIA INFORMATIVA: Mateo conserva su semana de 2 completadas.")
        return 0
    except (ValueError,psycopg.Error) as error:
        detail=str(error) if isinstance(error,ValueError) else f"{type(error).__name__} SQLSTATE={error.sqlstate}"
        print("ERROR: "+detail,file=sys.stderr)
        print("Sin importación parcial: transacción revertida.",file=sys.stderr)
        return 1


if __name__=="__main__":
    sys.exit(main())
