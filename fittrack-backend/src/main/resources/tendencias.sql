with cuenta as (
    select u.id_usuario, p.disponibilidad_semanal as objetivo
    from usuarios u left join perfiles p using(id_usuario) where u.id_usuario=?
), historial as (
    select s.id_sesion,s.fecha_entrenamiento as fecha
    from sesiones_entrenamiento s join cuenta using(id_usuario) where s.estado='COMPLETADO'
), ventana as (
    select max(fecha) as fin,min(fecha) as inicio from historial
), tramos as (
    select h.id_sesion,h.fecha,x.id_ejercicio_realizado as ejercicio,t.id_serie,
        t.carga_kg_normalizada as kg,t.repeticiones as reps,t.duracion_segundos as segundos,
        max(t.carga_kg_normalizada) over(partition by h.id_sesion,x.id_ejercicio_realizado) as max_kg
    from historial h cross join ventana v
    join sesion_ejercicios x using(id_sesion)
    join serie_tramos t using(id_sesion_ejercicio)
    where h.fecha between v.fin-83 and v.fin
), sesiones as (
    select id_sesion,fecha,ejercicio,max(max_kg) filter(where max_kg>0) as carga,
        sum(kg*reps) filter(where kg>0 and reps>0) as volumen,
        max(reps) filter(where kg>0 and kg>=max_kg*0.95) as reps_carga,
        sum(reps) filter(where coalesce(kg,0)=0) as reps_corporal,
        sum(segundos) filter(where coalesce(kg,0)=0) as duracion,
        count(distinct id_serie) as series
    from tramos group by 1,2,3
), observaciones as (
    select ejercicio,fecha,metrica,valor
    from sesiones s cross join lateral (values
        ('CARGA',carga),('VOLUMEN',volumen),
        ('REPETICIONES',case when carga is null then reps_corporal else reps_carga end),
        ('DURACION',case when carga is null then duracion end),('SERIES',series)
    ) as medidas(metrica,valor) where valor>0
    union all
    select null,fecha,'VOLUMEN',sum(volumen) from sesiones where volumen is not null group by id_sesion,fecha
), puntos as (
    select ejercicio,metrica,fecha,avg(valor)::float8 as valor,count(*) as sesiones
    from observaciones group by 1,2,3
), ordenados as (
    select *,row_number() over w as posicion,count(*) over(partition by ejercicio,metrica) as total
    from puntos window w as (partition by ejercicio,metrica order by fecha)
), stats as (
    select ejercicio,metrica,min(fecha) as inicio,max(fecha) as fin,count(*) as n,sum(sesiones) as sesiones,
      percentile_cont(0.5) within group(order by valor) filter(where posicion<=ceil(total/3.0)) as inicial,
      percentile_cont(0.5) within group(order by valor) filter(where posicion>total-ceil(total/3.0)) as final,
      regr_slope(valor,fecha-date '2000-01-01') as pendiente,
      regr_r2(valor,fecha-date '2000-01-01') as r2
    from ordenados group by 1,2
), senales as (
    select *, (final-inicial)/nullif(inicial,0) as cambio from stats
), rendimiento as (
    select ejercicio,min(inicio) as inicio,max(fin) as fin,max(n) as n,max(sesiones) as sesiones,
      case
        when count(*) filter(where n>=4 and fin-inicio>=14 and metrica<>'SERIES')=0 then 'DATOS_INSUFICIENTES'
        when bool_or(cambio>=0.05 and metrica<>'SERIES' and n>=4 and fin-inicio>=14)
          and not bool_or(cambio<=-0.10 and metrica in ('CARGA','VOLUMEN','DURACION') and n>=4 and fin-inicio>=14)
          then 'PROGRESO'
        when bool_or(n>=8 and fin-inicio>=42 and metrica<>'SERIES')
          and bool_and(abs(cambio)<0.05 or n<4 or fin-inicio<14)
          then 'POSIBLE_ESTANCAMIENTO'
        else 'ESTABILIDAD'
      end as estado
    from senales where ejercicio is not null group by ejercicio
), ambitos as (
    select m.id_grupo_muscular as grupo,r.* from rendimiento r
    join ejercicios_musculos m on m.id_ejercicio=r.ejercicio and m.tipo_participacion='PRINCIPAL'
    union all select null,r.* from rendimiento r
), agregados as (
    select grupo,min(inicio) as inicio,max(fin) as fin,count(*) filter(where estado<>'DATOS_INSUFICIENTES') as n,
      case
        when count(*) filter(where estado<>'DATOS_INSUFICIENTES')<2 then 'DATOS_INSUFICIENTES'
        when count(*) filter(where estado='PROGRESO')*2>=count(*) filter(where estado<>'DATOS_INSUFICIENTES') then 'PROGRESO'
        when count(*) filter(where estado='POSIBLE_ESTANCAMIENTO')*2>count(*) filter(where estado<>'DATOS_INSUFICIENTES') then 'POSIBLE_ESTANCAMIENTO'
        else 'ESTABILIDAD'
      end as estado
    from ambitos group by grupo
), semanas as (
    select w::date as fecha,count(h.id_sesion) as n
    from ventana v cross join lateral generate_series(
        greatest(date_trunc('week',v.fin)-interval '8 weeks',date_trunc('week',v.inicio)+interval '1 week'),
        date_trunc('week',v.fin)-interval '1 week',interval '1 week') w
    left join historial h on h.fecha>=w and h.fecha<w+interval '1 week'
    where v.fin is not null
    group by 1
), adherencia as (
    select min(fecha) as inicio,max(fecha)+6 as fin,count(*) as n,sum(n) as sesiones,
      case when count(*)<4 or c.objetivo is null then 'DATOS_INSUFICIENTES'
           when count(*) filter(where n<ceil(c.objetivo*0.60))>=2 and max(n)-min(n)>=2 then 'ADHERENCIA_IRREGULAR'
           else 'ADHERENCIA_REGULAR' end as estado
    from semanas cross join cuenta c group by c.objetivo
), resultados as (
    select ejercicio,null::bigint as grupo,metrica,inicio,fin,n,sesiones,inicial,final,pendiente,r2,
      case when n<4 or fin-inicio<14 then 'DATOS_INSUFICIENTES'
           when cambio>=0.05 then 'PROGRESO'
           when ejercicio is not null and n>=8 and fin-inicio>=42 and abs(cambio)<0.05 then 'POSIBLE_ESTANCAMIENTO'
           else 'ESTABILIDAD' end as estado
    from senales
    union all
    select ejercicio,null,'RENDIMIENTO',inicio,fin,n,sesiones,null,null,null,null,estado from rendimiento
    union all
    select null,grupo,'RENDIMIENTO',inicio,fin,n,0,null,null,null,null,estado from agregados
    union all
    select null,null,'FRECUENCIA',inicio,fin,n,sesiones,null,null,null,null,estado from adherencia
)
