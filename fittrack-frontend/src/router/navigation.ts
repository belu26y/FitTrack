// Routes are flat, so RouterLink record ancestry cannot identify every section.
export function navigationSection(path: string): string | undefined {
  const current = path.replace(/\/+$/, '')
  if (current === '/app') return '/app'
  for (const section of ['rutinas', 'ejercicios', 'entrenar', 'entrenamientos', 'progreso', 'notificaciones', 'perfil']) {
    const root = `/app/${section}`
    if (current === root || current.startsWith(`${root}/`)) return section === 'entrenamientos' ? '/app/entrenar' : root
  }
}
