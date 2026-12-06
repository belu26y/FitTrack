<script setup lang="ts">
import { vQuantity } from './quantity'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import type { LoadContext, LoadConvention } from '../api/training'

const props = defineProps<{ equipment: string }>()
const context = defineModel<LoadContext | null>()
const { t, te } = useI18n()
const equipmentTypes = computed(() => props.equipment.split(',').filter(Boolean))
const conventions = computed<LoadConvention[]>(() => context.value?.equipo === 'CORPORAL'
  ? ['CORPORAL'] : context.value?.equipo === 'MANCUERNAS' ? ['TOTAL', 'POR_MANCUERNA', 'POR_LADO'] : ['TOTAL', 'POR_LADO'])
const equipmentName = (code: string) => te('ex.options.' + code) ? t('ex.options.' + code) : code

function chooseEquipment() {
  if (!context.value) return
  context.value = { equipo: context.value.equipo, convencion: context.value.equipo === 'CORPORAL' ? 'CORPORAL' : '',
    identificacion: null, configuracion: '', asistenciaKg: null, pesoCorporalKg: null }
}
</script>

<template>
  <details class="load-context">
    <summary>{{ t('loadContext.title') }}<span v-if="context"> · {{ t('loadContext.included') }}</span></summary>
    <p>{{ t('loadContext.help') }}</p>
    <button
      v-if="!context" type="button" class="secondary"
      @click="context = { equipo: '', identificacion: null, configuracion: '', convencion: '', asistenciaKg: null, pesoCorporalKg: null }"
    >
      {{ t('loadContext.add') }}
    </button>
    <template v-else>
      <div class="training-inputs">
        <label>{{ t('loadContext.equipment') }}
          <select v-model="context.equipo" @change="chooseEquipment">
            <option value="" disabled>{{ t('profile.choose') }}</option>
            <option v-for="code in equipmentTypes" :key="code" :value="code">{{ equipmentName(code) }}</option>
          </select>
        </label>
        <template v-if="context.equipo">
          <label>{{ t('loadContext.convention') }}
            <select v-model="context.convencion">
              <option value="" disabled>{{ t('profile.choose') }}</option>
              <option v-for="code in conventions" :key="code" :value="code">{{ t('loadContext.conventions.' + code) }}</option>
            </select>
          </label>
          <label v-if="context.equipo !== 'CORPORAL'">{{ t('loadContext.identifier') }}
            <input v-model="context.identificacion" maxlength="80">
          </label>
          <label>{{ t('loadContext.configuration') }}
            <input v-model="context.configuracion" maxlength="120">
          </label>
          <template v-if="context.equipo === 'CORPORAL'">
            <label>{{ t('loadContext.assistance') }}
              <input v-model.number="context.asistenciaKg" v-quantity type="text" inputmode="decimal" min="0" max="999999.99" step="0.01">
            </label>
            <label>{{ t('loadContext.bodyWeight') }}
              <input v-model.number="context.pesoCorporalKg" v-quantity type="text" inputmode="decimal" min="0.01" max="500" step="0.01">
            </label>
          </template>
        </template>
      </div>
      <button type="button" class="text-button" @click="context = null">
        {{ t('loadContext.remove') }}
      </button>
    </template>
  </details>
</template>
