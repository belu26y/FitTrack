import { shallowRef } from 'vue'
import { defineStore } from 'pinia'

export const useWorkoutRest = defineStore('workout-rest', () => {
  const countdown = shallowRef<{
    owner: number | undefined
    session: number
    duration: number
    deadline: number | null
    paused: number
  }>()
  return { countdown }
})
