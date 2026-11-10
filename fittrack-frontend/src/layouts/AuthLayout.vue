<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import BrandLogo from '../components/common/BrandLogo.vue'
import PreferencesControls from '../components/common/PreferencesControls.vue'
defineProps<{ title: string; subtitle: string }>()
const { t } = useI18n()
const gymAssets = import.meta.glob<string>('../assets/brand/gym-background.webp', { eager: true, query: '?url', import: 'default' })
const gymBackground = Object.values(gymAssets)[0]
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
    <section class="access-panel" aria-labelledby="auth-title">
      <div class="card-toolbar">
        <span class="eyebrow">{{ t('login.space') }}</span><PreferencesControls />
      </div>
      <div class="form-heading">
        <h2 id="auth-title">
          {{ title }}
        </h2><p>{{ subtitle }}</p>
      </div>
      <slot />
    </section>
    <footer class="login-footer">
      {{ t('login.footer') }}
    </footer>
  </main>
</template>
