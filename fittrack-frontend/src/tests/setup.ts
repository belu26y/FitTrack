import { config } from '@vue/test-utils'
// Geometry and real Teleport behavior are covered by browser QA.
config.global.stubs.teleport = true
import { vi, beforeEach } from 'vitest'
Object.defineProperty(window, 'matchMedia', { writable: true, value: vi.fn(() => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() })) })
beforeEach(() => { sessionStorage.clear(); localStorage.clear(); vi.unstubAllGlobals(); vi.stubEnv('VITE_GOOGLE_CLIENT_ID', '') })

// Canvas rendering is verified by the real-browser suite; unit tests inspect data and accessible tables.
vi.mock('vue-chartjs', () => ({
  Line: { props: ['data', 'options'], template: '<canvas role="img" />' },
  Bar: { props: ['data', 'options'], template: '<canvas role="img" />' },
  Doughnut: { props: ['data', 'options'], template: '<canvas role="img" />' },
}))
