import { ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { useAuthStore } from './auth'
import { unreadCount } from '../api/notifications'
export const useNotificationsStore = defineStore('notifications', () => {
  const count = ref(0), auth = useAuthStore()
  let sequence = 0
  async function refresh() {
    const current = ++sequence, user = auth.user?.idUsuario
    if (!user) { count.value = 0; return }
    try { const value = await unreadCount(); if (current === sequence && user === auth.user?.idUsuario) count.value = Number.isInteger(value.noLeidas) && value.noLeidas >= 0 ? value.noLeidas : 0 }
    catch { if (current === sequence) count.value = 0 }
  }
  watch(() => auth.user?.idUsuario, () => { count.value = 0; void refresh() }, { immediate: true, flush: 'sync' })
  return { count, refresh }
})
