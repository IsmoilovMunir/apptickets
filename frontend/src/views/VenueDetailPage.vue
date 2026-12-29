<template>
  <section class="venue">
    <RouterLink to="/admin/venues" class="venue-back"><i class="bi bi-arrow-left"></i> К площадкам</RouterLink>
    <p v-if="error" class="venue-alert">{{ error }}</p>
    <div v-else-if="loading && !venue" class="venue-empty">Загружаем площадку…</div>

    <template v-else-if="venue">
      <header class="venue__header">
        <div>
          <p>Площадка</p>
          <h1>{{ venue.name }}</h1>
          <span>{{ place || 'Адрес не указан' }}</span>
        </div>
        <button type="button" class="venue-btn venue-btn--ghost" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
      </header>

      <p v-if="!live" class="venue-note">Карточка собрана из мероприятий и схем. Справочник площадок откроется после перезапуска backend в IntelliJ.</p>

      <div class="venue-layout">
        <section class="venue-card">
          <h2>Адрес и карта</h2>
          <dl class="venue-facts">
            <div><dt>Город</dt><dd>{{ venue.city || '—' }}</dd></div>
            <div><dt>Адрес</dt><dd>{{ venue.address || '—' }}</dd></div>
            <div><dt>Координаты</dt><dd>{{ coords }}</dd></div>
            <div><dt>Описание</dt><dd>{{ venue.description || '—' }}</dd></div>
          </dl>
          <YandexMap v-if="venue.lat != null && venue.lon != null" :lat="venue.lat" :lon="venue.lon" :address="place" />
          <p v-else class="venue-muted">Координаты не указаны, карта появится после их заполнения.</p>
        </section>

        <section class="venue-card">
          <h2>Мероприятия</h2>
          <p v-if="venue.events.length === 0" class="venue-muted">На этой площадке пока нет мероприятий. Выберите её при создании мероприятия.</p>
          <ul v-else class="venue-list">
            <li v-for="event in venue.events" :key="event.id">
              <RouterLink :to="`/admin/concerts/${event.id}`">{{ event.title }}</RouterLink>
              <span>{{ event.published ? 'На сайте' : 'Скрыто' }}</span>
            </li>
          </ul>
        </section>

        <section class="venue-card">
          <h2>Схемы зала</h2>
          <p v-if="venue.schemes.length === 0" class="venue-muted">К площадке ещё не привязана схема. Укажите площадку в библиотеке схем.</p>
          <ul v-else class="venue-list">
            <li v-for="scheme in venue.schemes" :key="scheme.id">
              <RouterLink to="/admin/schemes">{{ scheme.name }}</RouterLink>
              <span>{{ scheme.seatsCount }} мест · {{ statusLabel(scheme.status) }}</span>
            </li>
          </ul>
        </section>
      </div>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { RouterLink, useRoute } from 'vue-router';
import YandexMap from '../components/YandexMap.vue';
import { loadVenueDetail } from '../services/venues';
import type { VenueDetail } from '../types';
import { venueAddress } from '../utils/venue';

const route = useRoute();
const venue = ref<VenueDetail | null>(null);
const loading = ref(false);
const live = ref(true);
const error = ref('');

const place = computed(() => (venue.value ? venueAddress(venue.value) : ''));
const coords = computed(() => {
  if (!venue.value || venue.value.lat == null || venue.value.lon == null) return 'Не указаны';
  return `${venue.value.lat}, ${venue.value.lon}`;
});

const statusLabel = (status: string) =>
  ({ DRAFT: 'Черновик', PUBLISHED: 'Опубликована', ARCHIVED: 'В архиве' }[status] || status);

const load = async () => {
  const id = Number(route.params.id);
  loading.value = true;
  error.value = '';
  try {
    const result = await loadVenueDetail(id);
    venue.value = result.venue;
    live.value = result.live;
  } catch {
    venue.value = null;
    error.value = 'Площадка не найдена';
  } finally {
    loading.value = false;
  }
};

onMounted(load);
watch(() => route.params.id, load);
</script>

<style scoped>
.venue { --lime: #dbff06; --ink: #0b0b0b; padding: 28px 32px 48px; color: #141414; }
.venue-back { display: inline-flex; align-items: center; gap: 6px; margin-bottom: 16px; color: #141414; font-weight: 600; text-decoration: none; }
.venue__header { display: flex; flex-wrap: wrap; justify-content: space-between; gap: 16px; margin-bottom: 16px; }
.venue__header p { margin: 0 0 4px; color: #6d716a; }
.venue__header h1 { margin: 0 0 6px; font-size: 1.7rem; }
.venue__header span { color: #6d716a; }
.venue-layout { display: grid; grid-template-columns: 1.2fr 1fr; gap: 14px; }
.venue-card { padding: 18px; border: 1px solid #e5e6e0; border-radius: 18px; background: #fff; }
.venue-card:first-child { grid-row: span 2; }
.venue-card h2 { margin: 0 0 12px; font-size: 1.05rem; }
.venue-facts { display: grid; gap: 10px; margin: 0 0 14px; }
.venue-facts dt { color: #74786f; font-size: 0.76rem; font-weight: 600; }
.venue-facts dd { margin: 2px 0 0; }
.venue-list { display: grid; gap: 10px; margin: 0; padding: 0; list-style: none; }
.venue-list li { display: flex; justify-content: space-between; gap: 12px; }
.venue-list a { color: #141414; font-weight: 600; text-decoration: none; }
.venue-list span, .venue-muted, .venue-note { color: #6d716a; }
.venue-note, .venue-alert { margin: 0 0 14px; padding: 12px 16px; border-radius: 14px; background: #f7fbd9; }
.venue-alert { background: #fff4f3; color: #9f231b; }
.venue-btn { display: inline-flex; align-items: center; gap: 7px; min-height: 42px; padding: 0 16px; border: 1px solid #dedfd9; border-radius: 12px; background: #fff; font-weight: 600; cursor: pointer; }
.venue-btn:hover:not(:disabled) { border-color: var(--lime); background: var(--lime); }
.venue-empty { padding: 32px; text-align: center; color: #6d716a; }
.is-spinning { animation: venue-spin 0.8s linear infinite; }
@keyframes venue-spin { to { transform: rotate(360deg); } }
@media (max-width: 900px) {
  .venue-layout { grid-template-columns: 1fr; }
  .venue-card:first-child { grid-row: auto; }
}
@media (max-width: 767px) {
  .venue { padding: 18px 14px 36px; }
}
</style>
