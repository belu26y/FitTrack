import { computed, ref, watch } from 'vue'
import { defineStore } from 'pinia'
import { useAuthStore } from './auth'
import { getProfile, profileGenders, putProfile } from '../api/profile'
import type { Profile, ProfileInput } from '../types/profile'
export const useProfileStore = defineStore('profile', () => {
  const auth = useAuthStore()
  const profile = ref<Profile | null>(null)
  const completeForWeb = computed(() => !!profile.value?.perfilCompleto && profileGenders.includes(profile.value.genero ?? ''))
  const loading = ref(false)
  const saving = ref(false)
  const error = ref(false)
  const deferred = ref(false)
  let generation = 0
  let pending: Promise<void> | null = null
  function reset() {
    generation++; profile.value = null; error.value = false; deferred.value = false
    loading.value = false; saving.value = false; pending = null
  }
  watch(() => auth.user?.idUsuario, reset, { flush: 'sync' })
  function load(): Promise<void> {
    if (pending) return pending
    const current = generation
    loading.value = true; error.value = false
    pending = (async () => {
      try { const result = await getProfile(); if (current === generation) profile.value = result }
      catch { if (current === generation) error.value = true }
      finally { if (current === generation) { loading.value = false; pending = null } }
    })()
    return pending
  }
  async function save(input: ProfileInput) {
    const current = generation
    saving.value = true
    try {
      const result = await putProfile(input)
      if (current === generation) { profile.value = result; deferred.value = false }
      return current === generation ? result : null
    } finally { if (current === generation) saving.value = false }
  }
  return { profile, completeForWeb, loading, saving, error, deferred, load, save }
})
