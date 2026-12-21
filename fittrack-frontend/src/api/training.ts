import type { Media } from './exercises'
import { i18n } from '../i18n'
import { useAuthStore } from '../stores/auth'
export const days = ['LUNES', 'MARTES', 'MIERCOLES', 'JUEVES', 'VIERNES', 'SABADO', 'DOMINGO'] as const
export type Day = typeof days[number]
export interface RoutineExercise { idEjercicio: number; nombre?: string; nombreEn?: string | null; series: number; repsMin: number | null; repsMax: number | null; descanso: number; unidad: 'KG' | 'LB'; notas: string }
export interface Routine { id?: number; musculos?: string; nombre: string; descripcion: string; grupos: number[]; codigosGrupos?: string[]; ejercicios: RoutineExercise[] }
export interface RoutineSummary { id: number; nombre: string; descripcion: string; cantidad: number; musculos: string; dias: string }
export interface PlanDay { dia: Day; idRutina: number | null; descanso: boolean }
export interface Plan { id?: number; nombre?: string; dias: PlanDay[]; diaBloqueado?: Day }
export interface Today { estado: 'SIN_PLAN' | 'DESCANSO' | 'RUTINA' | 'COMPLETADO'; fecha: string; dia: Day; rutina?: Routine; minutosEstimados?: number; completado?: { nombre: string; resumen: SessionSummary }; racha?: number }
export interface SegmentInput { repeticiones: number | null; carga: number | null; unidad: 'KG' | 'LB' | null; duracion: number | null; notas?: string }
export type LoadConvention = 'TOTAL' | 'POR_MANCUERNA' | 'POR_LADO' | 'CORPORAL'
export interface LoadContext {
  equipo: string
  identificacion: string | null
  configuracion: string
  convencion: LoadConvention | ''
  asistenciaKg: number | null
  pesoCorporalKg: number | null
}
export interface SetInput extends SegmentInput { rir?: number | null; segmentos?: SegmentInput[]; contextoCarga?: LoadContext | null }
export interface SetRecord extends SetInput { numero: number }
export interface SessionExercise { codigoMusculo?: string | null; codigoEquipo?: string | null; icono?: string; multimedia?: Media[]; seriesProgramadas?: number; seriesAdicionales?: number; id: number; realizado?: number; nombre: string; nombrePlanificado: string; sustitucion: boolean; series: number; repsMin: number | null; repsMax: number | null; descanso: number; unidad: 'KG' | 'LB'; registros: SetRecord[]; registrosAnteriores?: SetRecord[] }
export interface SessionSummary { ejercicios: number; series: number; seriesObjetivo: number; seriesFaltantes: number; seriesAdicionales: number; volumen: number; grupos: { codigo: string | null; nombre: string }[] }
export interface Session { fecha?: string; resumen?: SessionSummary; id?: number; nombre: string; estado: 'EN_PROGRESO' | 'PENDIENTE_COMPLETAR' | 'COMPLETADO' | 'CANCELADO'; inicio: string; fin: string | null; duracion: number | null; ejercicios: SessionExercise[] }
export interface History { id: number; fecha: string; nombre: string; estado: Session['estado']; duracion: number; volumen: number; ejercicios: number }
interface ProgressPeriod { inicio: string; fin: string; sesiones: number; dias: number; ejercicios: number; volumen: number | null }
export interface ProgressComparison {
  tipo: 'semanaCerrada' | 'semanaActual' | 'mesCerrado' | 'mesActual'
  anterior: ProgressPeriod
  reciente: ProgressPeriod
  ejercicios: { id: number; nombre: string; nombreEn?: string; estado: string; metrica?: 'CARGA' | 'REPETICIONES'; referencia?: number; antes?: number; despues?: number; diasAntes?: number; diasDespues?: number }[]
}
export interface Progress { comparaciones?: ProgressComparison[]; completados: number; segundos: number; volumen: number; semana: number; mes: number; historial: History[]; evolucion: { fecha: string; volumen: number }[]; frecuencia?: { fecha: string; sesiones: number }[]; distribucion?: { codigo: string; nombre: string; realizados: number }[]; ejercicios?: { id: number; nombre: string; nombreEn?: string }[] }
export type DashboardPeriod = 'DIA' | 'SEMANA' | 'MES' | 'HISTORICO'
export type DashboardSession = Pick<History, 'id' | 'fecha' | 'nombre' | 'duracion' | 'estado'>
export interface DashboardExercise { id: number; nombre: string; nombreEn?: string; codigosGrupos?: string | null; mejorCarga?: number | null; realizados?: number }
export type DashboardSignal = ProgressComparison['ejercicios'][number] & { sesion?: number; fecha?: string }
export interface ProgressDashboard {
  hoy: string
  inicio: string
  fin: string
  totales: { sesiones: number; dias: number; primera: string | null; segundos: number | null; ejercicios: number; ejerciciosRealizados?: number; series: number; repeticiones: number | null; volumen: number | null }
  musculos: { codigo: string; nombre: string; realizados: number; series?: number }[]
  sesiones?: DashboardSession[]
  ejerciciosDia?: { id: number; idEjercicio: number; sesion: number; nombre: string; nombreEn?: string; series: number; repeticiones: number | null; carga: number | null; asistencia: number | null }[]
  cambiosDia?: DashboardSignal[]
  actividad?: { fecha: string; sesiones: number; dias: number }[]
  frecuencia?: { fecha: string; sesiones: number }[]
  ejercicios?: DashboardExercise[]
  actividadMuscular?: { codigo: string; mes: string; ultima: string; sesiones: number; series: number; repeticiones: number | null }[]
  evolucionMuscular?: { codigo: string; fecha: string; realizados: number; carga?: number | null; volumen: number | null }[]
  comparacion?: Omit<ProgressComparison, 'tipo'>
  historial?: History[]
  pesoCorporal?: { fecha: string; peso: number }[]
}
export interface ProgressObservation { fecha: string; repeticiones: number | null; carga: number | null; volumen?: number | null; sesiones?: number; series?: number }
export type HistoricalMetric = 'CARGA' | 'REPETICIONES' | 'VOLUMEN' | 'DURACION'
export interface HistoricalPoint {
  fecha: string; series: number; repeticiones: number | null; carga: number | null; volumen: number | null; duracion: number | null
}
export interface HistoricalComparison {
  registros: number; inicial?: HistoricalPoint; actual?: HistoricalPoint
  medidas: { metrica: HistoricalMetric; estado: 'AUMENTO' | 'DISMINUCION' | 'ESTABLE' | 'UNICA' | 'NO_COMPARABLE';
    diferencia: number | null; porcentaje: number | null }[]
}
const api = <T>(path: string, method = 'GET', body?: unknown) => useAuthStore().authorized<T>(`/api/v1/${path}`, { method, ...(body === undefined ? {} : { body: JSON.stringify(body) }) })
const zone = () => `zona=${encodeURIComponent(Intl.DateTimeFormat().resolvedOptions().timeZone || 'America/La_Paz')}`
const dashboardPath = (period: DashboardPeriod, date: string) => `progreso/dashboard?${zone()}&periodo=${period}${date ? '&fecha=' + encodeURIComponent(date) : ''}`
export const getProgressDashboard = (period: DashboardPeriod, date: string) => api<ProgressDashboard>(dashboardPath(period, date))
export const getProgressObservations = (period: DashboardPeriod, date: string, exercise: number) =>
  api<{ evolucion: ProgressObservation[]; sesionesDetalle?: DashboardSession[]; comparacionHistorica?: HistoricalComparison }>(
    `${dashboardPath(period, date)}&ejercicio=${exercise}`)
export interface ConstancyDay { fecha: string; estado: string; rutina?: string | null; sesion?: number | null; gruposProgramados?: string | null }
export interface Constancy { hoy: string; desde: string; actual: number; mejor: number; dias: ConstancyDay[] }
export interface PersonalRecord {
  sesion: number; fecha: string; ejercicio: number; nombre: string; tipo: string;
  mismaCarga: number | null; valor: number; anterior: number | null; mejora: number | null;
  musculos: string | null; codigoMusculo: string | null; codigosGrupos?: string | null
}
export const getConstancy = (month: string) => api<Constancy>(`constancia?${zone()}${month ? '&mes=' + encodeURIComponent(month + '-01') : ''}`)
export const getPersonalRecords = () => api<PersonalRecord[]>('records-personales')
export const getOlderWorkouts = (before: number) =>
  api<{ historial: History[] }>(`${dashboardPath('HISTORICO', '')}&antes=${before}`)
export const getRoutines = () => api<RoutineSummary[]>('rutinas')
export const getRoutine = (id: string) => api<Routine>(`rutinas/${encodeURIComponent(id)}`)
export const saveRoutine = (r: Routine) => api<Routine>(`rutinas${r.id ? `/${r.id}` : ''}`, r.id ? 'PUT' : 'POST', r)
export const archiveRoutine = (id: number) => api<void>(`rutinas/${id}?${zone()}`, 'DELETE')
export const getPlan = () => api<Plan>(`plan-actual?${zone()}`)
export const savePlan = (p: Plan) => api<Plan>(`plan-actual?${zone()}`, 'PUT', p)
export const emptyDays = (): PlanDay[] => days.map(dia => ({ dia, idRutina: null, descanso: true }))
export const getToday = () => api<Today>(`entrenamiento-hoy?${zone()}`)
export const currentSession = () => api<Session>('sesiones/actual')
export const getSessionSummary = (id: string) => api<Session>(`sesiones/${encodeURIComponent(id)}/resumen`)
export const getSession = (id: string) => api<Session>(`sesiones/${encodeURIComponent(id)}`)
export const startSession = () => api<Session>(`sesiones?${zone()}&idioma=${i18n.global.locale.value}`, 'POST')
export const saveSet = (id: number, exercise: number, number: number, input: SetInput) => api<Session>(`sesiones/${id}/ejercicios/${exercise}/series/${number}`, 'PUT', input)
export const substitute = (id: number, exercise: number, idEjercicio: number) => api<Session>(`sesiones/${id}/ejercicios/${exercise}/sustitucion`, 'PUT', { idEjercicio })
export const closeSession = (id: number, estado: 'COMPLETADO' | 'CANCELADO' | 'PENDIENTE_COMPLETAR') => api<Session>(`sesiones/${id}/cierre`, 'PUT', { estado })
export const getProgress = () => api<Progress>(`progreso?${zone()}`)
export interface Trend { id: number; nombre: string | null; ejercicio?: number | null; codigoGrupo?: string | null; metrica: string; estado: string; inicio: string | number; fin: string | number; actualizacion: string; mensaje: string }
export const getTrends = (refresh = false) => api<Trend[]>(refresh ? `progreso/tendencias?${zone()}` : 'progreso/tendencias', refresh ? 'POST' : 'GET')
export function routineValid(r: Routine) {
  return !!r.nombre.trim() && r.nombre.trim().length <= 150 && (r.descripcion?.length ?? 0) <= 300 && r.grupos.length > 0 && r.ejercicios.length > 0 && r.ejercicios.length <= 40
    && r.ejercicios.every(e => Number.isInteger(e.series) && e.series > 0 && e.series <= 50 && Number.isInteger(e.descanso) && e.descanso >= 0 && e.descanso <= 3600
      && (e.repsMin === null || Number.isInteger(e.repsMin) && e.repsMin >= 1 && e.repsMin <= 50)
      && (e.repsMax === null || Number.isInteger(e.repsMax) && e.repsMax >= 1 && e.repsMax <= 50)
      && (e.repsMin === null || e.repsMax === null || e.repsMin <= e.repsMax))
}
function segmentValid(s: SegmentInput) {
  return (s.carga !== null && s.carga > 0 || s.repeticiones !== null && Number.isInteger(s.repeticiones) && s.repeticiones > 0 && s.repeticiones <= 50 || s.duracion !== null && Number.isInteger(s.duracion) && s.duracion > 0 && s.duracion <= 86400)
    && (s.repeticiones === null || Number.isInteger(s.repeticiones) && s.repeticiones > 0 && s.repeticiones <= 50)
    && (s.duracion === null || Number.isInteger(s.duracion) && s.duracion > 0 && s.duracion <= 86400)
    && (s.carga === null || Number.isFinite(s.carga) && s.carga >= 0 && s.carga <= 999999.99 && Math.abs(s.carga * 100 - Math.round(s.carga * 100)) < 0.000001)
}

export function exerciseName(e: RoutineExercise) { return i18n.global.locale.value === 'en' ? e.nombreEn || e.nombre : e.nombre }

export function setValid(s: SetInput) { return segmentValid(s) && (s.rir === undefined || s.rir === null || Number.isInteger(s.rir) && s.rir >= 0 && s.rir <= 10) && (s.segmentos?.length ?? 0) <= 63 && (s.segmentos ?? []).every(segmentValid) }
export const blankSegment = (): SegmentInput => ({ repeticiones: null, carga: null, unidad: 'KG', duracion: null })
export const addSet = (id: number, exercise: number) => api<Session>(`sesiones/${id}/ejercicios/${exercise}/series`, 'POST')
export const removeSet = (id: number, exercise: number, number: number) => api<Session>(`sesiones/${id}/ejercicios/${exercise}/series/${number}`, 'DELETE')
export const loadHistory = (exercise: number) => api<{ fecha: string; carga: number }[]>(`progreso/ejercicios/${exercise}/carga`)
export interface IaProposal { id: number; modeloAplicado: boolean; minutosEstimados: number; gruposSinCobertura: string[]; dias: Routine[]; version: string; cantidadSolicitada: number; cantidadGenerada: number }
export interface IaLoadReference { kg: number; diasComparables: number; fechaReferencia?: string; repeticionesMinimas?: number; convencion?: LoadConvention; equipo?: string; idEjercicio?: number; series?: number[] }
export interface IaDosage {
  orden: number; series: number; repsMin: number; repsMax: number; descanso: number; segundos: number
  motivos: string[]; seleccion: string[]; esfuerzo: string
  rir?: { estado: string; minimo: number | null; maximo: number | null; dias: number; respuestas: number; series: number[]; uso: string }
  historial: { estado: string; dias: number; registros: number[]; series: number; reps: number }
}
export interface PhysicalAttributeEvaluation {
  valor?: string | number; estado: string; regla: string; fecha?: string
  decisionModificada: boolean; decisionEvaluada: string; ejerciciosAfectados: number[]
}
export interface PhysicalEvaluation {
  version: string; fase: string; atributos: Record<string, PhysicalAttributeEvaluation>
  experienciaRegistrada: string; nivelConfirmado: string; nivelAplicado?: string; equipoLimitado: boolean
  declaraciones: Array<{ ejercicio: number; experiencia: string; estado: string; ajuste: string }>
  exclusiones: Record<number, string[]>; seriesHistoricasConsultadas: number; exposicionesConsultadas: number
  reglasDosificacion: string[]
}
export interface AutomaticIaProposal extends IaProposal {
  perfilAplicado?: { minutos: number; lugar: string; evitados: number }
  explicacionesEjercicios?: Record<number, string[]>
  evaluacionFisica?: PhysicalEvaluation
  ajustesEstatura?: Record<number, { es: string; en: string }>
  presupuestoTiempo?: { criterio: string; disponibles: number; estimados: number; candidatosCompatibles: number; candidatosNoSeleccionados: number; limiteMotor: number; motivo: string }
  dosificacion?: Record<number, IaDosage>
  versionDosificacion?: string
  omitidosPorTiempo?: number[]
  motivos: string[]
  reglasPersonalizacion: string
  cargasOrientativas: Record<number, IaLoadReference>
  revisionCargas?: Record<number, { estado: string; motivos: string[]; diasConRepeticiones: number; diasNecesarios: number; diasEjecucion?: number | null }>
  contextoIndividual?: { version: string; atributosFisicos: Record<string, { presente: boolean; uso: string }> }
}
export interface YesterdayNotice {
  estado: 'COMPLETADO' | 'PROGRAMADO' | 'INCOMPLETO'
  sesion: number | null
  grupos: number[]
}
export const getYesterdayNotices = (groups: number[]) =>
  api<YesterdayNotice[]>(`rutinas/propuestas-ia/avisos-ayer?${zone()}&grupos=${groups.join(',')}`)
export const generateIa = (input: { objetivo: number; minutos: number; nivel: string; lugar?: string; energia?: string; grupos?: number[]; sesionesReconocidas?: number[] }) =>
  api<AutomaticIaProposal>(`rutinas/propuestas-ia/jornada-automatica?${zone()}`, 'POST', input)
export const saveIa = (id: number, routine: Routine) => api<Routine>(`rutinas/propuestas-ia/${id}/guardar`, 'POST', routine)
export const discardIa = (id: number) => api<void>(`rutinas/propuestas-ia/${id}/descartar`, 'POST')

export function trainingRegion(codes: string[] = []): 'upper' | 'lower' | 'full' {
  const upper = codes.some(c => ['PECHO', 'ESPALDA', 'HOMBROS', 'BICEPS', 'TRICEPS', 'ANTEBRAZOS'].includes(c))
  const lower = codes.some(c => ['CUADRICEPS', 'ISQUIOTIBIALES', 'GLUTEOS', 'PANTORRILLAS', 'ADUCTORES', 'ABDUCTORES'].includes(c))
  return upper && !lower ? 'upper' : lower && !upper ? 'lower' : 'full'
}

export const canonicalDays = (plan: Plan): PlanDay[] => days.map(dia => plan.dias.find(d => d.dia === dia) ?? { dia, idRutina: null, descanso: true })
export const summaryPath = (s: Pick<Session, 'id' | 'estado'>) => `/app/entrenamientos/${s.id}/${s.estado === 'PENDIENTE_COMPLETAR' ? 'pendiente' : 'resumen'}`
