import { vi, beforeEach } from 'vitest'
Object.defineProperty(window, 'matchMedia', { writable: true, value: vi.fn(() => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() })) })
beforeEach(() => { sessionStorage.clear(); localStorage.clear(); vi.unstubAllGlobals() })
