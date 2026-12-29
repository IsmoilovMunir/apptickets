<template>
  <section class="overview">
    <header class="overview__header">
      <div>
        <p class="overview__eyebrow">{{ todayLabel }}</p>
        <h1 class="overview__title">{{ greeting }}</h1>
        <p class="overview__subtitle">
          {{ isAdmin
            ? 'Продажи всех организаторов, заказы на подтверждение и новые заявки на схемы.'
            : isStaff
              ? 'Продажи платформы, заказы на подтверждение и заявки на схемы.'
              : 'Ближайшие мероприятия, продажи за сегодня и заказы, которые ждут подтверждения.' }}
        </p>
      </div>
      <div class="overview__actions">
        <button type="button" class="overview__button overview__button--ghost" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
        <RouterLink to="/admin/concerts/new" class="overview__button overview__button--primary">
          <i class="bi bi-plus-lg"></i>
          Создать мероприятие
        </RouterLink>
      </div>
    </header>

    <div v-if="error" class="overview__error">
      <i class="bi bi-exclamation-triangle"></i>
      <span>{{ error }}</span>
      <button type="button" class="overview__button overview__button--ghost" @click="load">Повторить</button>
    </div>

    <div v-if="loading && !data" class="overview-metrics">
      <div v-for="n in 4" :key="n" class="overview-metric overview-skeleton"></div>
    </div>

    <template v-else-if="data">
      <div class="overview-metrics">
        <RouterLink to="/admin/tickets" class="overview-metric">
          <span class="overview-metric__icon"><i class="bi bi-ticket-perforated"></i></span>
          <span class="overview-metric__label">Продажи за сегодня</span>
          <span class="overview-metric__value">{{ data.summary.soldToday }} <small>{{ ticketWord(data.summary.soldToday) }}</small></span>
          <span class="overview-metric__hint">на сумму {{ money(data.summary.revenueTodayCents) }}</span>
        </RouterLink>

        <div class="overview-metric overview-metric--accent">
          <span class="overview-metric__icon"><i class="bi bi-cash-stack"></i></span>
          <span class="overview-metric__label">{{ isAdmin ? 'Выручка всех организаторов' : 'Общая выручка' }}</span>
          <span class="overview-metric__value">{{ money(data.summary.revenueTotalCents) }}</span>
          <span class="overview-metric__hint">продано {{ data.summary.soldTotal }} {{ ticketWord(data.summary.soldTotal) }}</span>
        </div>

        <RouterLink to="/admin/orders" class="overview-metric" :class="{ 'overview-metric--attention': data.summary.pendingOrders > 0 }">
          <span class="overview-metric__icon"><i class="bi bi-hourglass-split"></i></span>
          <span class="overview-metric__label">Заказы на подтверждение</span>
          <span class="overview-metric__value">{{ data.summary.pendingOrders }}</span>
          <span class="overview-metric__hint">
            {{ data.summary.pendingTickets }} {{ ticketWord(data.summary.pendingTickets) }} ожидают решения
          </span>
        </RouterLink>

        <RouterLink v-if="isStaff" to="/admin/scheme-requests" class="overview-metric" :class="{ 'overview-metric--attention': data.summary.newSchemeRequests > 0 }">
          <span class="overview-metric__icon"><i class="bi bi-inbox"></i></span>
          <span class="overview-metric__label">Новые заявки на схемы</span>
          <span class="overview-metric__value">{{ data.summary.newSchemeRequests }}</span>
          <span class="overview-metric__hint">{{ isAdmin ? `организаторов: ${data.summary.organizers}` : 'от организаторов' }}</span>
        </RouterLink>
        <RouterLink v-else to="/admin/concerts" class="overview-metric">
          <span class="overview-metric__icon"><i class="bi bi-calendar-event"></i></span>
          <span class="overview-metric__label">Ближайшие мероприятия</span>
          <span class="overview-metric__value">{{ data.summary.upcomingEvents }}</span>
          <span class="overview-metric__hint">в продаже и в подготовке</span>
        </RouterLink>
      </div>

      <div class="overview-grid">
        <div class="overview-column">
          <article class="overview-card">
            <div class="overview-card__head">
              <div>
                <h2>Продажи за 7 дней</h2>
                <p>Количество проданных билетов по дням</p>
              </div>
              <span class="overview-card__total">{{ weekSold }} {{ ticketWord(weekSold) }} · {{ money(weekRevenue) }}</span>
            </div>
            <div class="overview-chart" role="img" :aria-label="`Продажи за 7 дней: ${weekSold} билетов`">
              <div v-for="day in data.salesByDay" :key="day.date" class="overview-chart__item">
                <span class="overview-chart__value">{{ day.sold || '' }}</span>
                <div class="overview-chart__track">
                  <div
                    class="overview-chart__bar"
                    :class="{ 'is-today': day.date === todayKey, 'is-empty': day.sold === 0 }"
                    :style="{ height: `${barHeight(day.sold)}%` }"
                    :title="`${formatDay(day.date)}: ${day.sold} ${ticketWord(day.sold)}, ${money(day.revenueCents)}`"
                  ></div>
                </div>
                <span class="overview-chart__day" :class="{ 'is-today': day.date === todayKey }">{{ formatWeekday(day.date) }}</span>
                <span class="overview-chart__date">{{ formatShortDate(day.date) }}</span>
              </div>
            </div>
            <p v-if="weekSold === 0" class="overview-chart__empty">За последние 7 дней продаж не было.</p>
          </article>

          <article class="overview-card">
            <div class="overview-card__head">
              <div>
                <h2>{{ isStaff ? 'Ближайшие мероприятия' : 'Мои ближайшие мероприятия' }}</h2>
                <p>Продажи и заполненность зала</p>
              </div>
              <RouterLink to="/admin/concerts" class="overview-card__link">
                Все мероприятия
                <i class="bi bi-arrow-right"></i>
              </RouterLink>
            </div>

            <div v-if="data.upcomingEvents.length === 0" class="overview-empty">
              <i class="bi bi-calendar-x"></i>
              <p>Предстоящих мероприятий пока нет.</p>
              <RouterLink to="/admin/concerts/new" class="overview__button overview__button--primary">Создать мероприятие</RouterLink>
            </div>

            <div v-else class="overview-events">
              <RouterLink
                v-for="event in data.upcomingEvents"
                :key="event.id"
                :to="`/admin/concerts/${event.id}`"
                class="overview-event"
              >
                <div class="overview-event__date">
                  <span class="overview-event__day">{{ eventDay(event.date) }}</span>
                  <span class="overview-event__month">{{ eventMonth(event.date) }}</span>
                </div>
                <div class="overview-event__poster" :style="posterStyle(event.posterUrl)">
                  <i v-if="!event.posterUrl" class="bi bi-image"></i>
                </div>
                <div class="overview-event__info">
                  <div class="overview-event__title-row">
                    <span class="overview-event__title">{{ event.title }}</span>
                    <span class="overview-status" :class="event.published ? 'overview-status--live' : 'overview-status--hidden'">
                      {{ event.published ? 'На сайте' : 'Скрыто' }}
                    </span>
                  </div>
                  <div class="overview-event__meta">
                    <span v-if="event.date"><i class="bi bi-clock"></i>{{ eventTime(event.date) }}</span>
                    <span v-if="event.venue"><i class="bi bi-geo-alt"></i>{{ event.venue }}</span>
                    <span v-if="isStaff && event.organizerName"><i class="bi bi-building"></i>{{ event.organizerName }}</span>
                  </div>
                  <div class="overview-event__progress">
                    <div class="overview-progress">
                      <div class="overview-progress__bar" :style="{ width: `${soldPercent(event)}%` }"></div>
                    </div>
                    <span v-if="event.capacity">{{ event.sold }} из {{ event.capacity }} · {{ soldPercent(event) }}%</span>
                    <span v-else>Места ещё не созданы</span>
                  </div>
                </div>
                <div class="overview-event__revenue">
                  <span>{{ money(event.revenueCents) }}</span>
                  <small>выручка</small>
                </div>
              </RouterLink>
            </div>
          </article>

          <article v-if="isAdmin" class="overview-card">
            <div class="overview-card__head">
              <div>
                <h2>Продажи организаторов</h2>
                <p>Выручка и проданные билеты по каждому организатору</p>
              </div>
              <RouterLink to="/admin/organizers" class="overview-card__link">
                Все организаторы
                <i class="bi bi-arrow-right"></i>
              </RouterLink>
            </div>
            <div v-if="data.organizerSales.length === 0" class="overview-empty">
              <i class="bi bi-buildings"></i>
              <p>Организаторы пока не зарегистрированы.</p>
            </div>
            <div v-else class="overview-table-wrap">
              <table class="overview-table">
                <thead>
                  <tr>
                    <th>Организатор</th>
                    <th>Мероприятия</th>
                    <th>Продано</th>
                    <th class="text-end">Выручка</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="organizer in data.organizerSales" :key="organizer.id">
                    <td>
                      <div class="overview-table__name">
                        <span class="overview-avatar">{{ initial(organizer.name) }}</span>
                        <span>
                          <RouterLink :to="`/admin/organizers/${organizer.id}`">{{ organizer.name }}</RouterLink>
                          <small v-if="!organizer.enabled">Вход отключён</small>
                        </span>
                      </div>
                    </td>
                    <td>{{ organizer.eventsCount }}</td>
                    <td>{{ organizer.sold }}</td>
                    <td class="text-end fw-semibold">{{ money(organizer.revenueCents) }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </article>
        </div>

        <div class="overview-column">
          <article class="overview-card">
            <div class="overview-card__head">
              <div>
                <h2>Заказы на подтверждение</h2>
                <p>Покупатели ждут подтверждения билетов</p>
              </div>
              <span v-if="data.summary.pendingOrders" class="overview-count">{{ data.summary.pendingOrders }}</span>
            </div>
            <div v-if="data.pendingOrders.length === 0" class="overview-empty overview-empty--compact">
              <i class="bi bi-check2-circle"></i>
              <p>Все заказы обработаны.</p>
            </div>
            <ul v-else class="overview-list">
              <li v-for="order in data.pendingOrders" :key="order.id">
                <RouterLink :to="{ path: '/admin/orders', query: { q: order.id } }" class="overview-order">
                  <span class="overview-avatar">{{ initial(order.buyerName || 'П') }}</span>
                  <span class="overview-order__text">
                    <span class="overview-order__name">{{ order.buyerName || 'Покупатель' }}</span>
                    <span class="overview-order__meta">
                      {{ order.ticketCount }} {{ ticketWord(order.ticketCount) }}
                      <template v-if="order.concertTitle"> · {{ order.concertTitle }}</template>
                    </span>
                    <span v-if="order.buyerPhone" class="overview-order__meta">{{ order.buyerPhone }}</span>
                  </span>
                  <span class="overview-order__amount">
                    <span>{{ money(order.amountCents) }}</span>
                    <small v-if="order.createdAt">{{ formatDateTime(order.createdAt) }}</small>
                  </span>
                </RouterLink>
              </li>
            </ul>
            <RouterLink v-if="data.pendingOrders.length" to="/admin/orders" class="overview-card__footer">
              Перейти к подтверждению
              <i class="bi bi-arrow-right"></i>
            </RouterLink>
          </article>

          <article class="overview-card">
            <div class="overview-card__head">
              <div>
                <h2>{{ isStaff ? 'Заявки на схемы' : 'Ответы по заявкам на схемы' }}</h2>
                <p>{{ isStaff ? 'Новые заявки организаторов на схемы зала' : 'Статус ваших заявок и ответы администратора' }}</p>
              </div>
              <span v-if="isStaff && data.summary.newSchemeRequests" class="overview-count">{{ data.summary.newSchemeRequests }}</span>
            </div>
            <div v-if="data.schemeRequests.length === 0" class="overview-empty overview-empty--compact">
              <i class="bi bi-inbox"></i>
              <p>{{ isStaff ? 'Новых заявок нет.' : 'Вы ещё не отправляли заявки на схемы.' }}</p>
              <RouterLink v-if="!isStaff" to="/admin/schemes" class="overview-card__link">Открыть библиотеку схем</RouterLink>
            </div>
            <ul v-else class="overview-list">
              <li v-for="request in data.schemeRequests" :key="request.id">
                <RouterLink :to="isStaff ? '/admin/scheme-requests' : '/admin/my-scheme-requests'" class="overview-request">
                  <span class="overview-request__top">
                    <span class="overview-request__title">{{ request.title }}</span>
                    <span class="overview-status" :class="`overview-status--${request.status.toLowerCase()}`">
                      {{ requestStatus(request.status) }}
                    </span>
                  </span>
                  <span v-if="isStaff && request.organizerName" class="overview-request__meta">{{ request.organizerName }}</span>
                  <span v-if="!isStaff && request.adminComment" class="overview-request__comment">
                    <i class="bi bi-chat-left-text"></i>
                    {{ request.adminComment }}
                  </span>
                  <span v-if="request.schemeName" class="overview-request__meta">
                    <i class="bi bi-diagram-3"></i>{{ request.schemeName }}
                  </span>
                  <span v-if="request.updatedAt" class="overview-request__meta">Обновлено {{ formatDateTime(request.updatedAt) }}</span>
                </RouterLink>
              </li>
            </ul>
          </article>

          <article v-if="isAdmin" class="overview-card">
            <div class="overview-card__head">
              <div>
                <h2>Новые организаторы</h2>
                <p>Последние зарегистрированные организаторы</p>
              </div>
            </div>
            <div v-if="data.recentOrganizers.length === 0" class="overview-empty overview-empty--compact">
              <i class="bi bi-person-plus"></i>
              <p>Организаторов пока нет.</p>
            </div>
            <ul v-else class="overview-list">
              <li v-for="organizer in data.recentOrganizers" :key="organizer.id">
                <RouterLink :to="`/admin/organizers/${organizer.id}`" class="overview-order">
                  <span class="overview-avatar">{{ initial(organizer.name) }}</span>
                  <span class="overview-order__text">
                    <span class="overview-order__name">{{ organizer.name }}</span>
                    <span class="overview-order__meta">
                      {{ organizer.eventsCount }} {{ eventWord(organizer.eventsCount) }}
                      <template v-if="organizer.createdAt"> · с {{ formatDate(organizer.createdAt) }}</template>
                    </span>
                  </span>
                  <span class="overview-status" :class="organizer.enabled ? 'overview-status--live' : 'overview-status--hidden'">
                    {{ organizer.enabled ? 'Активен' : 'Отключён' }}
                  </span>
                </RouterLink>
              </li>
            </ul>
          </article>

          <article class="overview-card overview-card--quick">
            <div class="overview-card__head">
              <div>
                <h2>Быстрые действия</h2>
              </div>
            </div>
            <div class="overview-quick">
              <RouterLink to="/admin/concerts"><i class="bi bi-calendar-plus"></i><span>Мероприятия</span></RouterLink>
              <RouterLink to="/admin/schemes"><i class="bi bi-collection"></i><span>Библиотека схем</span></RouterLink>
              <RouterLink to="/admin/refunds"><i class="bi bi-arrow-counterclockwise"></i><span>Возврат билета</span></RouterLink>
              <RouterLink to="/admin/reports"><i class="bi bi-bar-chart"></i><span>Отчёты</span></RouterLink>
              <RouterLink to="/admin/payouts"><i class="bi bi-cash-stack"></i><span>Выплаты</span></RouterLink>
              <RouterLink to="/admin/mailings"><i class="bi bi-envelope"></i><span>Рассылки</span></RouterLink>
              <RouterLink to="/admin/action-log"><i class="bi bi-journal-text"></i><span>Журнал</span></RouterLink>
              <RouterLink to="/checkin"><i class="bi bi-qr-code-scan"></i><span>Проверка билетов</span></RouterLink>
            </div>
          </article>
        </div>
      </div>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { RouterLink } from 'vue-router';
import { useAdminStore } from '../stores/adminStore';
import { fetchAdminOverview, type AdminOverview, type OverviewEvent } from '../services/adminOverview';

const adminStore = useAdminStore();
const data = ref<AdminOverview | null>(null);
const loading = ref(false);
const error = ref('');

const isAdmin = computed(() => adminStore.roles.includes('ROLE_ADMIN'));
const isStaff = computed(() => isAdmin.value || adminStore.roles.includes('ROLE_MANAGER'));

const displayName = computed(() => {
  if (adminStore.organizerName) return adminStore.organizerName;
  try {
    const payload = adminStore.token.split('.')[1];
    const parsed = JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/'))) as { sub?: unknown };
    return typeof parsed.sub === 'string' ? parsed.sub : '';
  } catch {
    return '';
  }
});

const greeting = computed(() => {
  const hour = Number(new Intl.DateTimeFormat('ru-RU', { timeZone: 'Europe/Moscow', hour: 'numeric', hourCycle: 'h23' }).format(new Date()));
  const hello = hour < 6 ? 'Доброй ночи' : hour < 12 ? 'Доброе утро' : hour < 18 ? 'Добрый день' : 'Добрый вечер';
  return displayName.value ? `${hello}, ${displayName.value}` : hello;
});

const todayLabel = computed(() => {
  const label = new Intl.DateTimeFormat('ru-RU', {
    timeZone: 'Europe/Moscow',
    weekday: 'long',
    day: 'numeric',
    month: 'long'
  }).format(new Date());
  return label.charAt(0).toUpperCase() + label.slice(1);
});

const todayKey = computed(() =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Moscow', year: 'numeric', month: '2-digit', day: '2-digit' }).format(new Date())
);

const weekSold = computed(() => data.value?.salesByDay.reduce((sum, day) => sum + day.sold, 0) ?? 0);
const weekRevenue = computed(() => data.value?.salesByDay.reduce((sum, day) => sum + day.revenueCents, 0) ?? 0);
const maxDaySold = computed(() => Math.max(1, ...(data.value?.salesByDay.map((day) => day.sold) ?? [1])));

const barHeight = (sold: number) => (sold === 0 ? 4 : Math.max(10, Math.round((sold / maxDaySold.value) * 100)));

const money = (cents: number) =>
  new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB', maximumFractionDigits: 0 }).format((cents || 0) / 100);

const plural = (count: number, forms: [string, string, string]) => {
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (mod10 === 1 && mod100 !== 11) return forms[0];
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return forms[1];
  return forms[2];
};
const ticketWord = (count: number) => plural(count, ['билет', 'билета', 'билетов']);
const eventWord = (count: number) => plural(count, ['мероприятие', 'мероприятия', 'мероприятий']);

const dayDate = (value: string) => new Date(`${value.slice(0, 10)}T12:00:00+03:00`);
const formatWeekday = (value: string) => new Intl.DateTimeFormat('ru-RU', { weekday: 'short', timeZone: 'Europe/Moscow' }).format(dayDate(value));
const formatShortDate = (value: string) => new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'short', timeZone: 'Europe/Moscow' }).format(dayDate(value));
const formatDay = formatShortDate;

const formatDate = (value: string) =>
  new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'Europe/Moscow' }).format(new Date(value));
const formatDateTime = (value: string) =>
  new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Moscow' }).format(new Date(value));

const eventDay = (value: string | null) =>
  value ? new Intl.DateTimeFormat('ru-RU', { day: '2-digit', timeZone: 'Europe/Moscow' }).format(new Date(value)) : '—';
const eventMonth = (value: string | null) =>
  value ? new Intl.DateTimeFormat('ru-RU', { month: 'short', timeZone: 'Europe/Moscow' }).format(new Date(value)).replace('.', '') : '';
const eventTime = (value: string) =>
  new Intl.DateTimeFormat('ru-RU', { hour: '2-digit', minute: '2-digit', timeZone: 'Europe/Moscow' }).format(new Date(value));

const posterStyle = (url: string | null) => (url ? { backgroundImage: `url("${url}")` } : {});

const soldPercent = (event: OverviewEvent) => {
  if (!event.capacity) return 0;
  return Math.min(100, Math.round((event.sold / event.capacity) * 100));
};

const initial = (value: string) => value.trim().charAt(0).toUpperCase() || '•';

const requestStatus = (status: string) =>
  ({
    NEW: 'Новая',
    IN_PROGRESS: 'В работе',
    DONE: 'Готова',
    REJECTED: 'Отклонена'
  })[status] || status;

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    data.value = await fetchAdminOverview(adminStore.roles, adminStore.organizerName);
  } catch {
    error.value = 'Не удалось загрузить данные обзора. Проверьте соединение и повторите.';
  } finally {
    loading.value = false;
  }
};

onMounted(load);
</script>

<style scoped>
.overview {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.overview__header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 24px;
}

.overview__eyebrow {
  margin: 0 0 6px;
  font-size: 0.78rem;
  font-weight: 600;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  color: #7b7f77;
}

.overview__title {
  margin: 0;
  font-size: 1.85rem;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.overview__subtitle {
  margin: 6px 0 0;
  color: #6d716a;
  font-size: 0.95rem;
}

.overview__actions {
  display: flex;
  gap: 10px;
  flex-shrink: 0;
}

.overview__button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 42px;
  padding: 0 16px;
  border-radius: 12px;
  font-size: 0.9rem;
  font-weight: 600;
  white-space: nowrap;
  text-decoration: none;
  border: 1px solid transparent;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.overview__button--primary {
  background: var(--ink);
  color: #fff;
}

.overview__button--primary:hover {
  background: var(--lime);
  color: #000;
}

.overview__button--ghost {
  background: #fff;
  border-color: #dedfd9;
  color: #141414;
}

.overview__button--ghost:hover:not(:disabled) {
  background: var(--lime);
  border-color: var(--lime);
  color: #000;
}

.is-spinning {
  animation: overview-spin 0.9s linear infinite;
}

@keyframes overview-spin {
  to { transform: rotate(360deg); }
}

.overview__error {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
  padding: 12px 16px;
  border: 1px solid #f1c4c0;
  border-radius: 14px;
  background: #fff4f3;
  color: #9f231b;
}

.overview__error span {
  flex: 1;
}

.overview-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 20px;
}

.overview-metric {
  position: relative;
  display: flex;
  flex-direction: column;
  min-height: 158px;
  padding: 20px;
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  background: #fff;
  color: inherit;
  text-decoration: none;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.03);
  transition: transform 0.16s ease, box-shadow 0.16s ease, border-color 0.16s ease;
}

a.overview-metric:hover {
  transform: translateY(-2px);
  border-color: var(--lime);
  box-shadow: 0 12px 28px rgba(0, 0, 0, 0.08);
}

.overview-metric__icon {
  width: 42px;
  height: 42px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 16px;
  border-radius: 12px;
  background: var(--ink);
  color: var(--lime);
  font-size: 1.15rem;
}

.overview-metric__label {
  font-size: 0.86rem;
  color: #6d716a;
}

.overview-metric__value {
  margin-top: 4px;
  font-size: 1.75rem;
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.2;
}

.overview-metric__value small {
  font-size: 0.95rem;
  font-weight: 500;
  color: #6d716a;
}

.overview-metric__hint {
  margin-top: auto;
  padding-top: 8px;
  font-size: 0.82rem;
  color: #858980;
}

.overview-metric--accent {
  background:
    radial-gradient(circle at 100% 0%, rgba(219, 255, 6, 0.22), transparent 55%),
    var(--ink);
  border-color: var(--ink);
  color: #fff;
}

.overview-metric--accent .overview-metric__icon {
  background: var(--lime);
  color: #000;
}

.overview-metric--accent .overview-metric__label,
.overview-metric--accent .overview-metric__hint {
  color: rgba(255, 255, 255, 0.62);
}

.overview-metric--attention {
  border-color: #e7ee9a;
  background: linear-gradient(180deg, #fcffe8, #fff);
}

.overview-skeleton {
  background: linear-gradient(90deg, #eceee8 25%, #f6f7f3 50%, #eceee8 75%);
  background-size: 200% 100%;
  animation: overview-shimmer 1.3s infinite;
}

@keyframes overview-shimmer {
  to { background-position: -200% 0; }
}

.overview-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.7fr) minmax(320px, 1fr);
  gap: 20px;
  align-items: start;
}

.overview-column {
  display: flex;
  flex-direction: column;
  gap: 20px;
  min-width: 0;
}

.overview-card {
  padding: 22px;
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  background: #fff;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.03);
}

.overview-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}

.overview-card__head h2 {
  margin: 0;
  font-size: 1.08rem;
  font-weight: 700;
}

.overview-card__head p {
  margin: 3px 0 0;
  font-size: 0.84rem;
  color: #7b7f77;
}

.overview-card__link,
.overview-card__footer {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #141414;
  font-size: 0.86rem;
  font-weight: 600;
  text-decoration: none;
  white-space: nowrap;
}

.overview-card__link:hover,
.overview-card__footer:hover {
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
}

.overview-card__footer {
  justify-content: center;
  width: 100%;
  margin-top: 14px;
  padding: 11px;
  border-radius: 12px;
  background: var(--ink);
  color: #fff;
}

.overview-card__footer:hover {
  background: var(--lime);
  color: #000;
  text-decoration: none;
}

.overview-card__total {
  padding: 6px 12px;
  border-radius: 999px;
  background: #f3f4ef;
  font-size: 0.82rem;
  font-weight: 600;
  white-space: nowrap;
}

.overview-count {
  min-width: 28px;
  height: 28px;
  padding: 0 8px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--lime);
  color: #000;
  font-weight: 700;
  font-size: 0.82rem;
}

.overview-chart {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 12px;
  height: 210px;
}

.overview-chart__item {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 0;
}

.overview-chart__value {
  height: 20px;
  font-size: 0.8rem;
  font-weight: 700;
}

.overview-chart__track {
  flex: 1;
  width: 100%;
  max-width: 46px;
  display: flex;
  align-items: flex-end;
  border-radius: 10px;
  background: #f4f5f0;
  overflow: hidden;
}

.overview-chart__bar {
  width: 100%;
  border-radius: 10px 10px 0 0;
  background: var(--ink);
  transition: height 0.3s ease;
}

.overview-chart__bar.is-today {
  background: var(--lime);
  box-shadow: inset 0 0 0 1px #0b0b0b;
}

.overview-chart__bar.is-empty {
  background: #dfe1d9;
}

.overview-chart__day {
  margin-top: 8px;
  font-size: 0.78rem;
  font-weight: 600;
  text-transform: capitalize;
}

.overview-chart__day.is-today {
  padding: 0 6px;
  border-radius: 6px;
  background: var(--lime);
}

.overview-chart__date {
  font-size: 0.72rem;
  color: #8a8e86;
}

.overview-chart__empty {
  margin: 14px 0 0;
  text-align: center;
  color: #858980;
  font-size: 0.86rem;
}

.overview-events {
  display: flex;
  flex-direction: column;
}

.overview-event {
  display: grid;
  grid-template-columns: 54px 64px minmax(0, 1fr) auto;
  align-items: center;
  gap: 16px;
  padding: 14px 10px;
  border-top: 1px solid #eeefe9;
  border-radius: 14px;
  color: inherit;
  text-decoration: none;
  transition: background-color 0.16s ease;
}

.overview-event:first-child {
  border-top: 0;
}

.overview-event:hover {
  background: #f8f9f2;
}

.overview-event__date {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 58px;
  border-radius: 14px;
  background: var(--ink);
  color: #fff;
}

.overview-event__day {
  font-size: 1.2rem;
  font-weight: 700;
  line-height: 1;
  color: var(--lime);
}

.overview-event__month {
  margin-top: 3px;
  font-size: 0.72rem;
  text-transform: uppercase;
  color: rgba(255, 255, 255, 0.7);
}

.overview-event__poster {
  width: 64px;
  height: 58px;
  border-radius: 12px;
  background: #eef0e8 center / cover no-repeat;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #a3a79e;
  font-size: 1.2rem;
}

.overview-event__info {
  min-width: 0;
}

.overview-event__title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.overview-event__title {
  font-weight: 650;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.overview-event__meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
  margin-top: 4px;
  font-size: 0.8rem;
  color: #74786f;
}

.overview-event__meta i {
  margin-right: 4px;
}

.overview-event__progress {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 8px;
  font-size: 0.76rem;
  color: #74786f;
  white-space: nowrap;
}

.overview-progress {
  flex: 1;
  max-width: 220px;
  height: 6px;
  border-radius: 999px;
  background: #eceee7;
  overflow: hidden;
}

.overview-progress__bar {
  height: 100%;
  border-radius: inherit;
  background: var(--ink);
}

.overview-event:hover .overview-progress__bar {
  background: #9dbb00;
}

.overview-event__revenue {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  font-weight: 700;
  white-space: nowrap;
}

.overview-event__revenue small {
  font-weight: 400;
  font-size: 0.74rem;
  color: #8a8e86;
}

.overview-status {
  display: inline-flex;
  align-items: center;
  flex-shrink: 0;
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 0.72rem;
  font-weight: 600;
  background: #eef0e8;
  color: #4d514a;
}

.overview-status--live,
.overview-status--done {
  background: #e5f6ec;
  color: #17693c;
}

.overview-status--hidden,
.overview-status--rejected {
  background: #eceeeb;
  color: #62665f;
}

.overview-status--new {
  background: var(--lime);
  color: #000;
}

.overview-status--in_progress {
  background: #fff3d6;
  color: #8a5a00;
}

.overview-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 32px 16px;
  text-align: center;
  color: #74786f;
}

.overview-empty i {
  width: 52px;
  height: 52px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: #f3f4ef;
  color: #0b0b0b;
  font-size: 1.4rem;
}

.overview-empty p {
  margin: 0;
}

.overview-empty--compact {
  padding: 20px 12px;
}

.overview-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.overview-order,
.overview-request {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 10px;
  border-radius: 14px;
  color: inherit;
  text-decoration: none;
  transition: background-color 0.16s ease;
}

.overview-request {
  flex-direction: column;
  align-items: stretch;
  gap: 5px;
  border: 1px solid #eeefe9;
}

.overview-order:hover,
.overview-request:hover {
  background: #f8f9f2;
}

.overview-avatar {
  width: 38px;
  height: 38px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 12px;
  background: var(--ink);
  color: var(--lime);
  font-weight: 700;
}

.overview-order__text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  flex: 1;
}

.overview-order__name {
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.overview-order__meta,
.overview-request__meta {
  font-size: 0.78rem;
  color: #7b7f77;
}

.overview-order__amount {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  font-weight: 700;
  white-space: nowrap;
}

.overview-order__amount small {
  font-weight: 400;
  font-size: 0.72rem;
  color: #8a8e86;
}

.overview-request__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.overview-request__title {
  font-weight: 600;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.overview-request__comment {
  padding: 8px 10px;
  border-radius: 10px;
  background: #f7fbd9;
  font-size: 0.82rem;
  color: #30332d;
}

.overview-request__comment i,
.overview-request__meta i {
  margin-right: 6px;
}

.overview-table-wrap {
  overflow-x: auto;
}

.overview-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 0.9rem;
}

.overview-table th {
  padding: 8px 10px;
  border-bottom: 1px solid #e8e9e3;
  text-align: left;
  font-size: 0.74rem;
  font-weight: 600;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: #858980;
}

.overview-table td {
  padding: 12px 10px;
  border-bottom: 1px solid #f0f1eb;
}

.overview-table tr:last-child td {
  border-bottom: 0;
}

.overview-table__name {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 600;
}

.overview-table__name a {
  color: inherit;
  text-decoration: none;
}

.overview-table__name a:hover {
  text-decoration: underline;
  text-decoration-color: #dbff06;
  text-decoration-thickness: 3px;
}

.overview-table__name small {
  display: block;
  font-weight: 400;
  color: #9a4a44;
  font-size: 0.74rem;
}

.overview-quick {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.overview-quick a {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px;
  border: 1px solid #e8e9e3;
  border-radius: 14px;
  color: #141414;
  text-decoration: none;
  font-size: 0.88rem;
  font-weight: 600;
  transition: background-color 0.16s ease, border-color 0.16s ease;
}

.overview-quick a i {
  width: 34px;
  height: 34px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 10px;
  background: var(--ink);
  color: var(--lime);
}

.overview-quick a:hover {
  background: var(--lime);
  border-color: var(--lime);
}

@media (max-width: 1399.98px) {
  .overview-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 1199.98px) {
  .overview-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767.98px) {
  .overview {
    padding: 18px 14px 36px;
  }

  .overview__header {
    flex-direction: column;
    align-items: stretch;
  }

  .overview__title {
    font-size: 1.5rem;
  }

  .overview__actions .overview__button {
    flex: 1;
  }

  .overview-metrics {
    gap: 10px;
  }

  .overview-metric {
    min-height: 140px;
    padding: 14px;
  }

  .overview-metric__value {
    font-size: 1.35rem;
  }

  .overview-card {
    padding: 16px;
  }

  .overview-card__head {
    flex-direction: column;
  }

  .overview-chart {
    gap: 6px;
    height: 180px;
  }

  .overview-event {
    grid-template-columns: 48px minmax(0, 1fr);
    gap: 12px;
  }

  .overview-event__poster,
  .overview-event__revenue {
    display: none;
  }

  .overview-event__date {
    height: 52px;
  }
}
</style>
