<script setup lang="ts">
import { onUnmounted, ref, watch } from 'vue'
import { useAuthStore } from '../stores/auth'
import { localImage } from '../api/exercises'
const props = defineProps<{ src: string; alt: string }>()
const display = ref('')
let sequence = 0, objectUrl = ''
function clear() { if (objectUrl) URL.revokeObjectURL(objectUrl); objectUrl = ''; display.value = '' }
watch(() => props.src, async src => {
  const current = ++sequence; clear()
  if (!localImage(src)) { display.value = src; return }
  try { const blob = await useAuthStore().authorized<Blob>(src, { headers: { Accept: 'image/*' } }); if (sequence === current) { objectUrl = URL.createObjectURL(blob); display.value = objectUrl } }
  catch { /* The card keeps its fallback when an image is unavailable. */ }
}, { immediate: true })
onUnmounted(() => { sequence++; clear() })
</script>
<template><img v-if="display" :src="display" :alt="alt" loading="lazy" referrerpolicy="no-referrer" @error="($event.target as HTMLImageElement).hidden = true"></template>
