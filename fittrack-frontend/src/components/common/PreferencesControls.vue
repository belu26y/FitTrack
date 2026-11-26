<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, useId, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { usePreferencesStore, type Theme } from '../../stores/preferences'
defineProps<{ showLabel?: boolean; settingsLink?: boolean }>()
const position = ref({ left: '12px', top: '12px' })
async function place() {
  await nextTick()
  if (!open.value || !trigger.value || !panel.value) return
  const anchor = trigger.value.getBoundingClientRect(), box = panel.value.getBoundingClientRect()
  const left = Math.max(12, Math.min(anchor.left, window.innerWidth - box.width - 12))
  const below = anchor.bottom + 10
  const top = Math.max(12, Math.min(below + box.height <= window.innerHeight - 12 ? below : anchor.top - box.height - 10, window.innerHeight - box.height - 12))
  position.value = { left: `${left}px`, top: `${top}px` }
}
const preferences = usePreferencesStore()
const { t, locale } = useI18n()
const open = ref(false)
const root = ref<HTMLElement | null>(null)
const trigger = ref<HTMLButtonElement | null>(null)
const panel = ref<HTMLElement | null>(null)
const id = useId()
const languages = ['es', 'en'] as const
const themes: Theme[] = ['light', 'dark', 'system']
async function toggle() {
  open.value = !open.value
  if (open.value) {
    await place()
    panel.value?.querySelector<HTMLButtonElement>('[aria-pressed="true"]')?.focus()
  }
}
function outside(event: Event) {
  if (event.target instanceof Node && !root.value?.contains(event.target) && !panel.value?.contains(event.target)) open.value = false
}
function escape(event: KeyboardEvent) {
  if (event.key === 'Escape' && open.value) {
    event.preventDefault()
    open.value = false
    trigger.value?.focus()
  }
}
onMounted(() => {
  document.addEventListener('pointerdown', outside)
  document.addEventListener('focusin', outside)
  document.addEventListener('keydown', escape)
  window.addEventListener('resize', place)
  window.addEventListener('scroll', place, true)
})
onUnmounted(() => {
  document.removeEventListener('pointerdown', outside)
  document.removeEventListener('focusin', outside)
  document.removeEventListener('keydown', escape)
  window.removeEventListener('resize', place)
  window.removeEventListener('scroll', place, true)
})
watch(locale, () => { if (open.value) void place() })
</script>
<template>
  <div ref="root" class="preferences">
    <button ref="trigger" type="button" class="preferences-trigger" :class="{ 'with-label': showLabel }" :aria-label="t('preferences.title')" :aria-expanded="open" :aria-controls="id" @click="toggle">
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true"><path d="M4 7h6m4 0h6M4 17h10m4 0h2"></path><circle cx="12" cy="7" r="2"></circle><circle cx="16" cy="17" r="2"></circle></svg><span v-if="showLabel" class="preferences-label">{{ t('preferences.title') }}</span>
    </button>
    <Teleport to="body">
      <section v-if="open" :id="id" ref="panel" :style="position" class="preferences-popover" :aria-labelledby="`${id}-title`">
        <h3 :id="`${id}-title`">
          {{ t('preferences.title') }}
        </h3>
        <fieldset>
          <legend>{{ t('preferences.language') }}</legend>
          <div class="segmented">
            <button v-for="language in languages" :key="language" type="button" :aria-pressed="locale === language" :aria-label="t(`preferences.${language}`)" @click="locale = language">
              {{ t(`preferences.${language}Short`) }}
            </button>
          </div>
        </fieldset>
        <fieldset>
          <legend>{{ t('preferences.appearance') }}</legend>
          <div class="segmented">
            <button v-for="theme in themes" :key="theme" type="button" :aria-pressed="preferences.theme === theme" @click="preferences.theme = theme">
              {{ t(`preferences.${theme}`) }}
            </button>
          </div>
        </fieldset>
        <RouterLink v-if="settingsLink" class="text-button settings-link" to="/app/preferencias" @click="open = false">
          {{ t('preferences.manage') }}
        </RouterLink>
      </section>
    </Teleport>
  </div>
</template>

<style scoped>
.settings-link { display: inline-block; margin-top: 1rem; }
</style>
