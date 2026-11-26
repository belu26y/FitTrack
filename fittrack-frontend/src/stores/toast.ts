import { ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { useAuthStore } from './auth'

export const useToastStore = defineStore('toast', () => {
  const auth = useAuthStore()
  const message = ref('')
  let timer: ReturnType<typeof setTimeout> | undefined
  function clear() { clearTimeout(timer); timer = undefined; message.value = '' }
  function show(key: string, duration = 4000) {
    if (message.value === key) return
    clear()
    message.value = key
    timer = setTimeout(clear, duration)
  }
  watch(() => auth.user?.idUsuario, clear, { flush: 'sync' })
  return { message, show, clear }
})
