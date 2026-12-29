<template>
  <section class="events-page">
    <header class="events-page__header">
      <div>
        <h1>{{ isOrganizer ? 'Мои мероприятия' : organizerPreview ? `Мероприятия: ${organizerPreview.name}` : 'Мероприятия' }}</h1>
        <p>Откройте мероприятие, чтобы изменить описание, настройки, схему и цены.</p>
      </div>
      <div class="events-page__actions">
        <button type="button" class="events-btn events-btn--ghost" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
        <RouterLink to="/admin/concerts/new" class="events-btn events-btn--primary">
          <i class="bi bi-plus-lg"></i>
          Создать мероприятие
        </RouterLink>
      </div>
    </header>

    <div v-if="error" class="events-alert events-alert--error">
      <i class="bi bi-exclamation-triangle"></i>
      <span>{{ error }}</span>
    </div>
    <div v-if="notice" class="events-alert events-alert--success">
      <i class="bi bi-check-circle"></i>
      <span>{{ notice }}</span>
    </div>

    <div class="events-toolbar">
      <div class="events-tabs" role="tablist" aria-label="Фильтр мероприятий">
        <button
          v-for="filter in filters"
          :key="filter.key"
          type="button"
          role="tab"
          class="events-tabs__item"
          :class="{ 'is-active': activeFilter === filter.key }"
          :aria-selected="activeFilter === filter.key"
          @click="setFilter(filter.key)"
        >
          {{ filter.label }}
          <span>{{ filter.count }}</span>
        </button>
      </div>

      <div class="events-toolbar__controls">
        <label class="events-search">
          <i class="bi bi-search"></i>
          <input v-model="search" type="search" placeholder="Название, площадка или адрес" aria-label="Поиск мероприятий" />
          <button v-if="search" type="button" aria-label="Очистить поиск" @click="search = ''">
            <i class="bi bi-x"></i>
          </button>
        </label>
        <select v-if="isAdmin && organizerOptions.length" v-model="organizerFilter" class="events-select" aria-label="Организатор">
          <option value="">Все организаторы</option>
          <option v-for="name in organizerOptions" :key="name" :value="name">{{ name }}</option>
        </select>
      </div>
    </div>

    <div v-if="loading && concerts.length === 0" class="events-list">
      <div v-for="n in 4" :key="n" class="events-row events-skeleton"></div>
    </div>

    <div v-else-if="concerts.length === 0" class="events-empty">
      <span class="events-empty__icon"><i class="bi bi-calendar-plus"></i></span>
      <h2>Мероприятий пока нет</h2>
      <p>Создайте первое мероприятие, выберите схему зала и назначьте цены.</p>
      <RouterLink to="/admin/concerts/new" class="events-btn events-btn--primary">
        <i class="bi bi-plus-lg"></i>
        Создать мероприятие
      </RouterLink>
    </div>

    <div v-else-if="filtered.length === 0" class="events-empty">
      <span class="events-empty__icon"><i class="bi bi-search"></i></span>
      <h2>Ничего не найдено</h2>
      <p>Измените фильтр или поисковый запрос.</p>
      <button type="button" class="events-btn events-btn--ghost" @click="resetFilters">Сбросить фильтры</button>
    </div>

    <div v-else class="events-list">
      <div class="events-list__head" aria-hidden="true">
        <span>Мероприятие</span>
        <span>Дата</span>
        <span>Статус</span>
        <span>Продажи</span>
        <span>Выручка</span>
        <span></span>
      </div>

      <article v-for="event in filtered" :key="event.id" class="events-row">
        <RouterLink :to="`/admin/concerts/${event.id}`" class="events-row__event">
          <span class="events-row__poster" :style="posterStyle(event.posterUrl)">
            <i v-if="!event.posterUrl" class="bi bi-image"></i>
          </span>
          <span class="events-row__title">
            <strong>{{ event.title }}</strong>
            <span>
              <i class="bi bi-geo-alt"></i>
              {{ [event.venue, event.city].filter(Boolean).join(', ') || 'Площадка не указана' }}
            </span>
            <span v-if="isAdmin && organizerByEvent.get(event.id)" class="events-row__organizer">
              <i class="bi bi-building"></i>{{ organizerByEvent.get(event.id) }}
            </span>
            <span class="events-row__mode">
              {{ event.simpleMode ? 'Без схемы зала' : event.salesSchemeUrl ? 'Со схемой зала' : 'Схема не выбрана' }}
            </span>
          </span>
        </RouterLink>

        <div class="events-row__date">
          <span class="events-row__label">Дата</span>
          <strong>{{ formatDate(event.concertDate) }}</strong>
          <span>{{ formatTime(event.concertDate) }}</span>
        </div>

        <div class="events-row__status">
          <span class="events-row__label">Статус</span>
          <span class="events-status" :class="`events-status--${statusOf(event).key}`">
            <i :class="statusOf(event).icon"></i>
            {{ statusOf(event).label }}
          </span>
        </div>

        <div class="events-row__sales">
          <span class="events-row__label">Продажи</span>
          <template v-if="stats[event.id]">
            <div class="events-progress">
              <div :style="{ width: `${soldPercent(event.id)}%` }"></div>
            </div>
            <span v-if="stats[event.id].capacity">{{ stats[event.id].sold }} из {{ stats[event.id].capacity }} · {{ soldPercent(event.id) }}%</span>
            <span v-else>Места ещё не созданы</span>
          </template>
          <span v-else class="events-muted">Загрузка…</span>
        </div>

        <div class="events-row__revenue">
          <span class="events-row__label">Выручка</span>
          <strong>{{ stats[event.id] ? money(stats[event.id].revenue) : '—' }}</strong>
        </div>

        <div class="events-row__actions">
          <RouterLink :to="`/admin/concerts/${event.id}`" class="events-btn events-btn--small events-btn--primary">
            Открыть
          </RouterLink>
          <div class="events-menu">
            <button
              type="button"
              class="events-icon-btn"
              :aria-label="`Действия: ${event.title}`"
              :aria-expanded="openMenu === event.id"
              @click.stop="openMenu = openMenu === event.id ? null : event.id"
            >
              <i class="bi bi-three-dots"></i>
            </button>
            <div v-if="openMenu === event.id" class="events-menu__list">
              <RouterLink v-if="event.published === false" :to="`/admin/concerts/new?id=${event.id}&step=1`" @click="openMenu = null">
                <i class="bi bi-list-check"></i>Продолжить по шагам
              </RouterLink>
              <RouterLink :to="`/admin/concerts/${event.id}?tab=description`" @click="openMenu = null">
                <i class="bi bi-pencil"></i>Изменить описание
              </RouterLink>
              <RouterLink :to="`/admin/concerts/${event.id}?tab=seats`" @click="openMenu = null">
                <i class="bi bi-grid-3x3-gap"></i>Схема и цены
              </RouterLink>
              <a :href="`/${event.slug}`" target="_blank" rel="noopener" @click="openMenu = null">
                <i class="bi bi-box-arrow-up-right"></i>Открыть на сайте
              </a>
              <button type="button" @click="togglePublished(event)">
                <i class="bi" :class="event.published === false ? 'bi-eye' : 'bi-eye-slash'"></i>
                {{ event.published === false ? 'Показать на сайте' : 'Скрыть с сайта' }}
              </button>
              <button type="button" class="is-danger" @click="remove(event)">
                <i class="bi bi-trash"></i>Удалить
              </button>
            </div>
          </div>
        </div>
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import {
  deleteConcert,
  fetchAllConcerts,
  fetchOrganizer,
  fetchOrganizers,
  fetchSchemeSeatsForPricing,
  updateConcert
} from '../services/api';
import { useAdminStore } from '../stores/adminStore';
import type { Concert } from '../types';
import { organizerPreview } from '../utils/organizerPreview';

type FilterKey = 'all' | 'upcoming' | 'past' | 'hidden';

interface EventStats {
  capacity: number;
  sold: number;
  revenue: number;
}

const route = useRoute();
const router = useRouter();
const adminStore = useAdminStore();

const concerts = ref<Concert[]>([]);
const stats = ref<Record<number, EventStats>>({});
const organizerByEvent = ref(new Map<number, string>());
const loading = ref(false);
const error = ref('');
const notice = ref('');
const search = ref(typeof route.query.q === 'string' ? route.query.q : '');
const organizerFilter = ref(typeof route.query.organizer === 'string' ? route.query.organizer : '');
const openMenu = ref<number | null>(null);

const isAdmin = computed(() => adminStore.roles.includes('ROLE_ADMIN'));
const isOrganizer = computed(() =>
  adminStore.roles.includes('ROLE_ORGANIZER') &&
  !adminStore.roles.includes('ROLE_ADMIN') &&
  !adminStore.roles.includes('ROLE_MANAGER')
);

const activeFilter = computed<FilterKey>(() => {
  const value = route.query.filter;
  return value === 'upcoming' || value === 'past' || value === 'hidden' ? value : 'all';
});

const startOfToday = computed(() => {
  const date = new Date();
  date.setHours(0, 0, 0, 0);
  return date.getTime();
});

const isPast = (event: Concert) => !!event.concertDate && new Date(event.concertDate).getTime() < startOfToday.value;
const isHidden = (event: Concert) => event.published === false;

const matchesFilter = (event: Concert, filter: FilterKey) => {
  if (filter === 'hidden') return isHidden(event);
  if (filter === 'past') return isPast(event);
  if (filter === 'upcoming') return !isPast(event) && !isHidden(event);
  return true;
};

const visibleConcerts = computed(() =>
  organizerPreview.value
    ? concerts.value.filter((event) => organizerPreview.value?.eventIds.includes(event.id))
    : concerts.value
);

const filters = computed(() => [
  { key: 'all' as FilterKey, label: 'Все', count: visibleConcerts.value.length },
  { key: 'upcoming' as FilterKey, label: 'Предстоящие', count: visibleConcerts.value.filter((event) => matchesFilter(event, 'upcoming')).length },
  { key: 'past' as FilterKey, label: 'Прошедшие', count: visibleConcerts.value.filter((event) => matchesFilter(event, 'past')).length },
  { key: 'hidden' as FilterKey, label: 'Скрытые', count: visibleConcerts.value.filter((event) => matchesFilter(event, 'hidden')).length }
]);

const organizerOptions = computed(() => Array.from(new Set(organizerByEvent.value.values())).sort((a, b) => a.localeCompare(b, 'ru')));

const filtered = computed(() => {
  const query = search.value.trim().toLocaleLowerCase('ru-RU');
  return concerts.value
    .filter((event) => matchesFilter(event, activeFilter.value))
    .filter((event) => !organizerPreview.value || organizerPreview.value.eventIds.includes(event.id))
    .filter((event) => !organizerFilter.value || organizerByEvent.value.get(event.id) === organizerFilter.value)
    .filter((event) =>
      !query ||
      [event.title, event.slug, event.venue, event.city || '', organizerByEvent.value.get(event.id) || ''].some((value) =>
        (value || '').toLocaleLowerCase('ru-RU').includes(query)
      )
    )
    .sort((a, b) => {
      const aPast = isPast(a);
      const bPast = isPast(b);
      if (aPast !== bPast) return aPast ? 1 : -1;
      const aTime = a.concertDate ? new Date(a.concertDate).getTime() : Number.MAX_SAFE_INTEGER;
      const bTime = b.concertDate ? new Date(b.concertDate).getTime() : Number.MAX_SAFE_INTEGER;
      return aPast ? bTime - aTime : aTime - bTime;
    });
});

const statusOf = (event: Concert) => {
  if (isHidden(event)) return { key: 'hidden', label: 'Скрыто с сайта', icon: 'bi bi-eye-slash' };
  if (isPast(event)) return { key: 'past', label: 'Прошло', icon: 'bi bi-check2' };
  return { key: 'live', label: 'На сайте', icon: 'bi bi-broadcast' };
};

const setFilter = (filter: FilterKey) => {
  const query = { ...route.query };
  if (filter === 'all') delete query.filter;
  else query.filter = filter;
  void router.replace({ query });
};

const resetFilters = () => {
  search.value = '';
  organizerFilter.value = '';
  const query = { ...route.query };
  delete query.filter;
  delete query.q;
  void router.replace({ query });
};

watch(
  () => route.query.q,
  (value) => {
    search.value = typeof value === 'string' ? value : '';
  }
);

watch(search, (value) => {
  const current = typeof route.query.q === 'string' ? route.query.q : '';
  if (value === current) return;
  const query = { ...route.query };
  if (value.trim()) query.q = value;
  else delete query.q;
  void router.replace({ query });
});

const loadStats = async (events: Concert[]) => {
  await Promise.all(
    events.map(async (event) => {
      try {
        const seats = await fetchSchemeSeatsForPricing(event.id);
        const sold = seats.filter((seat) => seat.status === 'SOLD');
        stats.value = {
          ...stats.value,
          [event.id]: {
            capacity: seats.filter((seat) => seat.status !== 'BLOCKED').length,
            sold: sold.length,
            revenue: sold.reduce((sum, seat) => sum + (seat.priceCents || 0), 0)
          }
        };
      } catch {
        stats.value = { ...stats.value, [event.id]: { capacity: 0, sold: 0, revenue: 0 } };
      }
    })
  );
};

const loadOrganizers = async () => {
  if (!isAdmin.value) return;
  try {
    const organizers = await fetchOrganizers();
    const details = await Promise.all(
      organizers.map(async (organizer) => {
        if (organizer.events?.length) return organizer;
        try {
          return await fetchOrganizer(organizer.id);
        } catch {
          return organizer;
        }
      })
    );
    const map = new Map<number, string>();
    details.forEach((organizer) => organizer.events?.forEach((event) => map.set(event.id, organizer.name)));
    organizerByEvent.value = map;
  } catch {
    organizerByEvent.value = new Map();
  }
};

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    concerts.value = await fetchAllConcerts();
    void loadStats(concerts.value);
    void loadOrganizers();
  } catch (err: any) {
    if (err.response?.status === 403) {
      error.value = 'У вашей учётной записи нет доступа к управлению мероприятиями.';
    } else {
      error.value = err.response?.data?.error || 'Не удалось загрузить мероприятия.';
    }
  } finally {
    loading.value = false;
  }
};

const showNotice = (message: string) => {
  notice.value = message;
  window.setTimeout(() => {
    if (notice.value === message) notice.value = '';
  }, 3500);
};

const togglePublished = async (event: Concert) => {
  openMenu.value = null;
  const hide = event.published !== false;
  if (!window.confirm(hide ? `Скрыть «${event.title}» с сайта? Билеты и история останутся.` : `Снова показать «${event.title}» на сайте?`)) {
    return;
  }
  try {
    await updateConcert(event.id, { published: !hide });
    showNotice(hide ? 'Мероприятие скрыто с сайта' : 'Мероприятие снова на сайте');
    await load();
  } catch (err: any) {
    error.value = err.response?.data?.error || 'Не удалось изменить видимость мероприятия.';
  }
};

const remove = async (event: Concert) => {
  openMenu.value = null;
  if (!window.confirm(`Удалить мероприятие «${event.title}»? Это действие нельзя отменить.`)) return;
  try {
    await deleteConcert(event.id);
    showNotice('Мероприятие удалено');
    await load();
  } catch (err: any) {
    error.value = err.response?.data?.error || 'Не удалось удалить мероприятие.';
  }
};

const soldPercent = (id: number) => {
  const item = stats.value[id];
  if (!item?.capacity) return 0;
  return Math.min(100, Math.round((item.sold / item.capacity) * 100));
};

const money = (cents: number) =>
  new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB', maximumFractionDigits: 0 }).format((cents || 0) / 100);

const formatDate = (value?: string | null) =>
  value
    ? new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'long', year: 'numeric' }).format(new Date(value))
    : 'Дата не указана';

const formatTime = (value?: string | null) =>
  value ? new Intl.DateTimeFormat('ru-RU', { hour: '2-digit', minute: '2-digit' }).format(new Date(value)) : '';

const posterStyle = (url?: string | null) => (url ? { backgroundImage: `url("${url}")` } : {});

const closeMenu = () => {
  openMenu.value = null;
};

onMounted(() => {
  void load();
  document.addEventListener('click', closeMenu);
});

onBeforeUnmount(() => document.removeEventListener('click', closeMenu));
</script>

<style scoped>
.events-page {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.events-page__header {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 20px;
  margin-bottom: 22px;
}

.events-page__header h1 {
  margin: 0;
  font-size: 1.85rem;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.events-page__header p {
  margin: 6px 0 0;
  color: #6d716a;
}

.events-page__actions {
  display: flex;
  gap: 10px;
}

.events-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 42px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 12px;
  font-size: 0.9rem;
  font-weight: 600;
  white-space: nowrap;
  text-decoration: none;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.events-btn--primary {
  background: var(--ink);
  color: #fff;
}

.events-btn--primary:hover {
  background: var(--lime);
  color: #000;
}

.events-btn--ghost {
  background: #fff;
  border-color: #dedfd9;
  color: #141414;
}

.events-btn--ghost:hover:not(:disabled) {
  background: var(--lime);
  border-color: var(--lime);
}

.events-btn--small {
  min-height: 36px;
  padding: 0 14px;
  font-size: 0.84rem;
}

.is-spinning {
  animation: events-spin 0.9s linear infinite;
}

@keyframes events-spin {
  to { transform: rotate(360deg); }
}

.events-alert {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
  padding: 12px 16px;
  border-radius: 14px;
}

.events-alert--error {
  border: 1px solid #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.events-alert--success {
  border: 1px solid #cfe8a1;
  background: #f7fbd9;
  color: #2f3b08;
}

.events-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 16px;
}

.events-tabs {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 4px;
  border: 1px solid #e3e4de;
  border-radius: 14px;
  background: #fff;
}

.events-tabs__item {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 36px;
  padding: 0 14px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: #555952;
  font-size: 0.88rem;
  font-weight: 600;
}

.events-tabs__item span {
  min-width: 22px;
  padding: 1px 6px;
  border-radius: 999px;
  background: #eef0e8;
  font-size: 0.74rem;
}

.events-tabs__item:hover {
  color: #000;
}

.events-tabs__item.is-active {
  background: var(--ink);
  color: #fff;
}

.events-tabs__item.is-active span {
  background: var(--lime);
  color: #000;
}

.events-toolbar__controls {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.events-search {
  position: relative;
  display: flex;
  align-items: center;
  min-width: 280px;
}

.events-search > i {
  position: absolute;
  left: 13px;
  color: #8a8e86;
}

.events-search input {
  width: 100%;
  height: 42px;
  padding: 0 38px;
  border: 1px solid #e1e2dc;
  border-radius: 12px;
  background: #fff;
  outline: none;
}

.events-search input:focus,
.events-select:focus {
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.events-search input::-webkit-search-cancel-button {
  display: none;
}

.events-search button {
  position: absolute;
  right: 8px;
  width: 26px;
  height: 26px;
  border: 0;
  border-radius: 50%;
  background: #eceee7;
}

.events-select {
  height: 42px;
  padding: 0 34px 0 12px;
  border: 1px solid #e1e2dc;
  border-radius: 12px;
  background: #fff;
  outline: none;
}

.events-list {
  overflow: visible;
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  background: #fff;
}

.events-list__head,
.events-row {
  display: grid;
  grid-template-columns: minmax(260px, 2.2fr) minmax(140px, 1fr) minmax(130px, 0.9fr) minmax(170px, 1.2fr) minmax(110px, 0.8fr) auto;
  align-items: center;
  gap: 18px;
}

.events-list__head {
  padding: 12px 20px;
  border-bottom: 1px solid #eceee7;
  font-size: 0.72rem;
  font-weight: 700;
  letter-spacing: 0.07em;
  text-transform: uppercase;
  color: #858980;
}

.events-row {
  position: relative;
  padding: 14px 20px;
  border-bottom: 1px solid #f0f1eb;
  transition: background-color 0.16s ease;
}

.events-row:last-child {
  border-bottom: 0;
  border-radius: 0 0 20px 20px;
}

.events-row:hover {
  background: #fafbf5;
}

.events-row__event {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
  color: inherit;
  text-decoration: none;
}

.events-row__poster {
  width: 58px;
  height: 72px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 12px;
  background: #eef0e8 center / cover no-repeat;
  color: #a3a79e;
  font-size: 1.2rem;
}

.events-row__title {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  font-size: 0.8rem;
  color: #74786f;
}

.events-row__title strong {
  font-size: 1rem;
  color: #141414;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.events-row__event:hover strong {
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
}

.events-row__title i {
  margin-right: 4px;
}

.events-row__mode {
  width: fit-content;
  padding: 1px 8px;
  border-radius: 999px;
  background: #f1f2ec;
  font-size: 0.72rem;
}

.events-row__label {
  display: none;
  font-size: 0.7rem;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: #8a8e86;
}

.events-row__date,
.events-row__revenue,
.events-row__sales,
.events-row__status {
  display: flex;
  flex-direction: column;
  gap: 3px;
  font-size: 0.88rem;
  min-width: 0;
}

.events-row__date span:last-child,
.events-row__sales > span:not(.events-row__label) {
  color: #74786f;
  font-size: 0.8rem;
}

.events-status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  width: fit-content;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 0.78rem;
  font-weight: 600;
}

.events-status--live {
  background: #e5f6ec;
  color: #17693c;
}

.events-status--past {
  background: #eceeeb;
  color: #555952;
}

.events-status--hidden {
  background: #fff1d6;
  color: #8a5a00;
}

.events-progress {
  width: 100%;
  max-width: 160px;
  height: 6px;
  border-radius: 999px;
  background: #eceee7;
  overflow: hidden;
}

.events-progress div {
  height: 100%;
  border-radius: inherit;
  background: var(--ink);
}

.events-muted {
  color: #8a8e86;
}

.events-row__actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.events-menu {
  position: relative;
}

.events-icon-btn {
  width: 36px;
  height: 36px;
  border: 1px solid #dedfd9;
  border-radius: 10px;
  background: #fff;
  font-size: 1.1rem;
}

.events-icon-btn:hover {
  background: var(--lime);
  border-color: var(--lime);
}

.events-menu__list {
  position: absolute;
  right: 0;
  top: calc(100% + 6px);
  z-index: 20;
  min-width: 220px;
  padding: 6px;
  border: 1px solid #e4e5df;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 16px 36px rgba(0, 0, 0, 0.14);
}

.events-row:nth-last-child(-n + 2) .events-menu__list {
  top: auto;
  bottom: calc(100% + 6px);
}

.events-menu__list a,
.events-menu__list button {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 9px 10px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: #141414;
  font-size: 0.88rem;
  text-align: left;
  text-decoration: none;
}

.events-menu__list a:hover,
.events-menu__list button:hover {
  background: #f3f4ef;
}

.events-menu__list .is-danger {
  color: #b42318;
}

.events-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 64px 20px;
  border: 1px dashed #d5d7cf;
  border-radius: 20px;
  background: #fff;
  text-align: center;
}

.events-empty__icon {
  width: 60px;
  height: 60px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 18px;
  background: var(--ink);
  color: var(--lime);
  font-size: 1.5rem;
}

.events-empty h2 {
  margin: 6px 0 0;
  font-size: 1.2rem;
}

.events-empty p {
  margin: 0 0 8px;
  color: #74786f;
}

.events-skeleton {
  min-height: 100px;
  background: linear-gradient(90deg, #f1f2ed 25%, #f8f9f5 50%, #f1f2ed 75%);
  background-size: 200% 100%;
  animation: events-shimmer 1.3s infinite;
}

@keyframes events-shimmer {
  to { background-position: -200% 0; }
}

@media (max-width: 1199.98px) {
  .events-list__head {
    display: none;
  }

  .events-row {
    grid-template-columns: minmax(0, 1fr) auto;
    gap: 12px 16px;
  }

  .events-row__event {
    grid-column: 1;
  }

  .events-row__actions {
    grid-column: 2;
    grid-row: 1;
  }

  .events-row__date,
  .events-row__status,
  .events-row__sales,
  .events-row__revenue {
    grid-column: auto;
  }

  .events-row__label {
    display: block;
  }
}

@media (max-width: 767.98px) {
  .events-page {
    padding: 18px 14px 36px;
  }

  .events-page__header {
    flex-direction: column;
    align-items: stretch;
  }

  .events-page__header h1 {
    font-size: 1.5rem;
  }

  .events-page__actions .events-btn,
  .events-search,
  .events-select {
    flex: 1;
  }

  .events-search {
    min-width: 0;
    flex-basis: 100%;
  }

  .events-row {
    grid-template-columns: 1fr 1fr;
  }

  .events-row__event {
    grid-column: 1 / -1;
    padding-right: 96px;
  }

  .events-row__actions {
    position: absolute;
    top: 14px;
    right: 14px;
  }

  .events-row__actions .events-btn {
    display: none;
  }
}
</style>
