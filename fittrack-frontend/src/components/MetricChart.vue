<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import { Line, Bar, Doughnut } from 'vue-chartjs'
import { Chart as ChartJS, CategoryScale, LinearScale, PointElement, LineElement, BarElement, ArcElement, Tooltip, Legend } from 'chart.js'
ChartJS.register(CategoryScale, LinearScale, PointElement, LineElement, BarElement, ArcElement, Tooltip, Legend)
const props = defineProps<{ type: 'line' | 'bar' | 'doughnut'; labels: string[]; values: number[]; title: string; unit: string; caption?: boolean }>()
const { t, locale } = useI18n(), id = useId()
const dark = ref(document.documentElement.dataset.theme === 'dark')
let observer: MutationObserver | undefined
onMounted(() => { observer = new MutationObserver(() => { dark.value = document.documentElement.dataset.theme === 'dark' }); observer.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] }) })
onUnmounted(() => observer?.disconnect())
const data = computed(() => ({ labels: props.labels, datasets: [{ label: `${props.title} (${props.unit})`, data: props.values, borderColor: '#9868f2', backgroundColor: props.type === 'doughnut' ? ['#7943dc', '#416bf5', '#ae63ce', '#379b9f', '#da965c', '#657bba'] : '#7943dc88', borderWidth: 2, tension: 0.25 }] }))
const options = computed(() => {
  const text = dark.value ? '#e2dff2' : '#38344d', grid = dark.value ? '#343c58' : '#ddd6eb'
  return { locale: locale.value, responsive: true, maintainAspectRatio: false, animation: false as const, plugins: { legend: { display: props.type === 'doughnut', labels: { color: text } } }, scales: props.type === 'doughnut' ? {} : { x: { ticks: { color: text }, grid: { color: grid } }, y: { beginAtZero: true, ticks: { color: text, precision: props.type === 'bar' ? 0 : undefined }, grid: { color: grid } } } }
})
</script>
<template>
  <figure class="metric-chart">
    <figcaption v-if="caption">
      {{ title }} · {{ unit }}
    </figcaption>
    <div class="chart-canvas">
      <Line v-if="type === 'line'" :data="data" :options="options" role="img" :aria-label="title" :aria-describedby="id" /><Bar v-else-if="type === 'bar'" :data="data" :options="options" role="img" :aria-label="title" :aria-describedby="id" /><Doughnut v-else :data="data" :options="options" role="img" :aria-label="title" :aria-describedby="id" />
    </div><details>
      <summary>{{ t('round.chartData') }}</summary><table :id="id">
        <caption>{{ title }} ({{ unit }})</caption><tbody>
          <tr v-for="(label, i) in labels" :key="i">
            <th scope="row">
              {{ label }}
            </th><td>{{ values[i]?.toLocaleString() }}</td>
          </tr>
        </tbody>
      </table>
    </details>
  </figure>
</template>
