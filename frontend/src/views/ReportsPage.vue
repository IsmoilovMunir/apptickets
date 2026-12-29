<template>
  <section class="reports">
    <header class="reports__header">
      <div>
        <h1>Отчёты</h1>
        <p>Продажи за период по мероприятиям, организаторам и зонам. Возвраты считаются отдельно, выгрузка сохраняет текущие фильтры.</p>
      </div>
      <div class="reports__actions">
        <button type="button" class="reports-btn reports-btn--ghost" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
        <button type="button" class="reports-btn reports-btn--primary" :disabled="loading || !report" @click="download">
          <i class="bi bi-download"></i>
          Выгрузить
        </button>
      </div>
    </header>

    <div class="reports-filters">
      <div class="reports-presets" role="tablist" aria-label="Период">
        <button
          v-for="preset in presets"
          :key="preset.id"
          type="button"
          class="reports-presets__item"
          :class="{ 'is-active': period === preset.id }"
          @click="setPeriod(preset.id)"
        >
          {{ preset.label }}
        </button>
      </div>
      <label>
        С
        <input v-model="filters.from" type="date" @change="period = 'custom'" />
      </label>
      <label>
        По
        <input v-model="filters.to" type="date" @change="period = 'custom'" />
      </label>
      <label>
        Мероприятие
        <select v-model="concertValue">
          <option value="">Все мероприятия</option>
          <option v-for="event in report?.events || []" :key="event.id" :value="String(event.id)">{{ event.name }}</option>
        </select>
      </label>
      <label v-if="isAdmin && !previewActive">
        Организатор
        <select v-model="organizerValue">
          <option value="">Все организаторы</option>
          <option v-for="item in report?.organizers || []" :key="item.id" :value="String(item.id)">{{ item.name }}</option>
        </select>
      </label>
      <label>
        Зона
        <select v-model="filters.zone">
          <option value="">Все зоны</option>
          <option v-for="zone in report?.zones || []" :key="zone" :value="zone">{{ zone }}</option>
        </select>
      </label>
    </div>

    <p v-if="error" class="reports-alert">{{ error }}</p>
    <div v-else-if="loading && !report" class="reports-empty">Собираем отчёт…</div>

    <template v-else-if="report">
      <div class="reports-metrics">
        <article>
          <span>Продано</span>
          <strong>{{ report.summary.sold }}</strong>
          <small>{{ ticketWord(report.summary.sold) }}</small>
        </article>
        <article class="reports-metrics__accent">
          <span>Выручка</span>
          <strong>{{ money(report.summary.revenueCents) }}</strong>
          <small>по проданным билетам</small>
        </article>
        <article>
          <span>Использовано</span>
          <strong>{{ report.summary.used }}</strong>
          <small>прошли на вход</small>
        </article>
        <article>
          <span>Возвраты</span>
          <strong>{{ report.summary.refunds }}</strong>
          <small>на сумму {{ money(report.summary.refundCents) }}</small>
        </article>
      </div>

      <section class="reports-card">
        <div class="reports-card__head">
          <h2>Продажи по дням</h2>
        </div>
        <p v-if="!chartDays.length" class="reports-muted">За выбранный период продаж нет.</p>
        <div v-else class="reports-chart">
          <div v-for="day in chartDays" :key="day.date" class="reports-chart__item">
            <span class="reports-chart__value">{{ day.sold || '' }}</span>
            <div class="reports-chart__track">
              <div class="reports-chart__bar" :style="{ height: barHeight(day.sold) }"></div>
            </div>
            <span class="reports-chart__label">{{ shortDay(day.date) }}</span>
          </div>
        </div>
      </section>

      <div class="reports-grid">
        <section class="reports-card">
          <div class="reports-card__head">
            <h2>По мероприятиям</h2>
          </div>
          <p v-if="!report.byEvent.length" class="reports-muted">Нет продаж по мероприятиям за этот период.</p>
          <div v-else class="reports-table-wrap">
            <table class="reports-table">
              <thead>
                <tr>
                  <th>Мероприятие</th>
                  <th v-if="isAdmin">Организатор</th>
                  <th>Продано</th>
                  <th>Выручка</th>
                  <th>Возвраты</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in report.byEvent" :key="row.id">
                  <td>
                    <RouterLink :to="`/admin/concerts/${row.id}`">{{ row.title }}</RouterLink>
                  </td>
                  <td v-if="isAdmin">{{ row.organizerName || '—' }}</td>
                  <td>{{ row.sold }}</td>
                  <td>{{ money(row.revenueCents) }}</td>
                  <td>{{ row.refunds }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="reports-cards">
            <RouterLink v-for="row in report.byEvent" :key="row.id" class="reports-mini" :to="`/admin/concerts/${row.id}`">
              <strong>{{ row.title }}</strong>
              <span v-if="row.organizerName">{{ row.organizerName }}</span>
              <span>{{ row.sold }} продано · {{ money(row.revenueCents) }} · возвратов {{ row.refunds }}</span>
            </RouterLink>
          </div>
        </section>

        <section v-if="isAdmin" class="reports-card">
          <div class="reports-card__head">
            <h2>По организаторам</h2>
          </div>
          <p v-if="!report.byOrganizer.length" class="reports-muted">Нет продаж по организаторам за этот период.</p>
          <div v-else class="reports-table-wrap">
            <table class="reports-table">
              <thead>
                <tr>
                  <th>Организатор</th>
                  <th>Мероприятия</th>
                  <th>Продано</th>
                  <th>Выручка</th>
                  <th>Возвраты</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in report.byOrganizer" :key="row.id">
                  <td>
                    <RouterLink :to="`/admin/organizers/${row.id}`">{{ row.name }}</RouterLink>
                  </td>
                  <td>{{ row.events }}</td>
                  <td>{{ row.sold }}</td>
                  <td>{{ money(row.revenueCents) }}</td>
                  <td>{{ row.refunds }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div class="reports-cards">
            <RouterLink v-for="row in report.byOrganizer" :key="row.id" class="reports-mini" :to="`/admin/organizers/${row.id}`">
              <strong>{{ row.name }}</strong>
              <span>{{ row.events }} {{ eventWord(row.events) }} · {{ row.sold }} продано</span>
              <span>{{ money(row.revenueCents) }} · возвратов {{ row.refunds }}</span>
            </RouterLink>
          </div>
        </section>
      </div>

      <section class="reports-card">
        <div class="reports-card__head">
          <h2>По зонам</h2>
        </div>
        <p v-if="!report.byZone.length" class="reports-muted">Нет продаж по зонам за этот период.</p>
        <div v-else class="reports-table-wrap">
          <table class="reports-table">
            <thead>
              <tr>
                <th>Зона</th>
                <th>Продано</th>
                <th>Выручка</th>
                <th>Возвраты</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in report.byZone" :key="row.name">
                <td>{{ row.name }}</td>
                <td>{{ row.sold }}</td>
                <td>{{ money(row.revenueCents) }}</td>
                <td>{{ row.refunds }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="reports-cards">
          <article v-for="row in report.byZone" :key="row.name" class="reports-mini">
            <strong>{{ row.name }}</strong>
            <span>{{ row.sold }} продано · {{ money(row.revenueCents) }} · возвратов {{ row.refunds }}</span>
          </article>
        </div>
      </section>

      <section class="reports-card">
        <div class="reports-card__head">
          <h2>Возвраты</h2>
          <RouterLink class="reports-btn reports-btn--ghost reports-btn--small" to="/admin/refunds">Все возвраты</RouterLink>
        </div>
        <p v-if="!report.refunds.length" class="reports-muted">За выбранный период возвратов нет.</p>
        <div v-else class="reports-table-wrap">
          <table class="reports-table">
            <thead>
              <tr>
                <th>Покупатель</th>
                <th>Мероприятие</th>
                <th>Зона</th>
                <th>Сумма</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in report.refunds" :key="row.ticketId">
                <td>
                  <strong>{{ row.buyerName || '—' }}</strong>
                  <div>{{ row.buyerPhone || '—' }}</div>
                </td>
                <td>{{ row.concertTitle || '—' }}</td>
                <td>{{ row.zoneName }}</td>
                <td>{{ money(row.priceCents) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="reports-cards">
          <article v-for="row in report.refunds" :key="row.ticketId" class="reports-mini">
            <strong>{{ row.buyerName || 'Покупатель не указан' }}</strong>
            <span>{{ row.concertTitle || 'Мероприятие не указано' }} · {{ row.zoneName }}</span>
            <span>{{ money(row.priceCents) }}</span>
          </article>
        </div>
      </section>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { RouterLink } from 'vue-router';
import { useAdminStore } from '../stores/adminStore';
import { exportAdminReport, fetchAdminReport, type AdminReport, type ReportFilters } from '../services/adminReports';
import { organizerPreview } from '../utils/organizerPreview';

const adminStore = useAdminStore();
const isAdmin = computed(() => adminStore.roles.includes('ROLE_ADMIN'));
const previewActive = computed(() => !!organizerPreview.value);

const moscowToday = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Moscow' }).format(new Date());

const shiftDay = (days: number) => {
  const date = new Date(`${moscowToday()}T12:00:00+03:00`);
  date.setDate(date.getDate() + days);
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Moscow' }).format(date);
};

const presets = [
  { id: 'today', label: 'Сегодня' },
  { id: 'week', label: '7 дней' },
  { id: 'month', label: '30 дней' },
  { id: 'all', label: 'Весь период' }
] as const;

type PeriodId = (typeof presets)[number]['id'] | 'custom';

const period = ref<PeriodId>('month');
const filters = reactive<ReportFilters>({
  from: shiftDay(-29),
  to: moscowToday(),
  concertId: null,
  organizerId: null,
  zone: ''
});

const concertValue = computed({
  get: () => (filters.concertId ? String(filters.concertId) : ''),
  set: (value: string) => {
    filters.concertId = value ? Number(value) : null;
  }
});

const organizerValue = computed({
  get: () => (filters.organizerId ? String(filters.organizerId) : ''),
  set: (value: string) => {
    filters.organizerId = value ? Number(value) : null;
  }
});

const report = ref<AdminReport | null>(null);
const loading = ref(false);
const error = ref('');

const setPeriod = (id: PeriodId) => {
  period.value = id;
  if (id === 'today') {
    filters.from = moscowToday();
    filters.to = moscowToday();
  } else if (id === 'week') {
    filters.from = shiftDay(-6);
    filters.to = moscowToday();
  } else if (id === 'month') {
    filters.from = shiftDay(-29);
    filters.to = moscowToday();
  } else if (id === 'all') {
    filters.from = '';
    filters.to = '';
  }
};

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    report.value = await fetchAdminReport({ ...filters }, isAdmin.value);
  } catch {
    error.value = 'Не удалось загрузить отчёт';
  } finally {
    loading.value = false;
  }
};

const download = async () => {
  if (!report.value) return;
  await exportAdminReport({ ...filters }, isAdmin.value, report.value);
};

const money = (cents: number) =>
  new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB', maximumFractionDigits: 0 }).format((cents || 0) / 100);

const ticketWord = (count: number) => {
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (mod10 === 1 && mod100 !== 11) return 'билет';
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return 'билета';
  return 'билетов';
};

const eventWord = (count: number) => {
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (mod10 === 1 && mod100 !== 11) return 'мероприятие';
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return 'мероприятия';
  return 'мероприятий';
};

const chartDays = computed(() => {
  const days = report.value?.byDay || [];
  return days.length > 31 ? days.slice(-31) : days;
});

const maxSold = computed(() => Math.max(1, ...chartDays.value.map((day) => day.sold)));

const barHeight = (sold: number) => `${Math.max(sold ? 8 : 2, Math.round((sold / maxSold.value) * 100))}%`;

const shortDay = (value: string) => {
  const date = new Date(`${value}T12:00:00+03:00`);
  return new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'short' }).format(date);
};

watch(
  () => [filters.from, filters.to, filters.concertId, filters.organizerId, filters.zone, organizerPreview.value?.id],
  () => {
    void load();
  }
);

onMounted(load);
</script>

<style scoped>
.reports {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.reports__header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 22px;
}

.reports__header h1 {
  margin: 0 0 6px;
  font-size: 1.7rem;
}

.reports__header p {
  max-width: 680px;
  margin: 0;
  color: #6d716a;
}

.reports__actions,
.reports-card__head {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
}

.reports-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 42px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 12px;
  color: #141414;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}

.reports-btn--small {
  min-height: 36px;
  padding: 0 12px;
}

.reports-btn--primary {
  background: var(--ink);
  color: #fff;
}

.reports-btn--primary:hover:not(:disabled) {
  background: var(--lime);
  color: #000;
}

.reports-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
}

.reports-btn--ghost:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.reports-filters {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 18px;
  padding: 16px;
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.reports-presets {
  grid-column: 1 / -1;
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 4px;
  border: 1px solid #e3e4de;
  border-radius: 14px;
  background: #f7f8f3;
}

.reports-presets__item {
  min-height: 36px;
  padding: 0 12px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: #555952;
  font-weight: 600;
}

.reports-presets__item.is-active {
  background: var(--ink);
  color: #fff;
}

.reports-filters label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: #5d615a;
  font-size: 0.82rem;
  font-weight: 600;
}

.reports-filters input,
.reports-filters select {
  min-height: 42px;
  padding: 0 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
  color: #141414;
}

.reports-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.reports-metrics article,
.reports-card {
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.reports-metrics article {
  display: grid;
  gap: 4px;
  padding: 16px 18px;
}

.reports-metrics span,
.reports-metrics small,
.reports-muted {
  color: #6d716a;
}

.reports-metrics strong {
  font-size: 1.45rem;
}

.reports-metrics__accent {
  background: var(--ink);
  color: #fff;
}

.reports-metrics__accent span,
.reports-metrics__accent small {
  color: #c9cdc4;
}

.reports-grid {
  display: grid;
  grid-template-columns: 1.2fr 0.8fr;
  gap: 16px;
}

.reports-card {
  margin-bottom: 16px;
  padding: 18px 20px;
}

.reports-card h2 {
  margin: 0;
  font-size: 1.05rem;
}

.reports-chart {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(28px, 1fr));
  gap: 8px;
  height: 180px;
  margin-top: 16px;
}

.reports-chart__item {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 0;
}

.reports-chart__value {
  height: 18px;
  font-size: 0.72rem;
  font-weight: 700;
}

.reports-chart__track {
  flex: 1;
  width: 100%;
  max-width: 28px;
  display: flex;
  align-items: flex-end;
  border-radius: 8px;
  background: #f4f5f0;
}

.reports-chart__bar {
  width: 100%;
  border-radius: 8px;
  background: var(--ink);
}

.reports-chart__label {
  margin-top: 6px;
  color: #6d716a;
  font-size: 0.68rem;
  white-space: nowrap;
}

.reports-table-wrap {
  overflow: auto;
  margin-top: 12px;
}

.reports-table {
  width: 100%;
  border-collapse: collapse;
}

.reports-table th,
.reports-table td {
  padding: 10px 8px;
  border-bottom: 1px solid #eceee7;
  text-align: left;
  vertical-align: top;
}

.reports-table a {
  color: #141414;
  font-weight: 700;
}

.reports-table td div {
  color: #6d716a;
  font-size: 0.82rem;
}

.reports-cards {
  display: none;
}

.reports-mini {
  display: grid;
  gap: 4px;
  padding: 12px 14px;
  border: 1px solid #eceee7;
  border-radius: 14px;
  color: inherit;
  text-decoration: none;
}

.reports-mini span {
  color: #6d716a;
  font-size: 0.82rem;
}

.reports-alert,
.reports-empty {
  padding: 16px 18px;
  border-radius: 16px;
  background: #fff;
}

.reports-alert {
  border: 1px solid #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.reports-muted {
  margin: 12px 0 0;
}

.is-spinning {
  animation: reports-spin 0.8s linear infinite;
}

@keyframes reports-spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 1100px) {
  .reports-filters,
  .reports-metrics,
  .reports-grid {
    grid-template-columns: 1fr 1fr;
  }
}

@media (max-width: 767px) {
  .reports {
    padding: 18px 14px 36px;
  }

  .reports-filters,
  .reports-metrics,
  .reports-grid {
    grid-template-columns: 1fr;
  }

  .reports-table-wrap {
    display: none;
  }

  .reports-cards {
    display: grid;
    gap: 10px;
    margin-top: 12px;
  }
}
</style>
