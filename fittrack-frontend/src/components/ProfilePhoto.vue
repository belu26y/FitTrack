<script setup lang="ts">
import { onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '../stores/auth'

defineProps<{ initials: string; editable?: boolean }>()
const { t } = useI18n(), auth = useAuthStore()
const photo = ref(''), preview = ref(''), file = ref<File>(), busy = ref(false), error = ref(false)
const endpoint = '/api/v1/perfil/foto'
let revision = 0

function clearPreview() {
  if (preview.value) URL.revokeObjectURL(preview.value)
  preview.value = ''
  file.value = undefined
}
function clearPhoto() {
  if (photo.value) URL.revokeObjectURL(photo.value)
  photo.value = ''
}
async function load() {
  const current = ++revision
  if (!auth.user) return
  const blob = await auth.authorized<Blob | undefined>(endpoint)
  if (current !== revision) return
  clearPhoto()
  if (blob instanceof Blob && blob.type === 'image/jpeg') photo.value = URL.createObjectURL(blob)
}
function select(event: Event) {
  const input = event.target as HTMLInputElement
  const selected = input.files?.[0]
  input.value = ''
  clearPreview()
  error.value = false
  if (!selected) return
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(selected.type) || selected.size > 5 * 1024 * 1024) {
    error.value = true
    return
  }
  file.value = selected
  preview.value = URL.createObjectURL(selected)
}
async function change(remove = false) {
  if (busy.value || (!remove && !file.value)) return
  const current = revision, selected = file.value
  busy.value = true
  error.value = false
  try {
    if (remove) {
      await auth.authorized(endpoint, { method: 'DELETE' })
    } else {
      let upload: Blob = selected!
      if (upload.type === 'image/webp') {
        const header = new TextDecoder('ascii').decode(await upload.slice(0, 12).arrayBuffer())
        if (!header.startsWith('RIFF') || !header.endsWith('WEBP')) throw new Error('Invalid WebP')
        const bitmap = await createImageBitmap(upload)
        try {
          if (bitmap.width > 4096 || bitmap.height > 4096 || bitmap.width * bitmap.height > 12_000_000)
            throw new Error('Image dimensions are too large')
          const scale = Math.min(1, 256 / Math.max(bitmap.width, bitmap.height))
          const canvas = document.createElement('canvas')
          canvas.width = Math.max(1, Math.round(bitmap.width * scale))
          canvas.height = Math.max(1, Math.round(bitmap.height * scale))
          const context = canvas.getContext('2d')
          if (!context) throw new Error('Canvas unavailable')
          context.fillStyle = '#fff'
          context.fillRect(0, 0, canvas.width, canvas.height)
          context.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
          upload = await new Promise<Blob>((resolve, reject) => canvas.toBlob(value => {
            if (value) resolve(value)
            else reject(new Error('Image conversion failed'))
          }, 'image/jpeg', 0.9))
        } finally { bitmap.close() }
      }
      if (current !== revision) return
      const body = new FormData()
      body.append('archivo', upload)
      await auth.authorized(endpoint, { method: 'PUT', body })
    }
    if (current !== revision) return
    clearPreview()
    await load()
  } catch { if (current === revision) error.value = true }
  finally { busy.value = false }
}
watch(() => auth.user?.idUsuario, () => {
  clearPhoto()
  clearPreview()
  void load().catch(() => undefined)
}, { immediate: true })
onUnmounted(() => { revision++; clearPhoto(); clearPreview() })
</script>

<template>
  <div class="profile-photo">
    <div class="avatar-fallback">
      <img v-if="preview || photo" :src="preview || photo" :alt="t('photo.title')">
      <span v-else aria-hidden="true">{{ initials }}</span>
    </div>
    <div v-if="editable" class="profile-actions">
      <label>
        {{ t('photo.title') }}
        <input type="file" accept="image/jpeg,image/png,image/webp" :disabled="busy" @change="select">
      </label>
      <button v-if="file" type="button" class="primary" :disabled="busy" @click="change()">{{ t('photo.save') }}</button>
      <button v-if="photo" type="button" class="secondary" :disabled="busy" @click="change(true)">{{ t('photo.remove') }}</button>
    </div>
    <p v-if="error" role="alert" class="error">{{ t('photo.error') }}</p>
  </div>
</template>

<style scoped>
.avatar-fallback { overflow: hidden; }
.avatar-fallback img { width: 100%; height: 100%; object-fit: cover; }
</style>
