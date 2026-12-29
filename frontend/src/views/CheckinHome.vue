<template>
  <section class="home">
    <header class="home__header">
      <div>
        <p class="home__kicker">Сводка входа</p>
        <h1>Как проходит мероприятие</h1>
        <p v-if="stats?.concertTitle">{{ stats.concertTitle }}<template v-if="selectedSession"> · {{ formatCheckinDate(selectedSession.startsAt) }}</template></p>
        <p v-else>Выберите мероприятие и дату. Здесь видно, сколько билетов продано, сколько гостей уже прошли и сколько ещё не отсканированы.</p>
      </div>
      <RouterLink class="home__scan home__scan--header" :class="{ 'is-disabled': !canScan }" :to="canScan ? '/checkin/scan' : '/checkin'">
        <i class="bi bi-qr-code-scan"></i>
        Начать сканирование
      </RouterLink>
    </header>

    <section class="home-card home-filters">
      <label>
        Мероприятие
        <select v-model="selectedConcertId" :disabled="eventsLoading || events.length === 0" @change="onConcertChange(); refreshStats()">
          <option value="">Выберите мероприятие</option>
          <option v-for="event in events" :key="event.concertId" :value="String(event.concertId)">
            {{ eventLabel(event) }}
          </option>
        </select>
      </label>
      <label v-if="selectedEvent">
        Дата
        <select v-model="selectedSessionKey" :disabled="sessionOptions.length === 0" @change="persistSelection(); refreshStats()">
          <option value="">Выберите дату</option>
          <option v-for="session in sessionOptions" :key="session.key" :value="session.key">
            {{ formatCheckinDate(session.startsAt) }}
          </option>
        </select>
      </label>
      <p v-if="eventsError" class="home-alert">{{ eventsError }}</p>
    </section>

    <div class="home-kpis">
      <article class="home-kpi">
        <span>Продано билетов</span>
        <strong>{{ stats?.sold ?? '—' }}</strong>
      </article>
      <article class="home-kpi home-kpi--in">
        <span>Прошли по билету</span>
        <strong>{{ stats?.entered ?? '—' }}</strong>
      </article>
      <article class="home-kpi home-kpi--left">
        <span>Ещё не сканировали</span>
        <strong>{{ stats?.remaining ?? '—' }}</strong>
      </article>
    </div>

    <div class="home-charts">
      <section class="home-card">
        <h2>Проход гостей</h2>
        <div class="home-donut-wrap">
          <div class="home-donut" :style="{ background: donutBackground }" role="img" :aria-label="donutLabel">
            <div class="home-donut__center">
              <strong>{{ stats?.enteredPercent ?? 0 }}%</strong>
              <span>уже вошли</span>
            </div>
          </div>
          <ul class="home-legend">
            <li><i class="is-in"></i> Прошли: {{ stats?.entered ?? 0 }}</li>
            <li><i class="is-left"></i> Не сканировали: {{ stats?.remaining ?? 0 }}</li>
          </ul>
        </div>
      </section>

      <section class="home-card">
        <h2>Вход по часам</h2>
        <p v-if="!stats?.byHour.length" class="home-muted">
          {{ stats ? 'Проходов ещё не было. После первого сканирования столбики начнут расти.' : 'Выберите мероприятие, чтобы увидеть поток гостей по часам.' }}
        </p>
        <div v-else class="home-bars" role="img" :aria-label="barsLabel">
          <div v-for="item in stats.byHour" :key="item.hour" class="home-bars__item">
            <span>{{ item.entered }}</span>
            <div class="home-bars__track">
              <div class="home-bars__bar" :style="{ height: barHeight(item.entered) }"></div>
            </div>
            <small>{{ item.hour }}</small>
          </div>
        </div>
      </section>
    </div>
    <p v-if="statsError" class="home-alert">{{ statsError }}</p>

    <RouterLink class="home__scan home__scan--dock" :class="{ 'is-disabled': !canScan }" :to="canScan ? '/checkin/scan' : '/checkin'">
      <i class="bi bi-qr-code-scan"></i>
      Начать сканирование
    </RouterLink>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import { RouterLink } from 'vue-router';
import { apiClient } from '../services/api';
import {
  eventLabel,
  formatCheckinDate,
  useCheckinSelection
} from '../composables/useCheckinSelection';

interface CheckinStats {
  concertTitle?: string;
  sold: number;
  entered: number;
  remaining: number;
  enteredPercent: number;
  byHour: Array<{ hour: string; entered: number }>;
}

const {
  events,
  eventsLoading,
  eventsError,
  selectedConcertId,
  selectedSessionKey,
  selectedEvent,
  sessionOptions,
  selectedSession,
  canScan,
  persistSelection,
  onConcertChange,
  loadEvents
} = useCheckinSelection();

const stats = ref<CheckinStats | null>(null);
const statsError = ref('');
let statsTimer: number | null = null;

const donutBackground = computed(() => {
  const percent = stats.value?.enteredPercent ?? 0;
  return `conic-gradient(#dbff06 0 ${percent}%, #3a3d34 ${percent}% 100%)`;
});
const donutLabel = computed(() =>
  `Прошли ${stats.value?.entered ?? 0} из ${stats.value?.sold ?? 0} проданных билетов`
);
const barsLabel = computed(() =>
  (stats.value?.byHour || []).map((item) => `${item.hour}: ${item.entered}`).join(', ')
);
const maxHour = computed(() => Math.max(1, ...(stats.value?.byHour.map((item) => item.entered) || [1])));
const barHeight = (value: number) => `${Math.max(8, Math.round((value / maxHour.value) * 100))}%`;

const refreshStats = async () => {
  if (!selectedEvent.value || !selectedSession.value) {
    stats.value = null;
    return;
  }
  persistSelection();
  statsError.value = '';
  try {
    const { data } = await apiClient.get<CheckinStats>('/checkin/stats', {
      params: {
        concertId: selectedEvent.value.concertId,
        sessionId: selectedSession.value.sessionId ?? undefined
      }
    });
    stats.value = data;
  } catch (err: unknown) {
    const data = (err as { response?: { data?: { message?: string } } })?.response?.data;
    statsError.value = data?.message || 'Не удалось загрузить сводку';
  }
};

watch([selectedConcertId, selectedSessionKey], () => {
  refreshStats();
});

onMounted(async () => {
  await loadEvents();
  await refreshStats();
  statsTimer = window.setInterval(refreshStats, 8000);
});

onUnmounted(() => {
  if (statsTimer != null) window.clearInterval(statsTimer);
});
</script>

<style scoped>
.home {
  max-width: 1120px;
  margin: 0 auto;
}

.home__header {
  display: flex;
  justify-content: space-between;
  gap: 20px;
  align-items: flex-end;
  margin-bottom: 22px;
}

.home__kicker {
  margin: 0 0 6px;
  color: #dbff06;
  font-weight: 700;
}

.home h1,
.home h2 {
  margin: 0 0 8px;
}

.home__header p,
.home-muted {
  margin: 0;
  max-width: 640px;
  color: #b7baaf;
}

.home__scan {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 52px;
  padding: 0 18px;
  border-radius: 16px;
  background: #dbff06;
  color: #111;
  font-weight: 800;
  text-decoration: none;
  white-space: nowrap;
}

.home__scan.is-disabled {
  opacity: 0.45;
  pointer-events: none;
}

.home__scan--dock {
  display: none;
}

.home-card {
  padding: 18px;
  border-radius: 22px;
  background: #181a16;
}

.home-filters {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: 14px;
  margin-bottom: 16px;
}

.home-filters label {
  display: grid;
  gap: 6px;
  font-weight: 600;
}

.home-filters select {
  min-height: 46px;
  padding: 0 12px;
  border: 1px solid #2c2f28;
  border-radius: 12px;
  background: #10110f;
  color: #fff;
}

.home-kpis {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 16px;
}

.home-kpi {
  padding: 18px;
  border-radius: 20px;
  background: #181a16;
}

.home-kpi span {
  color: #b7baaf;
}

.home-kpi strong {
  display: block;
  margin-top: 8px;
  font-size: 2.2rem;
}

.home-kpi--in strong { color: #dbff06; }
.home-kpi--left strong { color: #ffd27a; }

.home-charts {
  display: grid;
  grid-template-columns: 0.9fr 1.1fr;
  gap: 12px;
}

.home-donut-wrap {
  display: flex;
  align-items: center;
  gap: 22px;
  margin-top: 12px;
}

.home-donut {
  width: 180px;
  height: 180px;
  border-radius: 50%;
  display: grid;
  place-items: center;
}

.home-donut__center {
  width: 118px;
  height: 118px;
  border-radius: 50%;
  background: #181a16;
  display: grid;
  place-items: center;
  text-align: center;
}

.home-donut__center strong {
  font-size: 1.6rem;
}

.home-donut__center span,
.home-legend {
  color: #b7baaf;
}

.home-legend {
  list-style: none;
  padding: 0;
  margin: 0;
  display: grid;
  gap: 10px;
}

.home-legend i {
  display: inline-block;
  width: 10px;
  height: 10px;
  margin-right: 8px;
  border-radius: 50%;
}

.home-legend .is-in { background: #dbff06; }
.home-legend .is-left { background: #3a3d34; }

.home-bars {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  min-height: 180px;
  margin-top: 16px;
}

.home-bars__item {
  flex: 1;
  display: grid;
  justify-items: center;
  gap: 6px;
}

.home-bars__track {
  width: 100%;
  height: 140px;
  display: flex;
  align-items: flex-end;
  background: #10110f;
  border-radius: 12px;
  overflow: hidden;
}

.home-bars__bar {
  width: 100%;
  background: #dbff06;
}

.home-alert {
  margin-top: 14px;
  color: #ffb4b4;
}

@media (max-width: 800px) {
  .home {
    padding-bottom: 84px;
  }

  .home__header,
  .home-filters,
  .home-charts {
    display: grid;
    grid-template-columns: 1fr;
  }

  .home__header {
    align-items: stretch;
    gap: 10px;
    margin-bottom: 14px;
  }

  .home h1 {
    font-size: 1.45rem;
  }

  .home__scan--header {
    display: none;
  }

  .home__scan--dock {
    display: inline-flex;
    position: fixed;
    left: 16px;
    right: 16px;
    bottom: calc(12px + env(safe-area-inset-bottom));
    z-index: 20;
    justify-content: center;
    width: auto;
    box-shadow: 0 12px 28px rgba(0, 0, 0, 0.35);
  }

  .home-card,
  .home-kpi {
    padding: 14px;
    border-radius: 18px;
  }

  .home-kpis {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 8px;
  }

  .home-kpi span {
    display: block;
    font-size: 0.72rem;
    line-height: 1.25;
  }

  .home-kpi strong {
    font-size: 1.45rem;
  }

  .home-filters select {
    font-size: 16px;
  }

  .home-donut-wrap {
    display: grid;
    justify-items: center;
    gap: 14px;
    text-align: center;
  }

  .home-donut {
    width: 148px;
    height: 148px;
  }

  .home-donut__center {
    width: 96px;
    height: 96px;
  }

  .home-legend {
    justify-items: start;
    text-align: left;
  }

  .home-bars {
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
    gap: 8px;
    padding-bottom: 4px;
  }

  .home-bars__item {
    flex: 0 0 46px;
  }
}
</style>
