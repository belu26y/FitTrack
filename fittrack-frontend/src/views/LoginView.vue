<script setup lang="ts">
import { ref } from 'vue'
import BrandLogo from '../components/common/BrandLogo.vue'
import PreferencesControls from '../components/common/PreferencesControls.vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
const gymAssets = import.meta.glob<string>('../assets/brand/gym-background.webp', { eager: true, query: '?url', import: 'default' })
const gymBackground = Object.values(gymAssets)[0]
const { t } = useI18n()
const router = useRouter()
const auth = useAuthStore()
const correo = ref('')
const contrasena = ref('')
const visible = ref(false)
const validation = ref('')
async function submit() {
  if (auth.loading) return
  validation.value = ''
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(correo.value.trim()) || correo.value.trim().length > 150 || !contrasena.value || contrasena.value.length > 256) { validation.value = 'errors.validation'; return }
  try {
    await auth.login({ correo: correo.value.trim(), contrasena: contrasena.value, dispositivo: 'FitTrack Web' })
    contrasena.value = ''
    if (auth.authenticated) await router.replace('/app')
  } catch { contrasena.value = '' }
}
</script>
<template>
  <main id="main" class="login-layout">
    <section class="manifesto" :style="gymBackground ? { '--gym-image': `url(${gymBackground})` } : undefined">
      <BrandLogo class="hero-brand" />
      <p class="eyebrow">
        {{ t('login.eyebrow') }}
      </p><h1>{{ t('login.headline') }} <span>{{ t('login.headlineAccent') }}</span></h1><p class="intro">
        {{ t('login.intro') }}
      </p>
      <div class="track-art" aria-hidden="true">
        <div></div><div></div><div></div>
      </div>
      <div class="manifesto-foot">
        <span class="small-line"></span><p>{{ t('login.manifesto') }}</p>
      </div>
    </section>
    <section class="access-panel" aria-labelledby="login-title">
      <div class="card-toolbar">
        <span class="eyebrow">{{ t('login.space') }}</span><PreferencesControls />
      </div>
      <div class="form-heading">
        <h2 id="login-title">
          {{ t('login.welcome') }}
        </h2><p>{{ t('login.subtitle') }}</p>
      </div>
      <form novalidate :aria-busy="auth.loading" @submit.prevent="submit">
        <label for="correo">{{ t('login.email') }}</label><input id="correo" v-model="correo" name="correo" type="email" autocomplete="username" inputmode="email" maxlength="150" required :disabled="auth.loading" :aria-invalid="!!validation" :aria-describedby="validation || auth.error ? 'auth-error' : undefined" :placeholder="t('login.emailPlaceholder')">
        <label for="contrasena">{{ t('login.password') }}</label><div class="password-field">
          <input id="contrasena" v-model="contrasena" name="contrasena" :type="visible ? 'text' : 'password'" autocomplete="current-password" maxlength="256" required :disabled="auth.loading" :aria-invalid="!!validation" :aria-describedby="validation || auth.error ? 'auth-error' : undefined"><button type="button" :aria-pressed="visible" :disabled="auth.loading" @click="visible = !visible">
            {{ t(visible ? 'login.hide' : 'login.show') }}
          </button>
        </div>
        <p v-if="validation || auth.error" id="auth-error" class="error" role="alert">
          {{ t(validation || auth.error) }}
        </p>
        <button class="primary submit" type="submit" :disabled="auth.loading">
          {{ t(auth.loading ? 'login.submitting' : 'login.submit') }}<span aria-hidden="true">↗</span>
        </button>
      </form>
      <div class="divider">
        <span>{{ t('login.or') }}</span>
      </div><button class="google" disabled>
        {{ t('login.google') }}<span class="badge">{{ t('common.soon') }}</span>
      </button><p class="session-note">
        {{ t('login.sessionNote') }}
      </p>
    </section><footer class="login-footer">
      {{ t('login.footer') }}
    </footer>
  </main>
</template>
