import fullArt from '../assets/training/full.svg'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import { i18n } from '../i18n'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'
import { sessionGuard } from '../router'
import DashboardView from '../views/DashboardView.vue'
import RoutinesView from '../views/RoutinesView.vue'
import RoutineEditorView from '../views/RoutineEditorView.vue'
import TrainView from '../views/TrainView.vue'
import GenerateIaView from '../views/GenerateIaView.vue'
import ExercisesView from '../views/ExercisesView.vue'
import ExerciseDetailView from '../views/ExerciseDetailView.vue'
import NotificationsView from '../views/NotificationsView.vue'
import SessionSummaryView from '../views/SessionSummaryView.vue'
import ProgressView from '../views/ProgressView.vue'
import { trainingRegion, exerciseName, emptyDays, routineValid, setValid, type Routine, type Session, type Today } from '../api/training'
import { useNotificationsStore } from '../stores/notifications'
const group = { id: 1, codigo: 'PECHO', nombre: 'Pecho' }
const exercise = { id: 2, nombre: 'Press banca', dificultad: 'INTERMEDIO', origen: 'SISTEMA', principales: [group], secundarios: [], equipamientos: [], multimedia: [], editable: false }
const routine: Routine = { id: 3, nombre: 'Rutina A', descripcion: '', grupos: [1], musculos: 'Pecho', ejercicios: [{ idEjercicio: 2, nombre: 'Press banca', series: 2, repsMin: 8, repsMax: 12, descanso: 60, unidad: 'KG', notas: '' }] }
const today: Today = { estado: 'RUTINA', fecha: '2026-11-10', dia: 'MARTES', rutina: routine, minutosEstimados: 3 }
const session: Session = { id: 4, nombre: 'Rutina A', estado: 'EN_PROGRESO', inicio: '2026-11-10T12:00:00Z', fin: null, duracion: null, ejercicios: [{ id: 5, nombre: 'Press banca', nombrePlanificado: 'Press banca', sustitucion: false, series: 2, repsMin: 8, repsMax: 12, descanso: 60, unidad: 'KG', registros: [] }] }
const response = (data: unknown, status = 200) => new Response(status === 204 ? null : JSON.stringify(data), { status })
let wrapper: VueWrapper | undefined
beforeEach(() => { setActivePinia(createPinia()); i18n.global.locale.value = 'es' })
afterEach(() => { wrapper?.unmount(); wrapper = undefined; useToastStore().clear(); vi.restoreAllMocks(); vi.useRealTimers() })
function network(state: Today['estado'] = 'RUTINA', running = false, progress = false, goals = false) {
  let current = running ? structuredClone(session) : undefined
  let plan = { id: 1, nombre: 'Semana', dias: emptyDays() }
  return vi.fn(async (url: string, init?: RequestInit) => {
    const path = new URL(url).pathname
    if (path.endsWith('/ml/salud')) return response({ estado: 'OK' })
    if (path.endsWith('/no-leidas')) return response({ noLeidas: 0 })
    if (path.endsWith('/resumen')) return response(current ?? { ...session, estado: 'COMPLETADO', duracion: 600 })
    if (path.endsWith('/perfil')) return response({ identidad: { idUsuario: 1, correo: 'test@example.test', rol: 'USUARIO' }, nombre: 'Yara', nombreUsuario: 'yara', perfilCompleto: true, fechaNacimiento: '1995-06-15', pesoKg: 70, estaturaCm: 165, genero: 'MUJER', nivelExperiencia: goals ? 'PRINCIPIANTE' : 'INTERMEDIO', objetivos: goals ? [{ idObjetivo: 1, nombre: 'AUMENTAR_FUERZA' }] : [] })
    if (path.endsWith('/objetivos')) return response([{ idObjetivo: 1, nombre: 'AUMENTAR_FUERZA' }, { idObjetivo: 2, nombre: 'MANTENER_ACTIVIDAD' }])
    if (path.endsWith('/propuestas-ia/jornada-automatica')) return response({ id: 42, dias: [structuredClone(routine)], motivos: ['TRABAJO_RECIENTE'], cargasOrientativas: { 2: { kg: 20, diasComparables: 3 } }, modeloAplicado: true, minutosEstimados: 25, gruposSinCobertura: [], version: 'test', cantidadGenerada: 1, cantidadSolicitada: 4 })
    if (path.endsWith('/42/guardar')) return response({ ...JSON.parse(init!.body as string), id: 3 })
    if (path.endsWith('/42/descartar')) return response(null, 204)
    if (path.endsWith('/progreso/tendencias')) return response(init?.method === 'POST' ? [{ id: 1, nombre: 'Press banca', metrica: 'CARGA', estado: 'POSIBLE_ESTANCAMIENTO', inicio: '2026-09-01', fin: '2026-11-01', actualizacion: '2026-11-11T12:00:00Z' }] : [])
    if (path.endsWith('/logout')) return response(null, 204)
    if (path.endsWith('/entrenamiento-hoy')) return response(state === 'RUTINA' ? today : { estado: state, fecha: today.fecha, dia: today.dia })
    if (path.endsWith('/metadata')) return response({ grupos: [group], equipamientos: [] })
    if (path.endsWith('/ejercicios')) return response({ contenido: [exercise, { ...exercise, id: 8, nombre: 'Otro ejercicio' }], total: 2, pagina: 0, tamano: 8 })
    if (path.endsWith('/rutinas')) return init?.method === 'POST' ? response({ ...JSON.parse(init.body as string), id: 3 }, 201) : response([{ ...routine, cantidad: 1, dias: 'MARTES' }])
    if (path.endsWith('/rutinas/3')) return init?.method === 'DELETE' ? response(null, 204) : response(init?.method === 'PUT' ? { ...JSON.parse(init.body as string), id: 3 } : routine)
    if (path.endsWith('/plan-actual')) { if (init?.method === 'PUT') plan = { ...JSON.parse(init.body as string), id: 1 }; return response(plan) }
    if (path.endsWith('/sesiones/actual')) return response(current ?? {})
    if (path.endsWith('/sesiones') && init?.method === 'POST') { current = structuredClone(session); return response(current) }
    if (path.endsWith('/series') && init?.method === 'POST') { current!.ejercicios[0]!.series++; return response(current) }
    if (path.includes('/series/')) { const number = Number(path.split('/').at(-1)); const input = JSON.parse(init!.body as string); current!.ejercicios[0]!.registros = [...current!.ejercicios[0]!.registros.filter(r => r.numero !== number), { ...input, numero: number }]; return response(current) }
    if (path.endsWith('/sustitucion')) { current!.ejercicios[0]!.nombre = 'Sustituido'; current!.ejercicios[0]!.sustitucion = true; return response(current) }
    if (path.endsWith('/cierre')) { current!.estado = JSON.parse(init!.body as string).estado; current!.fin = '2026-11-10T12:10:00Z'; current!.duracion = 600; return response(current) }
    if (path.endsWith('/sesiones/4')) return response(current ?? { ...session, estado: 'COMPLETADO', duracion: 600 })
    if (path.endsWith('/progreso')) return response({ completados: progress ? 2 : 0, volumen: progress ? 200 : 0, segundos: progress ? 1200 : 0, semana: progress ? 2 : 0, mes: progress ? 2 : 0, historial: progress ? [{ id: 4, nombre: 'Rutina A', fecha: '2026-11-10', estado: 'COMPLETADO', duracion: 600, volumen: 100, ejercicios: 1 }] : [], evolucion: progress ? [{ fecha: '2026-11-10', volumen: 100 }, { fecha: '2026-11-09', volumen: 100 }] : [] })
    throw Error(`Unexpected request ${path}`)
  })
}
async function page(path: string, fetch = network(), authenticated = true) {
  vi.stubGlobal('fetch', fetch)
  const auth = useAuthStore()
  if (authenticated) { auth.user = { idUsuario: 1, correo: 'test@example.test', rol: 'USUARIO' }; auth.accessToken = 'ACCESS' }
  const routes = [
    { path: '/app/notificaciones', component: NotificationsView }, { path: '/app', component: DashboardView }, { path: '/app/rutinas', component: RoutinesView },
    { path: '/app/rutinas/nueva', component: RoutineEditorView }, { path: '/app/rutinas/generar-ia', component: GenerateIaView }, { path: '/app/rutinas/:id', component: RoutineEditorView },
    { path: '/app/entrenar', component: TrainView }, { path: '/app/progreso', component: ProgressView },
    { path: '/app/progreso/sesiones/:id', component: SessionSummaryView },
    { path: '/app/entrenamientos/:id/pendiente', component: SessionSummaryView },
    { path: '/app/entrenamientos/:id/resumen', component: SessionSummaryView },
    { path: '/app/entrenamientos/:id/completar', name: 'session-complete', component: TrainView },
    { path: '/app/perfil', component: { template: '<p>Perfil conservado</p>' } }, { path: '/app/ejercicios', component: ExercisesView }, { path: '/app/ejercicios/nuevo', name: 'exercise-new', component: ExerciseDetailView }, { path: '/app/ejercicios/:id', component: ExerciseDetailView },
  ].map(r => ({ ...r, meta: { requiresAuth: true } }))
  const router = createRouter({ history: createMemoryHistory(), routes: [...routes, { path: '/login', name: 'login', component: { template: '<p>Login</p>' } }] })
  router.beforeEach(sessionGuard(auth)); await router.push(path); await router.isReady()
  wrapper = mount({ template: '<RouterView :key="$route.path" />' }, { global: { plugins: [router, i18n] } }); await flushPromises()
  return { view: wrapper, router, fetch, auth }
}
const button = (view: VueWrapper, text: string) => view.findAll('button').find(b => b.text() === text)!

it('requires the physical profile and restores selections after visiting it', async () => {
  const fallback = network('RUTINA', false, false, true)
  let complete = false
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (url.endsWith('/perfil') && !complete) {
      const profile = await (await fallback(url, init)).json()
      return response({ ...profile, pesoKg: null, estaturaCm: null })
    }
    return fallback(url, init)
  })
  const { view, router } = await page('/app/rutinas/generar-ia', fetch)
  expect(button(view, 'Generar propuesta').attributes('disabled')).toBeDefined()
  await view.get('#ia-duration').setValue('60')
  await view.get('.ia-choice input').setValue(true)
  await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch.mock.calls.some(([url]) => url.includes('jornada-automatica'))).toBe(false)
  await view.get('.ia-notice a[href="/app/perfil"]').trigger('click'); await flushPromises()
  await router.push('/app/perfil')
  complete = true
  await router.push('/app/rutinas/generar-ia'); await flushPromises()
  expect((view.get('#ia-duration').element as HTMLSelectElement).value).toBe('60')
  expect((view.get('.ia-choice input').element as HTMLInputElement).checked).toBe(true)
  await vi.waitFor(() => expect(button(view, 'Generar propuesta').attributes('disabled')).toBeUndefined())
})

it.each(['COMPLETADO', 'PROGRAMADO', 'INCOMPLETO'])('shows the actual status of yesterday before generating: %s', async estado => {
  const fallback = network('RUTINA', false, false, true)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => url.includes('/avisos-ayer')
    ? response([{ estado, sesion: estado === 'INCOMPLETO' ? 19 : null, grupos: [1] }])
    : fallback(url, init))
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  await view.get('.ia-choice input').setValue(true)
  await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch.mock.calls.some(([url]) => url.includes('jornada-automatica'))).toBe(false)
  expect(view.get('aside.ia-notice').text()).toContain('Pecho')
  if (estado === 'PROGRAMADO') await view.get('[aria-label="Cerrar aviso"]').trigger('click')
  if (estado === 'INCOMPLETO') {
    expect(view.get('a[href="/app/entrenamientos/19/completar"]').text()).toContain('Completar')
    await button(view, 'No entrené · Generar rutina').trigger('click')
  } else await view.get('form').trigger('submit')
  await flushPromises()
  const call = fetch.mock.calls.find(([url]) => url.includes('jornada-automatica'))!
  expect(JSON.parse(call[1]!.body as string).sesionesReconocidas).toEqual(estado === 'INCOMPLETO' ? [19] : [])
})

it('renders real notifications and updates the badge after reading one and all', async () => {
  let unread = 2
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (url.endsWith('/no-leidas')) return response({ noLeidas: unread })
    if (init?.method === 'PUT') { unread = url.endsWith('/notificaciones/lectura') ? 0 : unread - 1; return response(null, 204) }
    return response({ contenido: [1, 2].map(id => ({ id, titulo: `Aviso ${id}`, mensaje: 'Mensaje real', tipo: id === 1 ? 'PROGRESO' : 'SISTEMA', leida: false, fecha: '2026-11-10T12:00:00Z', contexto: id === 1 ? '/app/progreso' : null })), total: 2, pagina: 0, tamano: 20 })
  })
  const { view, auth } = await page('/app/notificaciones', fetch)
  expect(view.findAll('.notification-item')).toHaveLength(2); expect(view.get('.notification-badge').text()).toBe('2')
  await button(view, 'Marcar como leída').trigger('click'); await flushPromises()
  expect(view.findAll('.notification-item.unread')).toHaveLength(1); expect(view.get('.notification-badge').text()).toBe('1')
  await button(view, 'Marcar todas como leídas').trigger('click'); await flushPromises()
  expect(view.find('.notification-badge').exists()).toBe(false)
  expect(view.get('.notification-item a').attributes('href')).toBe('/app/progreso')
  auth.clearSession(); expect(useNotificationsStore().count).toBe(0)
})
it('shows the real notification empty state without a badge', async () => {
  const { view } = await page('/app/notificaciones', vi.fn(async url => response(url.endsWith('/no-leidas') ? { noLeidas: 0 } : { contenido: [], total: 0, pagina: 0, tamano: 20 })))
  expect(view.text()).toContain('No tienes notificaciones'); expect(view.find('.notification-item').exists()).toBe(false); expect(view.find('.notification-badge').exists()).toBe(false)
})
it('normalizes shuffled week days on both load and save response', async () => {
  const fallback = network(), fetch = vi.fn(async (url: string, init?: RequestInit) => url.includes('/plan-actual') ? response({ dias: [...emptyDays()].reverse() }) : fallback(url, init))
  const { view } = await page('/app/rutinas', fetch)
  const labels = () => view.findAll('.week-grid label').map(l => l.text().split('Descanso')[0]!.trim())
  const before = labels(); expect(before[0]).toBe('Lunes'); expect(before[6]).toBe('Domingo')
  await view.get('form').trigger('submit'); await flushPromises(); expect(labels()).toEqual(before)
})

it('has seven desktop destinations including exercises', async () => {
  const { view } = await page('/app')
  expect(view.findAll('.app-links a').map(a => a.text())).toEqual(['Inicio', 'Rutinas', 'Ejercicios', 'Entrenar', 'Progreso', 'Notificaciones', 'Perfil'])
  expect(view.find('.app-links a[href="/app/ejercicios"]').exists()).toBe(true)
  expect(view.text()).toContain('¡Hola, Yara!'); expect(view.text()).toContain('Rutina A'); expect(view.text()).toContain('Pecho')
})
it.each(['SIN_PLAN', 'DESCANSO'] as const)('home shows real state %s', async state => {
  const { view } = await page('/app', network(state))
  expect(view.text()).toContain(state === 'SIN_PLAN' ? 'No tienes un entrenamiento programado' : 'Hoy es día de descanso')
  expect(view.find('a[href="/app/rutinas"]').exists()).toBe(true)
})
it('lists routines and edits the weekly schedule', async () => {
  const { view, fetch } = await page('/app/rutinas')
  expect(view.text()).toContain('Rutina A'); expect(view.text()).toContain('Martes')
  await view.get('.week-grid select').setValue(3); await view.get('form').trigger('submit'); await flushPromises()
  const call = fetch.mock.calls.find(c => c[1]?.method === 'PUT')!
  expect(new URL(call[0]).searchParams.get('zona')).toBe(Intl.DateTimeFormat().resolvedOptions().timeZone)
  expect(JSON.parse(call[1]!.body as string).dias[0]).toEqual({ dia: 'LUNES', idRutina: 3, descanso: false })
  expect(view.text()).toContain('Cambios guardados')
})
it('archives a routine only after confirmation', async () => {
  const { view, fetch } = await page('/app/rutinas')
  await button(view, 'Archivar rutina').trigger('click'); expect(fetch.mock.calls.some(c => c[1]?.method === 'DELETE')).toBe(false)
  await button(view, 'Confirmar archivo').trigger('click'); await flushPromises(); expect(fetch.mock.calls.some(c => c[1]?.method === 'DELETE')).toBe(true)
})
it('creates a routine with catalog exercises and day assignment', async () => {
  const { view, fetch, router } = await page('/app/rutinas/nueva')
  await view.get('.goal-choice input').setValue(true)
  await button(view, 'Agregar ejercicio').trigger('click'); await flushPromises()
  await view.get('.picker-results button').trigger('click')
  await view.get('#routine-name').setValue('Nueva jornada')
  const monday = view.findAll('.goal-choice').find(label => label.text() === 'Lunes')!; await monday.get('input').setValue(true)
  await view.get('.routine-form').trigger('submit'); await flushPromises()
  const body = JSON.parse(fetch.mock.calls.find(c => c[1]?.method === 'POST')![1]!.body as string)
  expect(body.nombre).toBe('Nueva jornada'); expect(body.ejercicios[0].idEjercicio).toBe(2)
  expect(body.idUsuario).toBeUndefined(); expect(router.currentRoute.value.path).toBe('/app/rutinas')
})
it('reorders and removes exercises while editing', async () => {
  const { view, fetch } = await page('/app/rutinas/3')
  await button(view, 'Agregar ejercicio').trigger('click'); await flushPromises(); await view.findAll('.picker-results button')[1]!.trigger('click')
  expect(view.findAll('.routine-exercise')).toHaveLength(2)
  await view.findAll('.routine-exercise')[1]!.findAll('button')[0]!.trigger('click')
  await view.findAll('.routine-exercise')[0]!.findAll('button')[2]!.trigger('click')
  await view.get('.routine-form').trigger('submit'); await flushPromises()
  expect(fetch.mock.calls.find(c => c[0].endsWith('/rutinas/3') && c[1]?.method === 'PUT')).toBeDefined()
})
it('validates routine before posting', async () => {
  const { view, fetch } = await page('/app/rutinas/nueva')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('[role="alert"]').text()).toContain('Revisa nombre')
  expect(fetch.mock.calls.some(c => c[1]?.method === 'POST')).toBe(false)
})
it('starts today and records a real set', async () => {
  const { view, fetch } = await page('/app/entrenar')
  await button(view, 'Iniciar entrenamiento').trigger('click'); await flushPromises()
  expect(view.findAll('.set-form')).toHaveLength(2)
  await view.get('.set-form input').setValue(20); await view.get('.set-form').trigger('submit'); await flushPromises()
  expect(view.text()).toContain('1 de 2 series registradas')
  expect(fetch.mock.calls.find(c => c[0].includes('/series/1'))?.[1]?.body).toContain('20')
  expect(view.text()).toContain('Descanso:')
})
it('saving one set keeps unsaved values in another set', async () => {
  const { view } = await page('/app/entrenar', network('RUTINA', true))
  await view.findAll('.set-form')[1]!.get('input').setValue(99)
  await view.get('.set-form').trigger('submit'); await flushPromises()
  expect((view.findAll('.set-form')[1]!.get('input').element as HTMLInputElement).value).toBe('99')
})
it('resumes an existing workout without creating another', async () => {
  const { view, fetch } = await page('/app/entrenar', network('DESCANSO', true))
  expect(view.find('.set-form').exists()).toBe(true); expect(fetch.mock.calls.some(c => c[1]?.method === 'POST')).toBe(false)
})
it.each(['SIN_PLAN', 'DESCANSO'] as const)('train without routine shows useful %s state', async state => {
  const { view } = await page('/app/entrenar', network(state))
  expect(view.find('.set-form').exists()).toBe(false); expect(view.text()).toContain('Planificar entrenamiento')
})
it('substitutes before recording a set', async () => {
  const { view, fetch } = await page('/app/entrenar', network('RUTINA', true))
  await button(view, 'Sustituir ejercicio').trigger('click'); await flushPromises(); await view.get('.picker-results button').trigger('click'); await flushPromises()
  expect(fetch.mock.calls.some(c => c[0].endsWith('/sustitucion'))).toBe(true); expect(view.text()).toContain('Planificado: Press banca')
})
it('finishes with confirmation and shows a read-only snapshot', async () => {
  const { view, fetch } = await page('/app/entrenar', network('RUTINA', true))
  await view.get('.set-form input').setValue(20)
  await view.get('.set-form').trigger('submit'); await flushPromises()
  await button(view, 'Finalizar entrenamiento').trigger('click'); await button(view, 'Confirmar').trigger('click'); await flushPromises()
  expect(view.text()).toContain('Completado'); expect(view.find('.set-form').exists()).toBe(false); expect(view.find('.session-summary').exists()).toBe(true)
  expect(fetch.mock.calls.find(c => c[0].endsWith('/cierre'))?.[1]?.body).toContain('COMPLETADO')
})
it('cancels without discarding recorded history', async () => {
  const { view, fetch } = await page('/app/entrenar', network('RUTINA', true))
  await button(view, 'Cancelar entrenamiento').trigger('click'); await button(view, 'Confirmar').trigger('click'); await flushPromises()
  expect(fetch.mock.calls.find(c => c[0].endsWith('/cierre'))?.[1]?.body).toContain('CANCELADO'); expect(view.text()).toContain('Cancelado')
})
it('shows empty progress without fictitious chart', async () => {
  const { view } = await page('/app/progreso')
  expect(view.text()).toContain('Todavía no hay suficientes entrenamientos'); expect(view.find('.flow-panel canvas').exists()).toBe(false)
  expect(view.text()).toContain('Todavía no hay entrenamientos registrados')
})
it('renders real progress, chart values and session history', async () => {
  const { view } = await page('/app/progreso', network('RUTINA', false, true))
  expect(view.find('canvas[role="img"]').exists()).toBe(true); expect(view.text()).toContain('200')
  expect(view.get('.history-list a').attributes('href')).toBe('/app/entrenamientos/4/resumen')
})
it('completed session detail disables recording controls', async () => {
  const { view } = await page('/app/progreso/sesiones/4')
  expect(view.find('.set-form').exists()).toBe(false); expect(view.find('.session-summary').exists()).toBe(true)
  expect(view.findAll('button').some(b => b.text() === 'Finalizar entrenamiento')).toBe(false)
})
it('handles API failure without removing navigation', async () => {
  const { view } = await page('/app/progreso', vi.fn(async () => response({}, 500)))
  expect(view.get('[role="alert"]').text()).toContain('No se pudieron cargar'); expect(view.findAll('.app-links a')).toHaveLength(7)
})
it('translates a persisted weekly summary after changing language', async () => {
  const base = network('RUTINA', false, true)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (!new URL(url).pathname.endsWith('/notificaciones')) return base(url, init)
    return response({ total: 1, pagina: 0, tamano: 20, contenido: [{
      id: 77, tipo: 'FRECUENCIA', titulo: 'Resumen persistido', mensaje: 'Mensaje anterior',
      fecha: '2026-11-20T12:00:00Z', leida: false, contexto: '/app/progreso',
      resumenPeriodo: JSON.stringify({ tipo: 'semanaCerrada', inicio: '2026-11-09', fin: '2026-11-15',
        sesiones: 3, dias: 2, anteriores: 2, señales: [{ id: 2, nombre: 'Sentadilla', nombreEn: 'Squat',
          estado: 'PROGRESO', metrica: 'REPETICIONES', referencia: 20, antes: 10, despues: 12 }] })
    }] })
  })
  const { view } = await page('/app/notificaciones', fetch)
  i18n.global.locale.value = 'es'
  await flushPromises()
  expect(view.text()).toContain('Resumen semanal')
  expect(view.text()).toContain('Sentadilla')
  i18n.global.locale.value = 'en'
  await flushPromises()
  expect(view.text()).toContain('Weekly summary')
  expect(view.text()).toContain('Squat')
  expect(view.text()).toContain('Reps at 20 kg: 10 → 12')
  expect(view.get('.notification-item a').attributes('href')).toBe('/app/progreso')
})

it.each(['es', 'en'] as const)('renders period comparisons alongside progress in %s', async locale => {
  const base = network('RUTINA', false, true)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    const result = await base(url, init)
    if (!new URL(url).pathname.endsWith('/progreso')) return result
    return response({ ...await result.json(), comparaciones: [{
      tipo: 'semanaActual',
      anterior: { inicio: '2026-11-09', fin: '2026-11-11', sesiones: 2, dias: 2, ejercicios: 1, volumen: 200 },
      reciente: { inicio: '2026-11-16', fin: '2026-11-18', sesiones: 3, dias: 2, ejercicios: 1, volumen: null },
      ejercicios: [{ id: 2, nombre: 'Sentadilla', nombreEn: 'Squat', estado: 'PROGRESO',
        metrica: 'REPETICIONES', referencia: 20, antes: 10, despues: 12, diasAntes: 2, diasDespues: 2 }]
    }] })
  })
  const { view } = await page('/app/progreso', fetch)
  i18n.global.locale.value = locale
  await flushPromises()
  expect(view.text()).toContain(locale === 'es' ? 'Semana en curso' : 'Week in progress')
  expect(view.text()).toContain(locale === 'es' ? 'Repeticiones con 20 kg: 10 → 12' : 'Reps at 20 kg: 10 → 12')
  expect(view.text()).toContain('+1')
  expect(view.text()).toContain('Rutina A')
})

it.each(['/app/rutinas', '/app/rutinas/nueva', '/app/entrenar', '/app/progreso', '/app/progreso/sesiones/4'])('guards private route %s', async path => {
  const { router } = await page(path, network(), false); expect(router.currentRoute.value.path).toBe('/login')
})
it.each(['es', 'en'] as const)('localizes main navigation in %s', async locale => {
  i18n.global.locale.value = locale; const { view } = await page('/app/rutinas')
  expect(view.get('h1').text()).toBe(locale === 'es' ? 'Rutinas' : 'Routines')
})
it('logout from workout clears the session identity', async () => {
  const { view, auth, router } = await page('/app/entrenar', network('RUTINA', true))
  await button(view, 'Cerrar sesión').trigger('click'); await flushPromises()
  expect(auth.authenticated).toBe(false); expect(router.currentRoute.value.path).toBe('/login')
})
it('validates routine ranges and zero rest', () => {
  expect(routineValid(routine)).toBe(true)
  i18n.global.locale.value = 'en'
  expect(exerciseName({ ...routine.ejercicios[0]!, nombreEn: 'Bench press' })).toBe('Bench press')
  expect(routineValid({ ...routine, ejercicios: [{ ...routine.ejercicios[0]!, repsMin: 20, repsMax: 10 }] })).toBe(false)
  expect(routineValid({ ...routine, ejercicios: [{ ...routine.ejercicios[0]!, descanso: 0 }] })).toBe(true)
})
it('accepts timed bodyweight sets and rejects invalid numeric input', () => {
  expect(setValid({ repeticiones: null, carga: null, unidad: null, duracion: 30 })).toBe(true)
  expect(setValid({ repeticiones: 0, carga: null, unidad: null, duracion: null })).toBe(false)
  expect(setValid({ repeticiones: 10, carga: -1, unidad: 'KG', duracion: null })).toBe(false)
})


it('places the selector inside the exercise block and marks selected exercises', async () => {
  const { view } = await page('/app/rutinas/nueva')
  await button(view, 'Agregar ejercicio').trigger('click'); await flushPromises()
  expect(view.get('.picker').element.closest('form')).toBe(view.get('.routine-form').element)
  expect(view.find('.picker form').exists()).toBe(false)
  await view.get('.picker-results button').trigger('click')
  expect(view.get('.picker-results li.selected').text()).toContain('✓ Seleccionado')
  expect(view.get('.picker-results li.selected button').attributes('disabled')).toBeDefined()
  await view.get('.picker-results li.selected button').trigger('click')
  expect(view.findAll('.routine-exercise')).toHaveLength(1)
  await button(view, 'Agregar ejercicio').trigger('click'); expect(view.find('.picker').exists()).toBe(false)
})
it('debounces catalog search and restores results when cleared without Enter', async () => {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
  const { view, fetch } = await page('/app/ejercicios')
  const count = fetch.mock.calls.length
  await view.get('#exercise-search').setValue('jal')
  await vi.advanceTimersByTimeAsync(274); expect(fetch).toHaveBeenCalledTimes(count)
  await vi.advanceTimersByTimeAsync(1); await flushPromises()
  expect(fetch.mock.calls.at(-1)![0]).toContain('texto=jal')
  await view.get('#exercise-search').setValue(''); await vi.advanceTimersByTimeAsync(275); await flushPromises()
  expect(new URL(fetch.mock.calls.at(-1)![0]).searchParams.has('texto')).toBe(false)
  expect(view.findAll('input[type="search"]')).toHaveLength(1)
  expect(view.findAll('button').some(b => b.text() === 'Buscar por nombre')).toBe(false)
})
it('debounces picker search while keeping its other filters', async () => {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
  const { view, fetch } = await page('/app/rutinas/nueva')
  await view.get('.goal-choice input').setValue(true)
  await button(view, 'Agregar ejercicio').trigger('click'); await flushPromises()
  await view.get('.picker input[type="search"]').setValue('press'); await vi.advanceTimersByTimeAsync(275); await flushPromises()
  const params = new URL(fetch.mock.calls.at(-1)![0]).searchParams
  expect(params.get('grupo')).toBe('1'); expect(params.get('texto')).toBe('press')
})
it('rejects completing an empty set in UI without a request', async () => {
  const { view, fetch } = await page('/app/entrenar', network('RUTINA', true))
  await view.get('.set-form').trigger('submit'); await flushPromises()
  expect(view.get('[role="alert"]').text()).toContain('Registra al menos un dato')
  expect(fetch.mock.calls.some(c => c[0].includes('/series/'))).toBe(false)
})
it('adds ordered drops, persists them and supports Edit then Save changes', async () => {
  const { view, fetch } = await page('/app/entrenar', network('RUTINA', true))
  await button(view, '+ Dropset').trigger('click'); await button(view, '+ Dropset').trigger('click')
  const fields = view.get('.set-form').findAll('.segment-fields')
  for (let i = 0; i < fields.length; i++) { await fields[i]!.findAll('input')[0]!.setValue([8, 6, 3][i]); await fields[i]!.findAll('input')[1]!.setValue([10, 8, 5][i]) }
  await view.get('.set-form').trigger('submit'); await flushPromises()
  const body = JSON.parse(fetch.mock.calls.find(c => c[0].includes('/series/1'))![1]!.body as string)
  expect(body.segmentos.map((d: { carga: number }) => d.carga)).toEqual([6, 3])
  expect(view.get('.set-form').classes()).toContain('completed'); expect(view.get('.set-form fieldset').attributes('disabled')).toBeDefined()
  await view.get('.set-form .edit-set').trigger('click'); await view.get('.set-form input').setValue(9)
  expect(view.get('.set-form fieldset').attributes('disabled')).toBeUndefined()
  expect(view.get('.set-form').text()).toContain('Guardar cambios')
  await view.get('.set-form').trigger('submit'); await flushPromises(); expect(view.get('.set-form').text()).toContain('Editar')
})
it('removes a drop before completion and adds a session-only extra set', async () => {
  const { view, fetch } = await page('/app/entrenar', network('RUTINA', true))
  await button(view, '+ Dropset').trigger('click'); await view.get('.drop-segment button').trigger('click')
  expect(view.find('.drop-segment').exists()).toBe(false)
  await view.get('.add-set').trigger('click'); await flushPromises()
  expect(view.findAll('.set-form')).toHaveLength(3)
  expect(fetch.mock.calls.some(c => c[0].includes('/rutinas/') && c[1]?.method === 'PUT')).toBe(false)
})
it('defers an empty workout, opens a pending summary and resumes data entry', async () => {
  const { view, router, fetch } = await page('/app/entrenar', network('RUTINA', true))
  await button(view, 'Completar datos después').trigger('click'); await button(view, 'Confirmar').trigger('click'); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app/entrenamientos/4/pendiente')
  expect(fetch.mock.calls.find(c => c[0].endsWith('/cierre'))?.[1]?.body).toContain('PENDIENTE_COMPLETAR')
  await router.push('/app/entrenamientos/4/completar'); await flushPromises()
  expect(view.text()).toContain('Pendiente de completar'); expect(view.get('.set-form fieldset').attributes('disabled')).toBeUndefined()
})
it('reload preserves completed set state and drops', async () => {
  const fetch = network('RUTINA', true)
  const { view } = await page('/app/entrenar', fetch)
  await view.get('.set-form input').setValue(8); await button(view, '+ Dropset').trigger('click'); await view.get('.drop-segment input').setValue(6)
  await view.get('.set-form').trigger('submit'); await flushPromises(); view.unmount()
  const next = await page('/app/entrenar', fetch)
  expect(next.view.get('.set-form').classes()).toContain('completed'); expect(next.view.findAll('.drop-segment')).toHaveLength(1)
})
it('opens AI without saved goals and waits for explicit selection', async () => {
  const { view, router, fetch } = await page('/app/rutinas')
  const link = view.get('a[href="/app/rutinas/generar-ia"]')
  expect(link.attributes('href')).toBe('/app/rutinas/generar-ia')
  await router.push('/app/rutinas/generar-ia'); await flushPromises()
  expect(button(view, 'Generar propuesta').attributes('disabled')).toBeDefined()
  expect(view.find('#ia-objective').exists()).toBe(true)
  expect(fetch.mock.calls.some(c => c[1]?.method === 'POST')).toBe(false)
})
it('prepares a cold generator without posting or losing form selections', async () => {
  vi.useFakeTimers()
  const fetch = network('RUTINA', false, false, true)
  let checks = 0
  const respond = fetch.getMockImplementation()!
  fetch.mockImplementation((url, init) => url.endsWith('/ml/salud')
    ? Promise.resolve(++checks === 1 ? response({}, 503) : response({ estado: 'OK' }))
    : respond(url, init))
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  const level = view.get('#ia-level')
  await level.setValue('AVANZADO')
  expect(view.text()).toContain('Preparando el generador')
  expect(button(view, 'Generar propuesta').attributes('disabled')).toBeDefined()
  await vi.advanceTimersByTimeAsync(4000)
  await flushPromises()
  expect((level.element as HTMLSelectElement).value).toBe('AVANZADO')
  expect(button(view, 'Generar propuesta').attributes('disabled')).toBeUndefined()
  expect(checks).toBe(2)
  expect(fetch.mock.calls.some(c => c[1]?.method === 'POST')).toBe(false)
})

it('wakes ML without credentials and waits for authenticated readiness', async () => {
  vi.useFakeTimers()
  const wake = 'https://ml.example.test/api/v1/salud'
  vi.stubEnv('VITE_ML_WAKE_URL', wake)
  try {
    const fetch = network('RUTINA', false, false, true)
    const respond = fetch.getMockImplementation()!
    let checks = 0
    fetch.mockImplementation((url, init) => url === wake ? Promise.resolve(response({}))
      : url.endsWith('/ml/salud') ? Promise.resolve(++checks === 1 ? response({}, 503) : response({ estado: 'OK' }))
      : respond(url, init))
    const { view } = await page('/app/rutinas/generar-ia', fetch)
    const calls = () => fetch.mock.calls.filter(([url]) => url === wake)
    expect(calls()).toHaveLength(1)
    expect(calls()[0]?.[1]).toMatchObject({ mode: 'no-cors', redirect: 'follow', credentials: 'omit' })
    expect(calls()[0]?.[1]?.headers).toBeUndefined()
    expect(view.text()).toContain('Preparando el generador')
    await vi.advanceTimersByTimeAsync(4000)
    expect(view.text()).not.toContain('Preparando el generador')
    expect(calls()).toHaveLength(1)
    expect(fetch.mock.calls.some(c => c[1]?.method === 'POST')).toBe(false)
  } finally {
    vi.unstubAllEnvs()
  }
})

it.each([503, 403])('stops checking after timeout or permanent HTTP %s', async status => {
  vi.useFakeTimers()
  const fetch = network()
  const respond = fetch.getMockImplementation()!
  let checks = 0
  fetch.mockImplementation((url, init) => {
    if (!url.endsWith('/ml/salud')) return respond(url, init)
    checks++
    return Promise.resolve(response({}, status))
  })
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  await vi.advanceTimersByTimeAsync(120_000)
  expect(view.text()).toContain(status === 503 ? 'dentro del tiempo' : 'No se pudo comprobar')
  expect(checks).toBe(status === 503 ? 30 : 1)
  await vi.advanceTimersByTimeAsync(8000)
  expect(checks).toBe(status === 503 ? 30 : 1)
})

it('aborts the in-flight health check when leaving routines', async () => {
  const fetch = network()
  const respond = fetch.getMockImplementation()!
  let signal: AbortSignal | null | undefined
  fetch.mockImplementation((url, init) => {
    if (!url.endsWith('/ml/salud')) return respond(url, init)
    signal = init?.signal
    return new Promise(() => {})
  })
  const { router } = await page('/app/rutinas', fetch)
  expect(signal?.aborted).toBe(false)
  await router.push('/app/rutinas/generar-ia'); await flushPromises()
  // The new view starts its own check. Inspect the first request.
  const first = fetch.mock.calls.find(c => c[0].endsWith('/ml/salud'))
  expect(first?.[1]?.signal?.aborted).toBe(true)
})

it('shows the real profile context and waits for explicit generation', async () => {
  const { view, router, fetch } = await page('/app/rutinas', network('RUTINA', false, false, true))
  expect(view.find('a[href="/app/rutinas/generar-ia"]').exists()).toBe(true)
  await router.push('/app/rutinas/generar-ia'); await flushPromises()
  expect(view.text()).toContain('Aumentar fuerza'); expect(view.text()).toContain('Generar propuesta')
  expect(fetch.mock.calls.some(c => c[1]?.method === 'POST')).toBe(false)
})
it('edits and saves an explicit AI proposal', async () => {
  const { view, router, fetch } = await page('/app/rutinas/generar-ia', network('RUTINA', false, false, true))
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.text()).toContain('1 de 4 ejercicios compatibles')
  await button(view, 'Editar').trigger('click')
  await view.get('input[max="3600"]').setValue('120')
  await view.get('input[maxlength="150"]').setValue('Rutina revisada')
  await view.get('form').trigger('submit'); await flushPromises()
  const saved = fetch.mock.calls.find(([url]) => url.endsWith('/42/guardar'))
  expect(JSON.parse(saved![1]!.body as string)).toMatchObject({ nombre: 'Rutina revisada', ejercicios: [{ descanso: 120 }] })
  expect(useToastStore().message).toBe('routineIa.saved')
  expect(router.currentRoute.value.path).toBe('/app/rutinas')
})
it('discards an explicit AI proposal without saving', async () => {
  const { view, fetch } = await page('/app/rutinas/generar-ia', network('RUTINA', false, false, true))
  await view.get('form').trigger('submit'); await flushPromises()
  await view.get('#ia-name').setValue('Nombre editado')
  await button(view, 'Descartar propuesta').trigger('click'); await flushPromises()
  expect(fetch.mock.calls.some(([url]) => url.endsWith('/42/descartar'))).toBe(false)
  await button(view, 'Seguir editando').trigger('click')
  await button(view, 'Descartar propuesta').trigger('click')
  await view.get('[aria-live="polite"].ia-notice button').trigger('click'); await flushPromises()
  expect(fetch.mock.calls.some(([url]) => url.endsWith('/42/descartar'))).toBe(true)
  expect(fetch.mock.calls.some(([url]) => url.endsWith('/42/guardar'))).toBe(false)
})
it('sends the three confirmed inputs and timezone and prevents repeat generation during an outage', async () => {
  const base = network('RUTINA', false, false, true)
  let finish!: (r: Response) => void
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (url.endsWith('/metadata')) return response({ grupos: [group], equipamientos: [{ id: 1, codigo: 'BANCO', nombre: 'Banco' }, { id: 2, codigo: 'BARRA', nombre: 'Barra' }] })
    if (new URL(url).pathname.endsWith('/propuestas-ia/jornada-automatica')) return new Promise<Response>(resolve => { finish = resolve })
    return base(url, init)
  })
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  await view.get('#ia-objective').setValue('2')
  await view.get('#ia-level').setValue('AVANZADO')
  await view.get('#ia-duration').setValue('custom')
  await view.get('#ia-minutes').setValue('75')
  await view.get('form').trigger('submit')
  expect(button(view, 'Generando propuesta...').attributes('disabled')).toBeDefined()
  await view.get('form').trigger('submit')
  const posts = fetch.mock.calls.filter(([url]) => new URL(url).pathname.endsWith('/propuestas-ia/jornada-automatica'))
  expect(posts).toHaveLength(1)
  expect(JSON.parse(posts[0]![1]!.body as string)).toEqual({ objetivo: 2, minutos: 75, nivel: 'AVANZADO' })
  expect(new URL(posts[0]![0]).searchParams.get('zona')).toBeTruthy()
  finish(response({}, 503)); await flushPromises()
  expect(view.get('[role="alert"]').text()).toContain('FitTrack ML no está disponible')
  expect(button(view, 'Reintentar').exists()).toBe(true)
})
it('shows complete proposal in English and restricts replacement to the selected muscle group', async () => {
  const base = network('RUTINA', false, false, true)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (new URL(url).pathname.endsWith('/propuestas-ia/jornada-automatica')) return response({ id: 42, dias: [structuredClone(routine)], motivos: ['TRABAJO_RECIENTE'], cargasOrientativas: { 2: { kg: 20, diasComparables: 3 } }, modeloAplicado: true, minutosEstimados: 25, gruposSinCobertura: [], version: 'test', cantidadGenerada: 1, cantidadSolicitada: 1 })
    return base(url, init)
  })
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  i18n.global.locale.value = 'en'
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.text()).toContain('Complete proposal')
  await button(view, 'Replace').trigger('click'); await flushPromises()
  expect(fetch.mock.calls.some(([url]) => new URL(url).pathname.endsWith('/ejercicios') && new URL(url).searchParams.get('grupo') === '1')).toBe(true)
  await view.get('button[aria-label="Add Otro ejercicio"]').trigger('click')
  expect(view.get('.ia-exercise h3').text()).toBe('Otro ejercicio')
  await button(view, 'Remove').trigger('click')
  expect(button(view, 'Save routine').attributes('disabled')).toBeDefined()
})
it('refreshes trends and presents a possible plateau', async () => {
  const { view } = await page('/app/progreso')
  await button(view, 'Actualizar análisis').trigger('click'); await flushPromises()
  expect(view.text()).toContain('Press banca')
  expect(view.text()).toContain('Posible estancamiento')
})
it('uses the fields reported by the 428 when the loaded profile appears complete', async () => {
  const base = network()
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (new URL(url).pathname.endsWith('/jornada-automatica')) {
      return response({ detail: 'pesoKg,genero,unexpected' }, 428)
    }
    return base(url, init)
  })
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  await view.get('#ia-objective').setValue('1')
  await view.get('#ia-level').setValue('INTERMEDIO')
  await view.get('form').trigger('submit'); await flushPromises()
  const notice = view.get('.ia-notice')
  expect(notice.findAll('li')).toHaveLength(2)
  expect(notice.get('a').attributes('href')).toBe('/app/perfil')
  expect(view.text()).not.toContain('unexpected')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch.mock.calls.filter(([url]) => new URL(url).pathname.endsWith('/jornada-automatica'))).toHaveLength(1)
})
it('generates for an incomplete profile and lets the user edit the historical load note', async () => {
  const { view, fetch } = await page('/app/rutinas/generar-ia')
  await view.get('#ia-objective').setValue('1')
  await view.get('#ia-level').setValue('INTERMEDIO')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.text()).toContain('trabajo muscular reciente')
  expect(view.text()).toContain('20 kg')
  await button(view, 'Copiar referencia a notas').trigger('click')
  await view.get('.ia-edit textarea').setValue('Referencia ajustada: 18 kg')
  await view.get('form').trigger('submit'); await flushPromises()
  const saved = fetch.mock.calls.find(([url]) => url.endsWith('/42/guardar'))
  expect(JSON.parse(saved![1]!.body as string).ejercicios[0].notas).toBe('Referencia ajustada: 18 kg')
  expect(fetch.mock.calls.some(([url, init]) => url.includes('/perfil') && init?.method === 'PUT')).toBe(false)
})
it.each([['upper', ['PECHO', 'CORE']], ['lower', ['GLUTEOS']], ['full', ['PECHO', 'CUADRICEPS']], ['full', ['CORE']]] as const)('classifies training artwork as %s', (region, codes) => { expect(trainingRegion([...codes])).toBe(region) })
it('home has local artwork and footer without quick actions', async () => {
  const { view } = await page('/app')
  expect(view.text()).not.toContain('Acciones rápidas'); expect(view.get('footer').text()).toContain('FitTrack')
  expect(view.get('.today-art img').attributes('src')).toBe(fullArt)
})
it('renders frequency, muscle and load charts from real API shapes', async () => {
  const base = network('RUTINA', false, true)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (new URL(url).pathname.endsWith('/progreso')) return response({ completados: 2, volumen: 143, segundos: 600, semana: 2, mes: 2, historial: [], evolucion: [{ fecha: '2026-11-10', volumen: 80 }, { fecha: '2026-11-09', volumen: 63 }], frecuencia: [{ fecha: '2026-11-09', sesiones: 2 }], distribucion: [{ codigo: 'PECHO', nombre: 'Pecho', realizados: 2 }], ejercicios: [{ id: 2, nombre: 'Press banca' }] })
    if (url.endsWith('/carga')) return response([{ fecha: '2026-11-10', carga: 10 }, { fecha: '2026-11-09', carga: 8 }])
    return base(url, init)
  })
  const { view } = await page('/app/progreso', fetch)
  expect(view.findAll('.metric-chart')).toHaveLength(3)
  await view.get('#load-exercise').setValue('2'); await flushPromises()
  expect(view.findAll('.metric-chart')).toHaveLength(4)
  expect(view.text()).toContain('143'); expect(view.text()).toContain('Pecho'); expect(view.findAll('table')).toHaveLength(4)
})
it('previews and uploads a device image using multipart without a JSON content type', async () => {
  vi.stubGlobal('URL', class extends URL { static createObjectURL = vi.fn(() => 'blob:preview'); static revokeObjectURL = vi.fn() })
  const base = network(); let saved = { ...exercise, id: 9, editable: true, origen: 'PERSONALIZADO', descripcion: '', instrucciones: '', equipamientos: [{ id: 2, nombre: 'Barra' }], multimedia: [] as { recursoUrl: string; tipo: string; descripcion: string }[] }
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    const path = new URL(url).pathname
    if (path.endsWith('/no-leidas')) return response({ noLeidas: 0 })
    if (path.endsWith('/metadata')) return response({ grupos: [group], equipamientos: [{ id: 2, codigo: 'BARRA', nombre: 'Barra' }] })
    if (path.endsWith('/ejercicios') && init?.method === 'POST') return response(saved, 201)
    if (path.endsWith('/imagen')) { const recursoUrl = '/api/v1/ejercicios/9/imagenes/11111111-1111-1111-1111-111111111111.png'; saved = { ...saved, multimedia: [{ recursoUrl, tipo: 'IMAGEN', descripcion: '' }] }; return response({ recursoUrl }) }
    if (path.includes('/imagenes/')) return new Response(new Uint8Array([1]), { headers: { 'Content-Type': 'image/png' } })
    if (path.endsWith('/ejercicios/9')) return response(saved)
    return base(url, init)
  })
  const { view } = await page('/app/ejercicios/nuevo', fetch)
  const input = view.get('#exercise-file')
  Object.defineProperty(input.element, 'files', { configurable: true, value: [new File(['image'], 'photo.png', { type: 'image/png' })] }); await input.trigger('change')
  expect(view.get('.upload-preview').attributes('src')).toBe('blob:preview')
  await view.get('#exercise-nombre').setValue('Propio'); await view.get('#exercise-principales input').setValue(true); await view.get('#exercise-equipamientos input').setValue(true)
  await view.get('form').trigger('submit'); await flushPromises()
  const call = fetch.mock.calls.find(c => c[0].endsWith('/imagen'))!
  expect(call[1]!.body).toBeInstanceOf(FormData); expect(new Headers(call[1]!.headers).has('Content-Type')).toBe(false)
  expect(new Headers(call[1]!.headers).get('Authorization')).toBe('Bearer ACCESS')
})
it('rejects an unsupported local image before uploading', async () => {
  const { view, fetch } = await page('/app/ejercicios/nuevo')
  const input = view.get('#exercise-file'); Object.defineProperty(input.element, 'files', { configurable: true, value: [new File(['<svg/>'], 'photo.svg', { type: 'image/svg+xml' })] }); await input.trigger('change')
  expect(view.get('[role="alert"]').text()).toContain('Selecciona una imagen JPG')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('[role="alert"]').text()).toContain('Selecciona una imagen JPG')
  expect(fetch.mock.calls.some(c => c[1]?.method === 'POST')).toBe(false)
  expect(fetch.mock.calls.some(c => c[1]?.body instanceof FormData)).toBe(false)
})

function privateImageNetwork(failFirst = false) {
  const base = network(); const url = '/api/v1/ejercicios/9/imagenes/11111111-1111-1111-1111-111111111111.png'
  let attempts = 0
  const saved = { ...exercise, id: 9, nombre: 'Propio', editable: true, origen: 'PERSONALIZADO', descripcion: '', instrucciones: '', equipamientos: [{ id: 2, nombre: 'Barra' }], multimedia: [{ tipo: 'IMAGEN', recursoUrl: url, descripcion: '' }] as { tipo: string; recursoUrl: string; descripcion: string }[] }
  return vi.fn(async (value: string, init?: RequestInit) => {
    const path = new URL(value).pathname
    if (path.endsWith('/metadata')) return response({ grupos: [group], equipamientos: [{ id: 2, codigo: 'BARRA', nombre: 'Barra' }] })
    if (path.endsWith('/ejercicios') && init?.method === 'POST') return response(saved, 201)
    if (path.endsWith('/ejercicios/9')) return response(saved)
    if (path.endsWith('/imagen')) {
      if (init?.method === 'DELETE') { saved.multimedia = []; return response(null, 204) }
      if (failFirst && attempts++ === 0) return response({}, 413)
      return response({ recursoUrl: url })
    }
    if (path.includes('/imagenes/')) return new Response(new Uint8Array([1]), { headers: { 'Content-Type': 'image/png' } })
    return base(value, init)
  })
}
function objectUrls() { vi.stubGlobal('URL', class extends URL { static createObjectURL = vi.fn(() => 'blob:preview'); static revokeObjectURL = vi.fn() }) }
it('image failure keeps the saved exercise id when retrying upload', async () => {
  objectUrls(); const fetch = privateImageNetwork(true)
  const { view } = await page('/app/ejercicios/nuevo', fetch)
  await view.get('#exercise-nombre').setValue('Propio'); await view.get('#exercise-principales input').setValue(true); await view.get('#exercise-equipamientos input').setValue(true)
  const file = view.get('#exercise-file'); Object.defineProperty(file.element, 'files', { configurable: true, value: [new File(['data'], 'image.png', { type: 'image/png' })] }); await file.trigger('change')
  await view.get('form').trigger('submit'); await flushPromises(); expect(view.get('[role="alert"]').text()).toContain('Ejercicio guardado')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch.mock.calls.filter(c => new URL(c[0]).pathname.endsWith('/ejercicios') && c[1]?.method === 'POST')).toHaveLength(1)
  expect(fetch.mock.calls.some(c => c[0].endsWith('/ejercicios/9') && c[1]?.method === 'PUT')).toBe(true)
})
it('removes a private image through its owner endpoint when saving', async () => {
  objectUrls(); const fetch = privateImageNetwork()
  const { view } = await page('/app/ejercicios/9', fetch)
  await button(view, 'Editar ejercicio').trigger('click'); await flushPromises()
  await button(view, 'Eliminar imagen').trigger('click'); await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch.mock.calls.some(c => c[0].endsWith('/imagen') && c[1]?.method === 'DELETE')).toBe(true)
})

it.each(['es', 'en'] as const)('explains load abstention and physical attribute limits in %s', async (locale) => {
  const base = network('RUTINA', false, false, true)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (new URL(url).pathname.endsWith('/propuestas-ia/jornada-automatica')) return response({
      id: 42, dias: [structuredClone(routine)], motivos: [], cargasOrientativas: {},
      revisionCargas: { 2: { estado: 'ABSTENCION', motivos: ['CONFIGURACION_NO_REGISTRADA'] } },
      contextoIndividual: { version: 'personalizacion-v4', atributosFisicos: {
        genero: { presente: true, uso: 'FUERA_DEL_MODELO_NO_INFIERE_CAPACIDAD' },
        peso: { presente: false, uso: 'SIN_MEDICION_FECHADA_VARIANTE_ASISTENCIA' }
      } }, modeloAplicado: true, minutosEstimados: 25, gruposSinCobertura: [],
      version: 'test', cantidadGenerada: 1, cantidadSolicitada: 1 })
    return base(url, init)
  })
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  i18n.global.locale.value = locale
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('.ia-load-reasons').text()).toContain(locale === 'es' ? 'configuración' : 'missing setup')
  expect(view.get('.ia-context').text()).toContain(locale === 'es' ? 'no se usa para inferir fuerza' : 'does not infer strength')
  expect(view.get('.ia-context').text()).toContain(locale === 'es' ? 'No declarado' : 'Not declared')
  expect(view.text()).not.toContain('20 kg')
  await button(view, locale === 'es' ? 'Editar' : 'Edit').trigger('click')
  await view.get('.ia-edit input[type="number"]').setValue(2)
  await view.get('.ia-edit textarea').setValue('Carga real editable')
  expect((view.get('.ia-edit textarea').element as HTMLTextAreaElement).value).toBe('Carga real editable')
})

it('translates the recovery reminder and updates only the recovery preference', async () => {
  let active = true
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    const path = new URL(url).pathname
    if (path.endsWith('/preferencias/recuperacion')) {
      if (init?.method === 'PUT') active = JSON.parse(init.body as string).activa
      return response({ activa: active })
    }
    if (path.endsWith('/no-leidas')) return response({ noLeidas: 1 })
    return response({ total: 1, pagina: 0, tamano: 20, contenido: [{
      id: 7, tipo: 'RECORDATORIO', titulo: 'Texto de respaldo', mensaje: 'Mensaje de respaldo',
      leida: false, fecha: '2026-11-18T10:00:00Z', inicioRachaRecuperacion: '2026-11-16'
    }] })
  })
  const { view } = await page('/app/notificaciones', fetch)
  const toggle = view.get('[role="switch"]')
  expect(toggle.attributes('aria-checked')).toBe('true')
  expect(view.get('.notification-item').text()).toContain('¡Recuerda recuperarte!')
  i18n.global.locale.value = 'en'
  await flushPromises()
  expect(view.get('.notification-item').text()).toContain('Remember to recover!')
  await toggle.trigger('click')
  await flushPromises()
  expect(toggle.attributes('aria-checked')).toBe('false')
  expect(view.get('.notification-badge').text()).toBe('1')
  expect(fetch.mock.calls.filter(([, init]) => init?.method === 'PUT')).toHaveLength(1)
})

it('shows server dosage in both languages and withdraws its explanation after a manual edit', async () => {
  const base = network('RUTINA', false, false, true)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    const result = await base(url, init)
    if (!url.includes('/jornada-automatica') || !result.ok) return result
    const proposal = await result.json()
    proposal.presupuestoTiempo = { criterio: 'LIMITE_MAXIMO', disponibles: 45, estimados: 12, candidatosCompatibles: 20, candidatosNoSeleccionados: 19, limiteMotor: 4 }
    proposal.dosificacion = { 2: { orden: 1, series: 2, repsMin: 8, repsMax: 12, descanso: 60, segundos: 246,
      motivos: ['PUNTO_INICIAL_SIN_EVIDENCIA_SUFICIENTE'], seleccion: ['ORDEN_RANKING_HIBRIDO'], esfuerzo: 'ESFUERZO_NO_REGISTRADO',
      historial: { estado: 'SIN_HISTORIAL', dias: 0, registros: [], series: 0, reps: 0 } } }
    return response(proposal)
  })
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('.ia-dosage').text()).toContain('Empieza con un esfuerzo que puedas controlar')
  expect(view.get('.ia-dosage').text()).toContain('Días comparables: 0')
  expect(view.get('.ia-time-explanation').text()).toContain('límite máximo')
  expect(view.get('.ia-time-explanation').text()).toContain('La sesión puede durar menos')
  expect(view.get('.ia-dosage summary').text()).toBe('Detalles de la propuesta')
  i18n.global.locale.value = 'en'; await flushPromises()
  expect(view.get('.ia-dosage').text()).toContain('Start at an effort you can control')
  i18n.global.locale.value = 'es'; await flushPromises()
  await button(view, 'Editar').trigger('click')
  await view.get('.ia-edit input[min="1"][max="50"]').setValue(3)
  expect(view.find('.ia-dosage').exists()).toBe(false)
  expect(view.text()).toContain('Editaste esta parte de la rutina')
})

it('records optional RIR zero, restores it and explicitly clears it without treating blank as zero', async () => {
  const fetch = network('RUTINA', true)
  const { view } = await page('/app/entrenar', fetch)
  await view.get('.set-form .segment-fields input').setValue(20)
  await view.get('.set-form .rir-input').setValue(0)
  await view.get('.set-form').trigger('submit'); await flushPromises()
  expect(JSON.parse(fetch.mock.calls.find(([url]) => url.endsWith('/series/1'))![1]!.body as string).rir).toBe(0)
  view.unmount()
  const restored = await page('/app/entrenar', fetch)
  expect((restored.view.get('.rir-input').element as HTMLInputElement).value).toBe('0')
  await restored.view.get('.edit-set').trigger('click')
  await restored.view.get('.rir-input').setValue('')
  await restored.view.get('.set-form').trigger('submit'); await flushPromises()
  expect(JSON.parse(fetch.mock.calls.filter(([url]) => url.endsWith('/series/1')).at(-1)![1]!.body as string).rir).toBeNull()
  i18n.global.locale.value = 'en'; await flushPromises()
  expect(restored.view.text()).toContain('0 means none; blank means unknown')
})
it('validates optional RIR as an integer and never accepts effort alone as a completed set', () => {
  const s = { repeticiones: 10, carga: null, unidad: null, duracion: null }
  for (const rir of [undefined, null, 0, 4, 10]) expect(setValid({ ...s, rir })).toBe(true)
  for (const rir of [-1, 11, 0.5]) expect(setValid({ ...s, rir })).toBe(false)
  expect(setValid({ ...s, repeticiones: null, rir: 0 })).toBe(false)
})

it.each(['REFERENCIA_REPETIDA', 'INSUFICIENTE'])('shows server RIR context %s without inventing a numeric adjustment', async state => {
  const base = network('RUTINA', false, false, true)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    const result = await base(url, init)
    if (!url.includes('/jornada-automatica') || !result.ok) return result
    const p = await result.json()
    p.dosificacion = { 2: { orden: 1, series: 2, repsMin: 8, repsMax: 12, descanso: 60, segundos: 246, motivos: [], seleccion: [], esfuerzo: 'RIR_AUTODECLARADO_REPETIDO',
      historial: { estado: 'CONSISTENTE', dias: 3, registros: [], series: 2, reps: 12 },
      rir: { estado: state, minimo: state === 'REFERENCIA_REPETIDA' ? 0 : null, maximo: state === 'REFERENCIA_REPETIDA' ? 0 : null, dias: 3, respuestas: 6, series: [], uso: 'CONTEXTO_SIN_PROGRESION_AUTOMATICA' } } }
    return response(p)
  })
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  await view.get('form').trigger('submit'); await flushPromises()
  if (state === 'REFERENCIA_REPETIDA') {
    expect(view.get('.rir-reference').text()).toContain('RIR 0–0')
    expect(view.get('.rir-reference').text()).toContain('no cambia automáticamente')
  } else expect(view.get('.rir-abstention').text()).toContain('No se realiza un ajuste')
  expect(view.get('.ia-exercise .ia-facts').text()).toContain('8–12')
})


it.each(['es', 'en'] as const)('renders actual physical evaluation, effects and abstentions in %s', async locale => {
  const base = network('RUTINA', false, false, true)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (new URL(url).pathname.endsWith('/propuestas-ia/jornada-automatica')) return response({
      id: 42, dias: [structuredClone(routine)], motivos: [], cargasOrientativas: {},
      ajustesEstatura: { 2: { es: 'Ajusta el asiento.', en: 'Adjust the seat.' }, 99: { es: 'No mostrar', en: 'Do not display' } },
      modeloAplicado: true, minutosEstimados: 23, gruposSinCobertura: [], version: 'test', cantidadGenerada: 1, cantidadSolicitada: 1,
      evaluacionFisica: { version: 'contexto-fisico-v1', fase: 'ANTES_SELECCION_Y_DOSIFICACION',
        atributos: {
          edad: { valor: 66, estado: 'VALIDO', regla: 'EXPERIENCIA_CAPACIDAD_NO_EDAD', decisionModificada: false, ejerciciosAfectados: [] },
          peso: { valor: 70, estado: 'SIN_FECHA', regla: 'PESO_ACTUAL_NO_VERIFICABLE', decisionModificada: true, ejerciciosAfectados: [2] },
          estatura: { valor: 165, estado: 'VALIDO', regla: 'ESTATURA_FUERA_RANGO_DOCUMENTADO', decisionModificada: true, ejerciciosAfectados: [99] },
          genero: { valor: 'MUJER', estado: 'VALIDO', regla: 'GENERO_NO_DETERMINA_CAPACIDAD', decisionModificada: false, ejerciciosAfectados: [] }
        }, experienciaRegistrada: 'PRINCIPIANTE', nivelConfirmado: 'INTERMEDIO', nivelAplicado: 'PRINCIPIANTE', equipoLimitado: true,
        declaraciones: [{ ejercicio: 2, experiencia: 'NO_PROBADO', estado: 'DECLARADO_NO_CERTIFICADO', ajuste: 'DESCONOCIDO' }],
        exclusiones: { 99: ['ESTATURA_FUERA_RANGO_DOCUMENTADO', 'PESO_SUPERA_LIMITE_EQUIPO'] }, seriesHistoricasConsultadas: 9, exposicionesConsultadas: 0,
        reglasDosificacion: ['PESO_ACTUAL_NO_VERIFICABLE'] }
    })
    return base(url, init)
  })
  const { view } = await page('/app/rutinas/generar-ia', fetch)
  i18n.global.locale.value = locale
  expect(view.findAll('.ia-grid select')).toHaveLength(3)
  await view.get('form').trigger('submit'); await flushPromises()
  const text = view.get('.ia-physical-evaluation').text()
  expect(text).toContain(locale === 'es' ? '66 años' : '66 years')
  expect(text).toContain('70 kg'); expect(text).toContain('165 cm')
  expect(text).toContain(locale === 'es' ? 'Mujer' : 'Woman')
  expect(text).toContain(locale === 'es' ? 'fecha verificable' : 'verifiable date')
  expect(text).toContain(locale === 'es' ? 'series y repeticiones anteriores en Press banca' : 'previous sets and reps for Press banca')
  expect(text).toContain(locale === 'es' ? 'El ajuste para tu estatura no está confirmado' : 'Fit at your height is unconfirmed')
  expect(text).toContain(locale === 'es' ? 'Peso superior al límite de usuario del equipo' : 'Weight exceeds the equipment’s user limit')
  expect(text).toContain(locale === 'es' ? 'Sin ajuste por este dato' : 'No adjustment for this detail')
  expect(view.text()).not.toMatch(/Random Forest|Spring Boot|dosificacion-v2|certificaci[oó]n|certificat|ranking|physicalContext\.|dosage\.reasons\./i)
  expect(text).toContain(locale === 'es' ? 'Nivel aplicado a esta rutina: Principiante' : 'Level used for this routine: Beginner')
  expect(view.findAll('.ia-physical-attribute')).toHaveLength(4)
  expect(view.get('.ia-exercise').text()).toContain(locale === 'es' ? 'Ajusta el asiento.' : 'Adjust the seat.')
  expect(view.text()).not.toMatch(/No mostrar|Do not display/)
})
