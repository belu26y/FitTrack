export const exerciseIcons = ['PECHO', 'ESPALDA', 'HOMBROS', 'BICEPS', 'TRICEPS', 'PIERNAS', 'CUADRICEPS', 'ISQUIOTIBIALES', 'GLUTEOS', 'PANTORRILLAS', 'CORE', 'CORPORAL', 'MANCUERNAS', 'BARRA', 'POLEA', 'MAQUINA', 'GENERAL'] as const
export type ExerciseIconCode = typeof exerciseIcons[number]
export function automaticIcon(muscles: (string | null)[] = [], equipment: (string | null)[] = []): ExerciseIconCode | 'ANTEBRAZOS' {
  for (const code of muscles) {
    if (code === 'ANTEBRAZOS') return code
    if (code === 'ADUCTORES' || code === 'ABDUCTORES') return 'PIERNAS'
    if (exerciseIcons.includes(code as ExerciseIconCode)) return code as ExerciseIconCode
  }
  for (const code of equipment) {
    if (code === 'SMITH') return 'MAQUINA'
    if (['CORPORAL', 'MANCUERNAS', 'BARRA', 'POLEA', 'MAQUINA'].includes(code ?? '')) return code as ExerciseIconCode
  }
  return 'GENERAL'
}
