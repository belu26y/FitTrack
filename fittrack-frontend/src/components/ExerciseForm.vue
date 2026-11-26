<script setup lang="ts">
import { computed, nextTick, reactive, ref, onUnmounted } from 'vue'
import { useI18n } from 'vue-i18n'
import ExerciseIcon from './ExerciseIcon.vue'
import { exerciseIcons, automaticIcon } from '../types/exercise-icons'
import ExerciseImage from './ExerciseImage.vue'
import { ApiError } from '../api/client'
import { saveCatalogExercise, exerciseErrors, levels, saveExercise, uploadImage, deleteImage, localImage, type Exercise, type ExerciseInput, type Metadata } from '../api/exercises'
const props = defineProps<{ catalog: Metadata; exercise?: Exercise; globalCatalog?: boolean }>()
const emit = defineEmits<{ saved: [exercise: Exercise]; cancel: [] }>()
const { t, te } = useI18n()
const equipmentOptions = computed(() => [
  ...props.catalog.equipamientos.filter(option => option.codigo !== 'OTRO'),
  ...props.catalog.equipamientos.filter(option => option.codigo === 'OTRO'),
])
const form = reactive<ExerciseInput>({ icono: props.exercise?.iconoElegido ?? null, nombre: props.exercise?.nombre ?? '', descripcion: props.exercise?.descripcion ?? '', instrucciones: props.exercise?.instrucciones ?? '', dificultad: props.exercise?.dificultad ?? 'PRINCIPIANTE', principales: props.exercise?.principales.map(g => g.id) ?? [], secundarios: props.exercise?.secundarios.map(g => g.id) ?? [], equipamientos: props.exercise?.equipamientos.map(g => g.id) ?? [], multimedia: props.exercise?.multimedia.map(m => ({ ...m })) ?? [] })
const otherName = ref(props.exercise?.otroEquipamiento ?? '')
const otherSelected = computed(() => equipmentOptions.value.some(option => option.codigo === 'OTRO' && form.equipamientos.includes(option.id)))
const normalizeName = (value: string) => value.trim().replace(/\s+/gu, ' ')
const normalizedOther = computed(() => normalizeName(otherName.value))
const persistedId = ref(props.exercise?.id), file = ref<File>(), preview = ref(''), removeImage = ref(false)
const invalidFile = ref(false)
const imageError = ref(''), persisted = ref<Exercise>()
const resolvedIcon = computed(() => form.icono || automaticIcon(props.catalog.grupos.filter(g => form.principales.includes(g.id)).map(g => g.codigo), props.catalog.equipamientos.filter(e => form.equipamientos.includes(e.id)).map(e => e.codigo)))
const existingImage = computed(() => form.multimedia.find(m => localImage(m.recursoUrl)))
function chooseFile(event: Event) {
  const selected = (event.target as HTMLInputElement).files?.[0]
  if (preview.value) URL.revokeObjectURL(preview.value)
  preview.value = ''; file.value = undefined; error.value = ''; invalidFile.value = false
  if (!selected) return
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(selected.type) || !/\.(jpe?g|png|webp)$/i.test(selected.name) || selected.size > 5 * 1024 * 1024 || !selected.size) { invalidFile.value = true; error.value = 'round.imageInvalid'; return }
  file.value = selected; removeImage.value = false; preview.value = URL.createObjectURL(selected)
}
onUnmounted(() => { if (preview.value) URL.revokeObjectURL(preview.value) })
const feedback = ref<HTMLElement>()
async function showError(key: string) {
  error.value = key; await nextTick(); feedback.value?.focus(); feedback.value?.scrollIntoView?.({ block: 'center' })
}
const saving = ref(false), submitted = ref(false), error = ref('')
const errors = computed(() => {
  if (!submitted.value) return []
  const fields = exerciseErrors(form)
  if (otherSelected.value) {
    const name = normalizedOther.value.toLowerCase()
    const duplicate = equipmentOptions.value.some(({ codigo, nombre }) =>
      [nombre, ...(codigo ? ['es', 'en'].map(locale => t(`ex.options.${codigo}`, {}, { locale, default: nombre })) : [])]
        .some(label => normalizeName(label).toLowerCase() === name))
    if (!name || normalizedOther.value.length > 100 || /\p{Cc}/u.test(name) || duplicate) {
      fields.push('otroEquipamiento')
    }
  }
  return fields
})
function optionName(code: string | null, name: string) { return code && te(`ex.options.${code}`) ? t(`ex.options.${code}`) : name }
async function submit() {
  if (saving.value) return
  if (invalidFile.value) { await showError('round.imageInvalid'); return }
  submitted.value = true; error.value = ''; imageError.value = ''
  if (errors.value.length) { await showError(`exerciseSave.validation.${errors.value[0]}`); return }
  saving.value = true
  let saved = false
  try {
    const customEquipment = otherSelected.value ? normalizedOther.value : undefined
    const input = { ...form, nombre: form.nombre.trim(), ...(customEquipment === undefined ? {} : { otroEquipamiento: customEquipment }) }
    const value = props.globalCatalog ? await saveCatalogExercise(input, persistedId.value) : await saveExercise(input, persistedId.value)
    if (!Number.isSafeInteger(value?.id) || value.id <= 0) throw new ApiError(502, 'EJERCICIO_RESPUESTA_INVALIDA')
    persistedId.value = value.id
    if (customEquipment !== undefined && value.otroEquipamiento !== customEquipment) {
      await showError('exerciseSave.unconfirmedEquipment')
      return
    }
    persisted.value = value; saved = true
    if (file.value) {
      const media = await uploadImage(value.id, file.value)
      if (typeof media?.recursoUrl !== 'string' || !localImage(media.recursoUrl) || !media.recursoUrl.startsWith(`/api/v1/ejercicios/${value.id}/imagenes/`)) throw new ApiError(502, 'IMAGEN_RESPUESTA_INVALIDA')
      form.multimedia = [{ tipo: 'IMAGEN', recursoUrl: media.recursoUrl, descripcion: '' }, ...form.multimedia.filter(m => !localImage(m.recursoUrl))]
      value.multimedia = [...form.multimedia]
    } else if (removeImage.value) {
      await deleteImage(value.id); form.multimedia = form.multimedia.filter(m => !localImage(m.recursoUrl)); value.multimedia = [...form.multimedia]
    }
    emit('saved', value)
  }
  catch (e) {
    if (!saved && e instanceof ApiError && e.codigo === 'EQUIPAMIENTO_PERSONALIZADO_INVALIDO') {
      await showError('exerciseSave.validation.otroEquipamiento')
      return
    }
    if (saved) imageError.value = e instanceof ApiError && e.codigo === 'IMAGEN_RESPUESTA_INVALIDA' ? 'exerciseSave.invalidImageResponse' : e instanceof ApiError && e.codigo === 'IMAGEN_DIMENSIONES' ? 'final.imageDimensions' : e instanceof ApiError && e.codigo === 'IMAGEN_ALMACENAMIENTO' ? 'final.imageStorage' : e instanceof ApiError && e.status === 413 ? 'final.imageSize' : e instanceof ApiError && e.status === 400 ? 'final.imageFormat' : e instanceof ApiError && e.status === 404 ? 'final.imageUnavailable' : 'final.imageConnection'
    await showError(saved ? 'round.imagePartial' : e instanceof ApiError && e.codigo === 'EJERCICIO_RESPUESTA_INVALIDA' ? 'exerciseSave.invalidResponse' : e instanceof ApiError && e.status === 409 ? 'ex.duplicate' : e instanceof ApiError && e.status === 400 ? 'ex.invalid' : e instanceof ApiError && e.status === 404 ? 'ex.notFound' : e instanceof ApiError && e.status >= 500 ? 'exerciseSave.serverError' : 'exerciseSave.networkError') }
  finally { saving.value = false }
}
</script>
<template>
  <form class="profile-form exercise-form" novalidate :aria-busy="saving" @submit.prevent="submit">
    <p v-if="error" ref="feedback" class="error" role="alert" tabindex="-1">
      {{ t(error) }} <span v-if="imageError">{{ t(imageError) }}</span>
    </p><div v-if="persisted && imageError" class="image-recovery">
      <RouterLink :to="`/app/ejercicios/${persisted.id}`">{{ t('final.viewSavedExercise') }}</RouterLink><button class="secondary" type="button" @click="emit('saved', persisted!)">
        {{ t('final.continueWithoutImage') }}
      </button>
    </div>
    <fieldset :disabled="saving">
      <legend>{{ t(exercise ? 'ex.edit' : 'ex.create') }}</legend>
      <p class="profile-note">
        {{ t('ex.required') }}
      </p>
      <div class="profile-grid">
        <div v-for="field in (['nombre', 'descripcion', 'instrucciones'] as const)" :key="field" class="profile-field">
          <label :for="`exercise-${field}`">{{ t(`ex.${field}`) }}</label>
          <input v-if="field === 'nombre'" id="exercise-nombre" v-model="form.nombre" maxlength="150" required :aria-invalid="errors.includes(field)" :aria-describedby="errors.includes(field) ? `error-${field}` : undefined">
          <textarea v-else :id="`exercise-${field}`" v-model="form[field]" :maxlength="field === 'descripcion' ? 4000 : 8000" rows="4" :aria-invalid="errors.includes(field)" :aria-describedby="errors.includes(field) ? `error-${field}` : undefined" />
          <small v-if="errors.includes(field)" :id="`error-${field}`" class="error">{{ t('ex.invalid') }}</small>
        </div>
        <div class="profile-field">
          <label for="exercise-dificultad">{{ t('ex.difficulty') }}</label>
          <select id="exercise-dificultad" v-model="form.dificultad" required>
            <option v-for="level in levels" :key="level" :value="level">
              {{ t(`ex.levels.${level}`) }}
            </option>
          </select>
        </div>
      </div>
      <fieldset v-for="kind in (['principales', 'secundarios', 'equipamientos'] as const)" :id="`exercise-${kind}`" :key="kind" tabindex="-1" :aria-describedby="errors.includes(kind) ? `error-${kind}` : undefined">
        <legend>{{ t(`ex.${kind}`) }}</legend>
        <div class="goal-choices">
          <label v-for="option in (kind === 'equipamientos' ? equipmentOptions : catalog.grupos)" :key="option.id" class="goal-choice" :class="{ selected: form[kind].includes(option.id) }">
            <input v-model="form[kind]" type="checkbox" :value="option.id" :disabled="kind === 'secundarios' && form.principales.includes(option.id) || kind === 'principales' && form.secundarios.includes(option.id)">
            {{ optionName(option.codigo, option.nombre) }}
          </label>
        </div>
        <Transition name="other-equipment">
          <div v-if="kind === 'equipamientos' && otherSelected" class="profile-field other-equipment">
            <label for="exercise-other-equipment">{{ t('ex.otherEquipmentName') }}</label>
            <input
              id="exercise-other-equipment" v-model="otherName" :placeholder="t('ex.otherEquipmentPlaceholder')"
              maxlength="100" required :aria-invalid="errors.includes('otroEquipamiento')"
              :aria-describedby="errors.includes('otroEquipamiento') ? 'error-other-equipment' : undefined"
            >
            <small v-if="errors.includes('otroEquipamiento')" id="error-other-equipment" class="error">
              {{ t('exerciseSave.validation.otroEquipamiento') }}
            </small>
          </div>
        </Transition>
        <p v-if="errors.includes(kind)" :id="`error-${kind}`" class="error">
          {{ t('ex.selectionError') }}
        </p>
      </fieldset>
      <fieldset id="exercise-icon">
        <legend>{{ t('final.representation') }}</legend><div class="icon-choices">
          <label class="icon-choice"><input v-model="form.icono" type="radio" name="exercise-icon" :value="null"><ExerciseIcon :code="resolvedIcon" /><span>{{ t('final.automaticIcon') }}</span></label><label v-for="code in exerciseIcons" :key="code" class="icon-choice" :class="{ selected: form.icono === code }"><input v-model="form.icono" type="radio" name="exercise-icon" :value="code"><ExerciseIcon :code="code" /><span>{{ t(`final.icons.${code}`) }}</span></label>
        </div>
      </fieldset>
      <fieldset id="exercise-multimedia" tabindex="-1">
        <legend>{{ t('ex.multimedia') }}</legend><p class="profile-note">
          {{ t('ex.mediaHelp') }}
        </p>
        <template v-if="!globalCatalog">
          <label for="exercise-file">{{ t('round.selectImage') }}</label><input id="exercise-file" type="file" accept="image/jpeg,image/png,image/webp" @change="chooseFile"><p>{{ t('round.imageHelp') }}</p><img v-if="preview" class="upload-preview" :src="preview" :alt="`${t('round.preview')}: ${form.nombre || t('ex.create')}`"><div v-else-if="existingImage && !removeImage">
            <ExerciseImage class="upload-preview" :src="existingImage.recursoUrl" :alt="`${t('round.preview')}: ${form.nombre || t('ex.create')}`" /><button type="button" class="text-button" @click="removeImage = true">
              {{ t('round.removeImage') }}
            </button>
          </div><p v-if="removeImage" role="status">
            {{ t('round.imageWillRemove') }}
          </p>
        </template>
        <details class="tech-resources">
          <summary>{{ t('final.techResources') }}</summary><p>{{ t('final.techHelp') }}</p><div v-for="(media, index) in form.multimedia.filter(m => !localImage(m.recursoUrl))" :key="index" class="exercise-media-input">
            <label :for="`media-type-${index}`">{{ t('ex.type') }}</label>
            <select :id="`media-type-${index}`" v-model="media.tipo">
              <option value="IMAGEN">
                {{ t('ex.image') }}
              </option><option value="VIDEO">
                {{ t('blocking.video') }}
              </option><option value="GIF">
                GIF
              </option>
            </select>
            <label :for="`media-url-${index}`">URL</label><input :id="`media-url-${index}`" v-model="media.recursoUrl" type="url" maxlength="500" placeholder="https://…" required>
            <label :for="`media-description-${index}`">{{ t('ex.alt') }}</label><input :id="`media-description-${index}`" v-model="media.descripcion" maxlength="250">
            <button type="button" class="secondary" :aria-label="`${t('ex.remove')} ${index + 1}`" @click="form.multimedia.splice(form.multimedia.indexOf(media), 1)">
              {{ t('ex.remove') }}
            </button>
          </div>
          <button v-if="form.multimedia.length < 8" type="button" class="secondary" @click="form.multimedia.push({ tipo: 'IMAGEN', recursoUrl: '', descripcion: '' })">
            {{ t('final.addReference') }}
          </button>
        </details><p v-if="errors.includes('multimedia')" class="error" role="alert">
          {{ t('ex.mediaHelp') }}
        </p>
      </fieldset>
      <div class="profile-actions">
        <button class="primary" type="submit" :aria-busy="saving" :disabled="saving">
          {{ t(saving ? 'ex.saving' : 'ex.save') }}
        </button><button type="button" class="secondary" @click="emit('cancel')">
          {{ t('ex.cancel') }}
        </button>
      </div>
    </fieldset>
  </form>
</template>

<style scoped>
.other-equipment { margin-top: .85rem; }
@media (prefers-reduced-motion: no-preference) {
  .other-equipment-enter-active, .other-equipment-leave-active { transition: opacity .15s ease; }
  .other-equipment-enter-from, .other-equipment-leave-to { opacity: 0; }
}
</style>
