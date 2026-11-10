<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLayout from '../layouts/AppLayout.vue'
import { getNotifications, readNotification, readAllNotifications, type NotificationPage } from '../api/notifications'
import { useNotificationsStore } from '../stores/notifications'
const { t, te, locale } = useI18n(), store = useNotificationsStore()
const data = ref<NotificationPage>(), loading = ref(true), error = ref(false), saving = ref(false), page = ref(0)
let alive = true, sequence = 0
async function load() {
  const current = ++sequence; loading.value = true; error.value = false
  try { const value = await getNotifications(page.value); if (alive && sequence === current) data.value = value }
  catch { if (alive && sequence === current) error.value = true }
  finally { if (alive && sequence === current) loading.value = false }
}
async function read(id?: number) {
  saving.value = true; error.value = false
  try { if (id) await readNotification(id); else await readAllNotifications(); if (alive && data.value) data.value.contenido.forEach(n => { if (!id || n.id === id) n.leida = true }); await store.refresh() }
  catch { if (alive) error.value = true }
  finally { saving.value = false }
}
function turn(delta: number) { page.value += delta; void load() }
onMounted(() => { void load() }); onUnmounted(() => { alive = false; sequence++ })
</script>
<template>
  <AppLayout>
    <section class="dashboard-heading">
      <div><h1>{{ t('final.notifications') }}</h1><p>{{ t('final.notificationsIntro') }}</p></div><button v-if="store.count" class="secondary" :disabled="saving" @click="read()">
        {{ t('final.readAll') }}
      </button>
    </section>
    <p v-if="error" role="alert" class="error">
      {{ t('flow.loadError') }} <button class="text-button" @click="load">
        {{ t('ex.retry') }}
      </button>
    </p><p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p>
    <template v-else-if="data">
      <p v-if="!data.total" class="flow-panel">
        {{ t('final.noNotifications') }}
      </p><ol v-else class="notification-list">
        <li v-for="n in data.contenido" :key="n.id" class="flow-panel notification-item" :class="{ unread: !n.leida }">
          <span class="notification-symbol" aria-hidden="true">{{ ['PROGRESO', 'FRECUENCIA', 'ADHERENCIA'].includes(n.tipo) ? '↗' : n.tipo === 'RECORDATORIO' ? '◷' : 'ⓘ' }}</span><div>
            <p class="eyebrow">
              {{ te(`final.types.${n.tipo}`) ? t(`final.types.${n.tipo}`) : t('final.types.SISTEMA') }} · {{ t(n.leida ? 'final.read' : 'final.unread') }}
            </p><h2>{{ n.titulo }}</h2><p>{{ n.mensaje }}</p><time :datetime="n.fecha">{{ new Date(n.fecha).toLocaleString(locale) }}</time><div class="profile-actions">
              <button v-if="!n.leida" class="text-button" :disabled="saving" @click="read(n.id)">
                {{ t('final.markRead') }}
              </button><RouterLink v-if="n.contexto === '/app/progreso'" to="/app/progreso">{{ t('final.openContext') }}</RouterLink>
            </div>
          </div>
        </li>
      </ol><nav v-if="data.total > 20" class="exercise-pagination" :aria-label="t('ex.pagination')">
        <button class="secondary" :disabled="page === 0" @click="turn(-1)">
          {{ t('ex.previous') }}
        </button><span>{{ page + 1 }}</span><button class="secondary" :disabled="(page + 1) * 20 >= data.total" @click="turn(1)">
          {{ t('ex.next') }}
        </button>
      </nav>
    </template>
  </AppLayout>
</template>
