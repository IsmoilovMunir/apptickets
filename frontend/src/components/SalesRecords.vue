<template>
  <section class="sales" :class="{ 'sales--embedded': embedded }">
    <header v-if="!embedded" class="sales__header">
      <div>
        <h1>{{ pageTitle }}</h1>
        <p>{{ pageDescription }}</p>
      </div>
      <button type="button" class="sales-btn sales-btn--ghost" :disabled="loading" @click="load">
        <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
        Обновить
      </button>
    </header>

    <div v-if="embedded" class="sales__embedded-head">
      <div>
        <h2>{{ pageTitle }}</h2>
        <p>{{ pageDescription }}</p>
      </div>
      <div class="sales__embedded-actions">
        <RouterLink v-if="mode !== 'refunds'" :to="`/admin/concerts/${concertId}?tab=${mode === 'orders' ? 'tickets' : 'orders'}`" class="sales-btn sales-btn--ghost sales-btn--small">
          {{ mode === 'orders' ? 'Билеты мероприятия' : 'Заказы мероприятия' }}
        </RouterLink>
        <button type="button" class="sales-btn sales-btn--ghost sales-btn--small" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
      </div>
    </div>

    <div v-if="error" class="sales-alert sales-alert--error">
      <i class="bi bi-exclamation-triangle"></i>
      <span>{{ error }}</span>
    </div>
    <div v-if="notice" class="sales-alert sales-alert--success">
      <i class="bi bi-check-circle"></i>
      <span>{{ notice }}</span>
    </div>

    <div class="sales-summary">
      <button
        v-for="item in summary"
        :key="item.key"
        type="button"
        class="sales-summary__item"
        :class="{ 'is-active': statusFilter === item.key }"
        @click="statusFilter = item.key"
      >
        <span>{{ item.label }}</span>
        <strong>{{ item.count }}</strong>
      </button>
    </div>

    <div class="sales-filters">
      <label class="sales-search">
        <i class="bi bi-search"></i>
        <input
          v-model="search"
          type="search"
          :placeholder="mode === 'tickets' ? 'Покупатель, телефон, номер билета или заказа' : mode === 'refunds' ? 'Покупатель, телефон или номер билета' : 'Покупатель, телефон или номер заказа'"
          aria-label="Поиск покупателя"
        />
        <button v-if="search" type="button" aria-label="Очистить поиск" @click="search = ''">
          <i class="bi bi-x"></i>
        </button>
      </label>

      <select v-if="!embedded && !concertId" v-model="eventFilter" class="sales-select" aria-label="Мероприятие">
        <option value="">Все мероприятия</option>
        <option v-for="event in visibleEvents" :key="event.id" :value="String(event.id)">{{ event.title }}</option>
        <option v-if="hasUnknownEvent" value="unknown">Мероприятие не определено</option>
      </select>

      <select v-model="statusFilter" class="sales-select" aria-label="Статус">
        <option value="all">Все статусы</option>
        <option v-for="item in statusOptions" :key="item.key" :value="item.key">{{ item.label }}</option>
      </select>

      <label class="sales-date">
        <span>С</span>
        <input v-model="dateFrom" type="date" aria-label="Дата с" />
      </label>
      <label class="sales-date">
        <span>По</span>
        <input v-model="dateTo" type="date" aria-label="Дата по" />
      </label>

      <button v-if="filtersActive" type="button" class="sales-reset" @click="resetFilters">Сбросить</button>
    </div>

    <div v-if="loading && tickets.length === 0" class="sales-list">
      <div v-for="n in 4" :key="n" class="sales-row sales-skeleton"></div>
    </div>

    <div v-else-if="mode === 'orders' && filteredOrders.length === 0" class="sales-empty">
      <span><i class="bi bi-receipt"></i></span>
      <h2>{{ orders.length ? 'Заказы не найдены' : 'Заказов пока нет' }}</h2>
      <p>{{ orders.length ? 'Измените фильтры или поисковый запрос.' : 'Здесь появятся заказы покупателей: имя, телефон, места, сумма и статус.' }}</p>
      <button v-if="filtersActive" type="button" class="sales-btn sales-btn--ghost" @click="resetFilters">Сбросить фильтры</button>
    </div>

    <div v-else-if="mode !== 'orders' && filteredTickets.length === 0" class="sales-empty">
      <span><i :class="mode === 'refunds' ? 'bi bi-arrow-counterclockwise' : 'bi bi-ticket-perforated'"></i></span>
      <h2>{{ mode === 'refunds' ? 'Билеты не найдены' : visibleTickets.length ? 'Билеты не найдены' : 'Билетов пока нет' }}</h2>
      <p v-if="mode === 'refunds'">{{ filtersActive ? 'Измените фильтры или поисковый запрос.' : 'Здесь можно найти проданный билет и оформить возврат. Возвращённые билеты остаются в списке.' }}</p>
      <p v-else>{{ visibleTickets.length ? 'Измените фильтры или поисковый запрос.' : 'Здесь появятся проданные, забронированные, использованные и отменённые билеты.' }}</p>
      <button v-if="filtersActive" type="button" class="sales-btn sales-btn--ghost" @click="resetFilters">Сбросить фильтры</button>
    </div>

    <div v-else-if="mode === 'orders'" class="sales-list">
      <div class="sales-list__head sales-list__head--orders" aria-hidden="true">
        <span>Заказ и покупатель</span>
        <span>Мероприятие</span>
        <span>Места</span>
        <span>Сумма</span>
        <span>Статус</span>
        <span></span>
      </div>
      <article v-for="order in filteredOrders" :key="order.id" class="sales-row sales-row--orders">
        <div class="sales-row__main">
          <span class="sales-row__label">Заказ</span>
          <button type="button" class="sales-row__title" @click="openOrder(order)">
            <strong>{{ order.buyerName || 'Покупатель не указан' }}</strong>
            <span>{{ order.buyerPhone || 'Телефон не указан' }}</span>
            <small>№ {{ publicOrderNumber(order.id) }} · {{ formatDateTime(order.date) }}</small>
          </button>
        </div>
        <div class="sales-row__cell">
          <span class="sales-row__label">Мероприятие</span>
          <RouterLink v-if="order.concertId" :to="`/admin/concerts/${order.concertId}`" class="sales-link">{{ order.concertTitle }}</RouterLink>
          <span v-else class="sales-muted">Не определено</span>
        </div>
        <div class="sales-row__cell">
          <span class="sales-row__label">Места</span>
          <strong>{{ order.tickets.length }}</strong>
          <span class="sales-muted">{{ seatSummary(order.tickets) }}</span>
        </div>
        <div class="sales-row__cell">
          <span class="sales-row__label">Сумма</span>
          <strong>{{ money(order.total) }}</strong>
        </div>
        <div class="sales-row__cell">
          <span class="sales-row__label">Статус</span>
          <span class="sales-status" :class="`sales-status--${order.status}`">
            <i :class="orderStatus(order.status).icon"></i>
            {{ orderStatus(order.status).label }}
          </span>
          <span class="sales-status" :class="`sales-status--pay-${order.paymentStatus.toLowerCase()}`">
            {{ paymentStatusLabel(order.paymentStatus) }}
          </span>
          <span v-if="order.receiptSubmitted" class="sales-status sales-status--receipt">Чек загружен</span>
          <span v-if="order.bankMatched && order.paymentStatus === 'AWAITING'" class="sales-status sales-status--matched">Перевод найден</span>
        </div>
        <div class="sales-row__actions">
          <button type="button" class="sales-btn sales-btn--primary sales-btn--small" @click="openOrder(order)">Открыть</button>
        </div>
      </article>
    </div>

    <div v-else class="sales-list">
      <div class="sales-list__head sales-list__head--tickets" aria-hidden="true">
        <span>Билет и покупатель</span>
        <span>Мероприятие</span>
        <span>Место</span>
        <span>Цена</span>
        <span>Статус</span>
        <span></span>
      </div>
      <article v-for="ticket in filteredTickets" :key="ticket.id" class="sales-row sales-row--tickets">
        <div class="sales-row__main">
          <span class="sales-row__label">Билет</span>
          <strong>{{ ticket.buyerName || 'Покупатель не указан' }}</strong>
          <span>{{ ticket.buyerPhone || 'Телефон не указан' }}</span>
          <small>Билет {{ shortId(ticket.id) }} · {{ formatDateTime(ticket.issuedAt) }}</small>
        </div>
        <div class="sales-row__cell">
          <span class="sales-row__label">Мероприятие</span>
          <RouterLink v-if="eventOf(ticket).id" :to="`/admin/concerts/${eventOf(ticket).id}`" class="sales-link">{{ eventOf(ticket).title }}</RouterLink>
          <span v-else class="sales-muted">Не определено</span>
        </div>
        <div class="sales-row__cell">
          <span class="sales-row__label">Место</span>
          <span>{{ ticket.seat ? formatSeatPlace(ticket.seat) : 'Место освобождено' }}</span>
          <small v-if="ticket.seat?.categoryName" class="sales-muted">{{ ticket.seat.categoryName }}</small>
        </div>
        <div class="sales-row__cell">
          <span class="sales-row__label">Цена</span>
          <strong>{{ ticket.seat ? money(ticket.seat.priceCents) : '—' }}</strong>
        </div>
        <div class="sales-row__cell">
          <span class="sales-row__label">Статус</span>
          <span class="sales-status" :class="`sales-status--ticket-${ticket.status.toLowerCase()}`">
            <i :class="ticketStatus(ticket.status, ticket).icon"></i>
            {{ ticketStatus(ticket.status, ticket).label }}
          </span>
        </div>
        <div class="sales-row__actions">
          <button type="button" class="sales-btn sales-btn--ghost sales-btn--small" @click="openOrderById(ticket.reservationId)">
            {{ mode === 'refunds' && ticket.status === 'SOLD' ? 'Возврат' : 'Заказ' }}
          </button>
        </div>
      </article>
    </div>

    <div v-if="selectedOrder" class="order-backdrop" @click.self="closeOrder">
      <aside class="order-card" role="dialog" aria-modal="true" aria-label="Карточка заказа">
        <header class="order-card__head">
          <div>
            <p>Заказ № {{ publicOrderNumber(selectedOrder.id) }}</p>
            <h2>{{ selectedOrder.buyerName || 'Покупатель не указан' }}</h2>
            <span class="sales-status" :class="`sales-status--${selectedOrder.status}`">
              <i :class="orderStatus(selectedOrder.status).icon"></i>
              {{ orderStatus(selectedOrder.status).label }}
            </span>
            <span class="sales-status" :class="`sales-status--pay-${selectedOrder.paymentStatus.toLowerCase()}`">
              {{ paymentStatusLabel(selectedOrder.paymentStatus) }}
            </span>
          </div>
          <button type="button" class="order-card__close" aria-label="Закрыть" @click="closeOrder">
            <i class="bi bi-x-lg"></i>
          </button>
        </header>

        <dl class="order-card__facts">
          <div>
            <dt>Телефон</dt>
            <dd><a v-if="selectedOrder.buyerPhone" :href="`tel:${selectedOrder.buyerPhone}`">{{ selectedOrder.buyerPhone }}</a><template v-else>—</template></dd>
          </div>
          <div v-if="selectedOrder.buyerEmail">
            <dt>Почта</dt>
            <dd><a :href="`mailto:${selectedOrder.buyerEmail}`">{{ selectedOrder.buyerEmail }}</a></dd>
          </div>
          <div>
            <dt>Мероприятие</dt>
            <dd>
              <RouterLink v-if="selectedOrder.concertId" :to="`/admin/concerts/${selectedOrder.concertId}`">{{ selectedOrder.concertTitle }}</RouterLink>
              <template v-else>Не определено</template>
            </dd>
          </div>
          <div>
            <dt>Дата заказа</dt>
            <dd>{{ formatDateTime(selectedOrder.date) }}</dd>
          </div>
          <div>
            <dt>Сумма</dt>
            <dd>{{ money(selectedOrder.total) }}</dd>
          </div>
          <div>
            <dt>Оплата</dt>
            <dd>
              {{ paymentStatusLabel(selectedOrder.paymentStatus) }}
              <template v-if="selectedOrder.paymentMethod"> · {{ paymentMethodLabel(selectedOrder.paymentMethod) }}</template>
            </dd>
          </div>
          <div>
            <dt>Номер заказа</dt>
            <dd class="order-card__id">
              <span>{{ publicOrderNumber(selectedOrder.id) }}</span>
              <button type="button" @click="copyId(publicOrderNumber(selectedOrder.id))">{{ copied ? 'Скопировано' : 'Копировать' }}</button>
            </dd>
          </div>
        </dl>

        <section class="order-card__receipt">
          <h3>Чек перевода</h3>
          <p v-if="receiptLoading" class="sales-muted">Открываем чек…</p>
          <p v-else-if="receiptError" class="sales-muted">{{ receiptError }}</p>
          <template v-else-if="receiptUrl">
            <p class="sales-muted">Скриншот — подсказка. Билеты подтверждайте после поступления перевода в банке.</p>
            <p v-if="receiptCheckNote" class="order-card__receipt-check" :class="`order-card__receipt-check--${receiptCheckClass}`">
              <strong>{{ receiptCheckHeading }}.</strong>
              {{ receiptCheckNote }}
            </p>
            <img v-if="receiptIsImage" :src="receiptUrl" alt="Чек перевода" class="order-card__receipt-image" />
            <iframe v-else-if="receiptIsPdf" :src="receiptUrl" class="order-card__receipt-pdf" title="Чек перевода"></iframe>
            <a :href="receiptUrl" target="_blank" rel="noopener" class="sales-link">Открыть чек в новой вкладке</a>
          </template>
          <p v-else class="sales-muted">Покупатель ещё не загрузил чек.</p>
          <p v-if="!receiptUrl && receiptCheckNote" class="order-card__receipt-check" :class="`order-card__receipt-check--${receiptCheckClass}`">
            <strong>{{ receiptCheckHeading }}.</strong>
            {{ receiptCheckNote }}
          </p>
          <p v-if="selectedOrder.paymentStatus === 'AWAITING' && !canConfirmOrder" class="sales-muted">
            Сначала откройте банк и отметьте, что перевод найден. Скриншот чека оплату не подтверждает.
          </p>
          <p v-else-if="selectedOrder.bankMatched && selectedOrder.paymentStatus === 'AWAITING'" class="sales-muted">
            Перевод отмечен как найденный в банке. Теперь заказ можно подтвердить.
          </p>
        </section>

        <section class="order-card__tickets">
          <h3>Билеты заказа · {{ selectedOrder.tickets.length }}</h3>
          <article v-for="ticket in selectedOrder.tickets" :key="ticket.id" class="order-ticket">
            <label v-if="selectable(ticket)" class="order-ticket__check">
              <input v-model="selectedTicketIds" type="checkbox" :value="ticket.id" :aria-label="`Выбрать билет ${shortId(ticket.id)}`" />
            </label>
            <div class="order-ticket__body">
              <strong>{{ ticket.seat ? formatSeatPlace(ticket.seat) : 'Место освобождено' }}</strong>
              <span>
                {{ ticket.seat?.categoryName || 'Категория не указана' }}
                <template v-if="ticket.seat"> · {{ money(ticket.seat.priceCents) }}</template>
              </span>
              <small>Билет {{ shortId(ticket.id) }}</small>
            </div>
            <span class="sales-status" :class="`sales-status--ticket-${ticket.status.toLowerCase()}`">
              {{ ticketStatus(ticket.status, ticket).label }}
            </span>
            <a v-if="ticket.qrCodeUrl && (ticket.status === 'SOLD' || ticket.status === 'USED')" :href="ticket.qrCodeUrl" target="_blank" rel="noopener" class="order-ticket__qr" title="Открыть QR-код">
              <i class="bi bi-qr-code"></i>
            </a>
          </article>
        </section>

        <div v-if="pendingAction" class="order-action">
          <strong>{{ pendingAction.title }}</strong>
          <p>{{ pendingAction.description }}</p>
          <label v-if="pendingAction.needsReason">
            <span>Причина{{ pendingAction.kind === 'refund' ? ' *' : '' }}</span>
            <input v-model="actionReason" type="text" :placeholder="pendingAction.kind === 'refund' ? 'Например, покупатель отказался от билета' : 'Комментарий'" />
          </label>
          <div class="order-action__buttons">
            <button
              type="button"
              class="sales-btn"
              :class="pendingAction.kind === 'confirm' ? 'sales-btn--primary' : 'sales-btn--danger'"
              :disabled="actionLoading || (pendingAction.kind === 'refund' && !actionReason.trim())"
              @click="runAction"
            >
              <span v-if="actionLoading" class="spinner-border spinner-border-sm"></span>
              {{ pendingAction.confirmLabel }}
            </button>
            <button type="button" class="sales-btn sales-btn--ghost" :disabled="actionLoading" @click="pendingAction = null">Отмена</button>
          </div>
        </div>

        <footer v-else class="order-card__footer">
          <p v-if="actionTargets.length">
            {{ selectedTicketIds.length ? `Выбрано билетов: ${selectedTicketIds.length}` : 'Действие применится ко всем подходящим билетам заказа. Отметьте билеты, если нужно обработать только часть.' }}
          </p>
          <p v-else>Для этого заказа нет действий: все билеты использованы или отменены.</p>
          <div class="order-card__buttons">
            <button
              v-if="reservedTargets.length && selectedOrder.paymentStatus === 'AWAITING' && !selectedOrder.bankMatched"
              type="button"
              class="sales-btn sales-btn--primary"
              :disabled="actionLoading"
              @click="markFound"
            >
              <i class="bi bi-bank"></i>
              Перевод найден в банке
            </button>
            <button
              v-if="reservedTargets.length"
              type="button"
              class="sales-btn sales-btn--primary"
              :disabled="!canConfirmOrder"
              @click="askAction('confirm')"
            >
              <i class="bi bi-check-lg"></i>
              Подтвердить{{ actionScopeLabel(reservedTargets.length) }}
            </button>
            <button v-if="reservedTargets.length" type="button" class="sales-btn sales-btn--ghost" @click="askAction('cancel')">
              <i class="bi bi-x-lg"></i>
              Отменить{{ actionScopeLabel(reservedTargets.length) }}
            </button>
            <button v-if="soldTargets.length" type="button" class="sales-btn sales-btn--danger" @click="askAction('refund')">
              <i class="bi bi-arrow-counterclockwise"></i>
              Возврат{{ actionScopeLabel(soldTargets.length) }}
            </button>
            <button
              v-if="canMarkPaid"
              type="button"
              class="sales-btn sales-btn--ghost"
              @click="markPaid"
            >
              <i class="bi bi-cash-coin"></i>
              Отметить оплату
            </button>
          </div>
        </footer>
      </aside>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import {
  cancelTicketsBulk,
  confirmTicketsBulk,
  fetchAllConcerts,
  fetchSchemeSeatsForPricing,
  fetchTickets,
  refundTicketsBulk,
  markReservationPaid,
  fetchAdminPayment,
  fetchAdminPaymentReceipt,
  markBankMatched
} from '../services/api';
import type { Concert, PaymentMethod, PaymentStatus, Ticket, TicketStatus } from '../types';
import { inferPaymentStatus, paymentMethodLabel, paymentStatusLabel, receiptCheckTitle, receiptCheckTone } from '../utils/payment';
import { organizerPreview, previewHasEvent } from '../utils/organizerPreview';
import { formatSeatPlace } from '../utils/seatLabel';
import { orderNumberMatches, publicOrderNumber } from '../utils/orderNumber';

type Mode = 'orders' | 'tickets' | 'refunds';
type OrderStatus = 'pending' | 'confirmed' | 'partial' | 'used' | 'cancelled';
type ActionKind = 'confirm' | 'cancel' | 'refund';

interface Order {
  id: string;
  buyerName: string;
  buyerPhone: string;
  buyerEmail: string;
  concertId: number | null;
  concertTitle: string;
  date: string;
  total: number;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  paymentMethod: PaymentMethod | null;
  receiptSubmitted: boolean;
  bankMatched: boolean;
  confirmAllowed: boolean;
  tickets: Ticket[];
}

const props = withDefaults(defineProps<{
  mode: Mode;
  concertId?: number | null;
  embedded?: boolean;
}>(), {
  concertId: null,
  embedded: false
});

const route = useRoute();
const router = useRouter();

const tickets = ref<Ticket[]>([]);
const events = ref<Concert[]>([]);
const seatEvents = ref(new Map<number, number>());
const loading = ref(false);
const error = ref('');
const notice = ref('');

const search = ref(typeof route.query.q === 'string' ? route.query.q : '');
const eventFilter = ref(typeof route.query.event === 'string' ? route.query.event : '');
const statusFilter = ref(typeof route.query.status === 'string' ? route.query.status : 'all');
const dateFrom = ref('');
const dateTo = ref('');

const selectedOrderId = ref<string | null>(typeof route.query.order === 'string' ? route.query.order : null);
const selectedTicketIds = ref<string[]>([]);
const pendingAction = ref<null | {
  kind: ActionKind;
  title: string;
  description: string;
  confirmLabel: string;
  needsReason: boolean;
  ids: string[];
}>(null);
const actionReason = ref('');
const actionLoading = ref(false);
const copied = ref(false);
const receiptLoading = ref(false);
const receiptError = ref('');
const receiptUrl = ref('');
const receiptContentType = ref('');
const receiptCheckNote = ref('');
const receiptCheckStatus = ref('');
const receiptAmountMatches = ref<boolean | null>(null);
let receiptRequest = 0;

const pageTitle = computed(() => ({
  orders: 'Заказы',
  tickets: 'Билеты',
  refunds: 'Возвраты'
}[props.mode]));

const pageDescription = computed(() => {
  if (props.embedded) {
    return props.mode === 'orders'
      ? 'Заказы покупателей этого мероприятия. Откройте заказ, чтобы подтвердить, отменить или оформить возврат.'
      : 'Билеты этого мероприятия и их статусы.';
  }
  if (props.mode === 'orders') return 'Заказы покупателей по всем доступным мероприятиям. Подтверждение, отмена и возврат выполняются в карточке заказа.';
  if (props.mode === 'refunds') return 'Найдите проданный билет по покупателю и оформите возврат из карточки заказа.';
  return 'Проданные, забронированные, использованные и отменённые билеты по всем доступным мероприятиям.';
});

const shortId = (id: string) => (id ? id.slice(0, 8).toUpperCase() : '—');

const money = (cents: number) => `${Math.round((cents || 0) / 100).toLocaleString('ru-RU')} ₽`;

const formatDateTime = (value?: string | null) => {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '—';
  return date.toLocaleString('ru-RU', { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' });
};

const dayKey = (value?: string | null) => {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 10);
};

const ticketStatus = (status: TicketStatus, ticket?: Ticket) => {
  if (status === 'CANCELLED' && (ticket?.paymentStatus === 'REFUNDED' || ticket?.paymentStatus === 'PAID' || ticket?.paidAt)) {
    return { label: 'Возвращён', icon: 'bi bi-arrow-counterclockwise' };
  }
  return ({
    RESERVED: { label: 'Забронирован', icon: 'bi bi-hourglass-split' },
    SOLD: { label: 'Продан', icon: 'bi bi-check-circle' },
    USED: { label: 'Использован', icon: 'bi bi-check2-circle' },
    CANCELLED: { label: 'Отменён', icon: 'bi bi-x-circle' }
  }[status] || { label: status, icon: 'bi bi-circle' });
};

const orderStatus = (status: OrderStatus) => ({
  pending: { label: 'Ожидает подтверждения', icon: 'bi bi-hourglass-split' },
  confirmed: { label: 'Подтверждён', icon: 'bi bi-check-circle' },
  partial: { label: 'Подтверждён частично', icon: 'bi bi-circle-half' },
  used: { label: 'Использован', icon: 'bi bi-check2-circle' },
  cancelled: { label: 'Отменён', icon: 'bi bi-x-circle' }
}[status]);

const eventOf = (ticket: Ticket) => {
  if (ticket.concertId) {
    return {
      id: ticket.concertId,
      title: ticket.concertTitle || events.value.find((event) => event.id === ticket.concertId)?.title || `Мероприятие ${ticket.concertId}`
    };
  }
  const id = ticket.seat ? seatEvents.value.get(ticket.seat.id) : undefined;
  if (id) {
    return { id, title: events.value.find((event) => event.id === id)?.title || `Мероприятие ${id}` };
  }
  return { id: null as number | null, title: '' };
};

const eventByReservation = computed(() => {
  const map = new Map<string, { id: number | null; title: string }>();
  tickets.value.forEach((ticket) => {
    const event = eventOf(ticket);
    if (event.id && !map.get(ticket.reservationId)?.id) map.set(ticket.reservationId, event);
  });
  return map;
});

const ticketEvent = (ticket: Ticket) => {
  const own = eventOf(ticket);
  if (own.id) return own;
  return eventByReservation.value.get(ticket.reservationId) || own;
};

const statusOfOrder = (items: Ticket[]): OrderStatus => {
  const active = items.filter((ticket) => ticket.status !== 'CANCELLED');
  if (!active.length) return 'cancelled';
  const reserved = active.filter((ticket) => ticket.status === 'RESERVED').length;
  if (reserved === active.length) return 'pending';
  if (reserved > 0) return 'partial';
  if (active.every((ticket) => ticket.status === 'USED')) return 'used';
  return 'confirmed';
};

const orders = computed<Order[]>(() => {
  const groups = new Map<string, Ticket[]>();
  tickets.value.forEach((ticket) => {
    const key = ticket.reservationId || ticket.id;
    const list = groups.get(key) || [];
    list.push(ticket);
    groups.set(key, list);
  });
  return [...groups.entries()]
    .map(([id, items]) => {
      const event = items.map(ticketEvent).find((item) => item.id) || { id: null, title: '' };
      const dates = items.map((ticket) => ticket.issuedAt).filter(Boolean).sort();
      return {
        id,
        buyerName: items.find((ticket) => ticket.buyerName)?.buyerName || '',
        buyerPhone: items.find((ticket) => ticket.buyerPhone)?.buyerPhone || '',
        buyerEmail: items.find((ticket) => ticket.buyerEmail)?.buyerEmail || '',
        concertId: event.id,
        concertTitle: event.title,
        date: dates[0] || '',
        total: items
          .filter((ticket) => ticket.status !== 'CANCELLED')
          .reduce((sum, ticket) => sum + (ticket.seat?.priceCents || 0), 0),
        status: statusOfOrder(items),
        paymentStatus: inferPaymentStatus(items),
        paymentMethod: items.find((ticket) => ticket.paymentMethod)?.paymentMethod || null,
        receiptSubmitted: items.some((ticket) => ticket.receiptSubmitted),
        bankMatched: items.some((ticket) => ticket.bankMatched),
        confirmAllowed: items.every((ticket) => ticket.confirmAllowed !== false),
        tickets: [...items].sort((a, b) => (a.seat?.tableNumber || 0) - (b.seat?.tableNumber || 0) || (a.seat?.chairNumber || 0) - (b.seat?.chairNumber || 0))
      };
    })
    .sort((a, b) => (b.date || '').localeCompare(a.date || ''));
});

const scopedEventId = computed(() => props.concertId ? String(props.concertId) : eventFilter.value);

const matchesEvent = (eventId: number | null) => {
  if (!previewHasEvent(eventId)) return false;
  if (!scopedEventId.value) return true;
  if (scopedEventId.value === 'unknown') return !eventId;
  return String(eventId) === scopedEventId.value;
};

const matchesDate = (value: string) => {
  const day = dayKey(value);
  if (dateFrom.value && (!day || day < dateFrom.value)) return false;
  if (dateTo.value && (!day || day > dateTo.value)) return false;
  return true;
};

const digits = (value: string) => value.replace(/\D/g, '');

const matchesSearch = (values: Array<string | null | undefined>, phone?: string) => {
  const query = search.value.trim().toLowerCase();
  if (!query) return true;
  if (values.some((value) => (value || '').toLowerCase().includes(query))) return true;
  const queryDigits = digits(query);
  return queryDigits.length >= 3 && digits(phone || '').includes(queryDigits);
};

const scopedOrders = computed(() => orders.value.filter((order) => matchesEvent(order.concertId)));

const baseTickets = computed(() => tickets.value
  .filter((ticket) => matchesEvent(ticketEvent(ticket).id))
  .filter((ticket) => props.mode !== 'refunds' || ticket.status === 'SOLD' || ticket.status === 'CANCELLED'));

const visibleTickets = computed(() => baseTickets.value);

const inDateAndSearchOrder = (order: Order) =>
  matchesDate(order.date) && (
    matchesSearch([order.buyerName, order.buyerPhone, order.buyerEmail, order.id, publicOrderNumber(order.id), ...order.tickets.map((ticket) => ticket.id)], order.buyerPhone)
    || orderNumberMatches(order.id, search.value)
  );

const inDateAndSearchTicket = (ticket: Ticket) =>
  matchesDate(ticket.issuedAt) && (
    matchesSearch([ticket.buyerName, ticket.buyerPhone, ticket.buyerEmail, ticket.id, ticket.reservationId, publicOrderNumber(ticket.reservationId), ticket.seat ? formatSeatPlace(ticket.seat) : ''], ticket.buyerPhone)
    || orderNumberMatches(ticket.reservationId, search.value)
  );

const filteredOrders = computed(() => scopedOrders.value
  .filter(inDateAndSearchOrder)
  .filter((order) => statusFilter.value === 'all' || order.status === statusFilter.value));

const filteredTickets = computed(() => baseTickets.value
  .filter(inDateAndSearchTicket)
  .filter((ticket) => statusFilter.value === 'all' || ticket.status === statusFilter.value)
  .sort((a, b) => (b.issuedAt || '').localeCompare(a.issuedAt || '')));

const statusOptions = computed(() => props.mode === 'orders'
  ? [
      { key: 'pending', label: 'Ожидает подтверждения' },
      { key: 'confirmed', label: 'Подтверждён' },
      { key: 'partial', label: 'Подтверждён частично' },
      { key: 'used', label: 'Использован' },
      { key: 'cancelled', label: 'Отменён' }
    ]
  : props.mode === 'refunds'
    ? [
        { key: 'SOLD', label: 'Можно вернуть' },
        { key: 'CANCELLED', label: 'Отменён или возвращён' }
      ]
    : [
        { key: 'RESERVED', label: 'Забронирован' },
        { key: 'SOLD', label: 'Продан' },
        { key: 'USED', label: 'Использован' },
        { key: 'CANCELLED', label: 'Отменён' }
      ]);

const summary = computed(() => {
  if (props.mode === 'orders') {
    const list = scopedOrders.value.filter(inDateAndSearchOrder);
    return [
      { key: 'all', label: 'Все заказы', count: list.length },
      ...statusOptions.value.map((item) => ({ key: item.key, label: item.label, count: list.filter((order) => order.status === item.key).length }))
    ];
  }
  const list = baseTickets.value.filter(inDateAndSearchTicket);
  return [
    { key: 'all', label: props.mode === 'refunds' ? 'Все' : 'Все билеты', count: list.length },
    ...statusOptions.value.map((item) => ({ key: item.key, label: item.label, count: list.filter((ticket) => ticket.status === item.key).length }))
  ];
});

const visibleEvents = computed(() =>
  organizerPreview.value ? events.value.filter((event) => previewHasEvent(event.id)) : events.value
);

const hasUnknownEvent = computed(() => tickets.value.some((ticket) => !ticketEvent(ticket).id));

const filtersActive = computed(() =>
  !!search.value || (!!eventFilter.value && !props.concertId) || statusFilter.value !== 'all' || !!dateFrom.value || !!dateTo.value
);

const resetFilters = () => {
  search.value = '';
  if (!props.concertId) eventFilter.value = '';
  statusFilter.value = 'all';
  dateFrom.value = '';
  dateTo.value = '';
};

const seatSummary = (items: Ticket[]) => {
  const labels = items.filter((ticket) => ticket.seat).slice(0, 2).map((ticket) => formatSeatPlace(ticket.seat!));
  const rest = items.length - labels.length;
  return labels.join('; ') + (rest > 0 && labels.length ? ` и ещё ${rest}` : '');
};

const selectedOrder = computed(() => orders.value.find((order) => order.id === selectedOrderId.value) || null);

const selectable = (ticket: Ticket) => ticket.status === 'RESERVED' || ticket.status === 'SOLD';

const actionTargets = computed(() => selectedOrder.value?.tickets.filter(selectable) || []);

const chosen = (status: TicketStatus) => {
  const items = selectedOrder.value?.tickets.filter((ticket) => ticket.status === status) || [];
  if (!selectedTicketIds.value.length) return items;
  return items.filter((ticket) => selectedTicketIds.value.includes(ticket.id));
};

const reservedTargets = computed(() => chosen('RESERVED'));
const soldTargets = computed(() => chosen('SOLD'));
const canMarkPaid = computed(() =>
  !!selectedOrder.value
  && selectedOrder.value.paymentStatus === 'AWAITING'
  && selectedOrder.value.tickets.some((ticket) => ticket.status === 'SOLD' || ticket.status === 'USED')
);

const canConfirmOrder = computed(() => !!selectedOrder.value && selectedOrder.value.confirmAllowed);

const actionScopeLabel = (count: number) => (selectedTicketIds.value.length ? ` (${count})` : '');

const pluralTickets = (count: number) => {
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (mod10 === 1 && mod100 !== 11) return 'билет';
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return 'билета';
  return 'билетов';
};

const receiptIsImage = computed(() => receiptContentType.value.startsWith('image/'));
const receiptIsPdf = computed(() => receiptContentType.value.includes('pdf'));
const receiptCheckHeading = computed(() => receiptCheckTitle(receiptCheckStatus.value) || 'Проверка чека');
const receiptCheckClass = computed(() => receiptCheckTone(receiptCheckStatus.value, receiptAmountMatches.value));

const clearReceipt = () => {
  if (receiptUrl.value) URL.revokeObjectURL(receiptUrl.value);
  receiptUrl.value = '';
  receiptContentType.value = '';
  receiptError.value = '';
  receiptLoading.value = false;
  receiptCheckNote.value = '';
  receiptCheckStatus.value = '';
  receiptAmountMatches.value = null;
};

const loadReceipt = async (id: string) => {
  const requestId = ++receiptRequest;
  clearReceipt();
  receiptLoading.value = true;
  try {
    const payment = await fetchAdminPayment(id);
    if (requestId !== receiptRequest) return;
    receiptCheckNote.value = payment.receiptCheckNote || '';
    receiptCheckStatus.value = payment.receiptCheckStatus || '';
    receiptAmountMatches.value = payment.receiptAmountMatches ?? null;
    if (!payment.receiptSubmitted) {
      receiptLoading.value = false;
      return;
    }
    const file = await fetchAdminPaymentReceipt(id);
    if (requestId !== receiptRequest) return;
    receiptContentType.value = file.contentType;
    receiptUrl.value = URL.createObjectURL(file.blob);
  } catch {
    if (requestId !== receiptRequest) return;
    receiptError.value = 'Чек сейчас недоступен.';
  } finally {
    if (requestId === receiptRequest) receiptLoading.value = false;
  }
};

const openOrder = (order: Order) => openOrderById(order.id);

const openOrderById = (id: string) => {
  selectedOrderId.value = id;
  selectedTicketIds.value = [];
  pendingAction.value = null;
  actionReason.value = '';
  if (!props.embedded) {
    void router.replace({ query: { ...route.query, order: id } });
  }
};

const closeOrder = () => {
  selectedOrderId.value = null;
  pendingAction.value = null;
  clearReceipt();
  if (!props.embedded && route.query.order) {
    const query = { ...route.query };
    delete query.order;
    void router.replace({ query });
  }
};

const askAction = (kind: ActionKind) => {
  const targets = kind === 'refund' ? soldTargets.value : reservedTargets.value;
  if (!targets.length) return;
  const count = `${targets.length} ${pluralTickets(targets.length)}`;
  actionReason.value = '';
  if (kind === 'confirm') {
    pendingAction.value = {
      kind,
      title: 'Подтвердить заказ',
      description: `Подтвердить ${count}? Перевод уже отмечен как найденный в банке. Покупатель получит билеты.`,
      confirmLabel: 'Подтвердить',
      needsReason: false,
      ids: targets.map((ticket) => ticket.id)
    };
  } else if (kind === 'cancel') {
    pendingAction.value = {
      kind,
      title: 'Отменить бронь',
      description: `Отменить ${count}? Места снова станут доступны для покупки.`,
      confirmLabel: 'Отменить бронь',
      needsReason: true,
      ids: targets.map((ticket) => ticket.id)
    };
  } else {
    pendingAction.value = {
      kind,
      title: 'Оформить возврат',
      description: `Вернуть ${count}? Билеты будут отменены, а места вернутся в продажу.`,
      confirmLabel: 'Оформить возврат',
      needsReason: true,
      ids: targets.map((ticket) => ticket.id)
    };
  }
};

const markFound = async () => {
  if (!selectedOrder.value) return;
  actionLoading.value = true;
  error.value = '';
  notice.value = '';
  try {
    await markBankMatched(selectedOrder.value.id);
    notice.value = 'Перевод отмечен как найденный в банке. Теперь заказ можно подтвердить.';
    window.dispatchEvent(new Event('payment-reviews-changed'));
    await load();
  } catch (err: unknown) {
    const message = (err as { response?: { data?: { message?: string } } }).response?.data?.message;
    error.value = message || 'Не удалось отметить сверку';
  } finally {
    actionLoading.value = false;
  }
};

const markPaid = async () => {
  if (!selectedOrder.value || !canMarkPaid.value) return;
  actionLoading.value = true;
  error.value = '';
  try {
    await markReservationPaid(selectedOrder.value.id);
    notice.value = 'Оплата отмечена';
    await load();
  } catch (err: unknown) {
    const message = (err as { response?: { data?: { message?: string } } }).response?.data?.message;
    error.value = message || 'Не удалось отметить оплату';
  } finally {
    actionLoading.value = false;
  }
};

const runAction = async () => {
  if (!pendingAction.value) return;
  const action = pendingAction.value;
  actionLoading.value = true;
  error.value = '';
  try {
    if (action.kind === 'confirm') {
      await confirmTicketsBulk(action.ids);
      notice.value = `Подтверждено: ${action.ids.length} ${pluralTickets(action.ids.length)}`;
    } else if (action.kind === 'cancel') {
      await cancelTicketsBulk(action.ids, actionReason.value.trim() || 'Отмена из карточки заказа');
      notice.value = `Отменено: ${action.ids.length} ${pluralTickets(action.ids.length)}`;
    } else {
      await refundTicketsBulk(action.ids, actionReason.value.trim());
      notice.value = `Возврат оформлен: ${action.ids.length} ${pluralTickets(action.ids.length)}`;
    }
    pendingAction.value = null;
    selectedTicketIds.value = [];
    await load();
  } catch (err: any) {
    error.value = err.response?.data?.error || err.response?.data?.message || 'Не удалось выполнить действие';
  } finally {
    actionLoading.value = false;
  }
};

const copyId = async (id: string) => {
  try {
    await navigator.clipboard.writeText(id);
    copied.value = true;
    window.setTimeout(() => {
      copied.value = false;
    }, 1800);
  } catch {
    copied.value = false;
  }
};

const loadSeatMap = async (list: Concert[]) => {
  if (tickets.value.every((ticket) => ticket.concertId || !ticket.seat)) return;
  const map = new Map<number, number>();
  await Promise.all(list.map(async (event) => {
    try {
      const seats = await fetchSchemeSeatsForPricing(event.id);
      seats.forEach((seat) => map.set(seat.id, event.id));
    } catch {
      // Мероприятие без доступного списка мест пропускается.
    }
  }));
  seatEvents.value = map;
};

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    const [ticketList, eventList] = await Promise.all([fetchTickets(), fetchAllConcerts()]);
    tickets.value = ticketList;
    events.value = eventList;
    await loadSeatMap(eventList);
  } catch (err: any) {
    error.value = err.response?.data?.error || 'Не удалось загрузить данные';
  } finally {
    loading.value = false;
  }
};

watch(
  () => route.query.q,
  (value) => {
    if (typeof value === 'string') search.value = value;
  }
);

watch(
  () => route.query.order,
  (value) => {
    if (!props.embedded) selectedOrderId.value = typeof value === 'string' ? value : null;
  }
);

watch(
  selectedOrderId,
  (id) => {
    if (id) void loadReceipt(id);
    else clearReceipt();
  },
  { immediate: true }
);

watch(
  () => props.mode,
  () => {
    statusFilter.value = 'all';
    pendingAction.value = null;
  }
);

onMounted(load);
onUnmounted(clearReceipt);
</script>

<style scoped>
.sales {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.sales--embedded {
  padding: 0;
  margin-bottom: 24px;
}

.sales__header,
.sales__embedded-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}

.sales__header h1,
.sales__embedded-head h2 {
  margin: 0 0 6px;
  font-size: 1.7rem;
  font-weight: 700;
}

.sales__embedded-head h2 {
  font-size: 1.25rem;
}

.sales__header p,
.sales__embedded-head p {
  margin: 0;
  color: #6d716a;
}

.sales__embedded-actions {
  display: flex;
  gap: 8px;
}

.sales-summary {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px;
  margin-bottom: 14px;
}

.sales-summary__item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  padding: 14px 16px;
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  background: #fff;
  text-align: left;
}

.sales-summary__item span {
  color: #6d716a;
  font-size: 0.82rem;
}

.sales-summary__item strong {
  font-size: 1.45rem;
}

.sales-summary__item.is-active {
  border-color: var(--ink);
  background: var(--ink);
  color: #fff;
}

.sales-summary__item.is-active span {
  color: #d6d8d0;
}

.sales-summary__item.is-active strong {
  color: var(--lime);
}

.sales-filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
  padding: 12px;
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  background: #fff;
}

.sales-search {
  position: relative;
  display: flex;
  flex: 1 1 280px;
  align-items: center;
  margin: 0;
}

.sales-search > i {
  position: absolute;
  left: 13px;
  color: #8a8e85;
}

.sales-search input,
.sales-select,
.sales-date input {
  min-height: 42px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
  outline: none;
}

.sales-search input {
  width: 100%;
  padding: 8px 36px;
}

.sales-search input::-webkit-search-cancel-button {
  display: none;
}

.sales-search button {
  position: absolute;
  right: 8px;
  border: 0;
  background: transparent;
  font-size: 1.1rem;
}

.sales-select {
  min-width: 180px;
  max-width: 260px;
  padding: 8px 12px;
}

.sales-date {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0;
  color: #6d716a;
  font-size: 0.86rem;
}

.sales-date input {
  padding: 7px 10px;
}

.sales-search input:focus,
.sales-select:focus,
.sales-date input:focus {
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.sales-reset {
  border: 0;
  background: transparent;
  font-weight: 600;
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
}

.sales-list {
  overflow: hidden;
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.sales-list__head,
.sales-row--orders,
.sales-row--tickets {
  display: grid;
  grid-template-columns: minmax(220px, 1.6fr) minmax(150px, 1.1fr) minmax(150px, 1.1fr) 110px 220px 110px;
  gap: 14px;
  align-items: center;
}

.sales-list__head {
  padding: 12px 18px;
  border-bottom: 1px solid #eceee7;
  background: #fafbf6;
  color: #74786f;
  font-size: 0.78rem;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.sales-row {
  padding: 14px 18px;
  border-bottom: 1px solid #f0f1eb;
}

.sales-row:last-child {
  border-bottom: 0;
}

.sales-row__main,
.sales-row__cell {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.sales-row__main span,
.sales-row__main small,
.sales-row__cell small {
  color: #6d716a;
  font-size: 0.84rem;
}

.sales-row__title {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 0;
  border: 0;
  background: transparent;
  text-align: left;
}

.sales-row__title:hover strong {
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
}

.sales-row__label {
  display: none;
}

.sales-row__actions {
  display: flex;
  justify-content: flex-end;
}

.sales-link {
  color: #141414;
  font-weight: 600;
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
  text-underline-offset: 3px;
}

.sales-muted {
  color: #7a7e76;
}

.sales-status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  width: fit-content;
  padding: 5px 10px;
  border-radius: 999px;
  font-size: 0.8rem;
  font-weight: 600;
  white-space: nowrap;
}

.sales-status--pending,
.sales-status--partial,
.sales-status--ticket-reserved {
  background: #fff4d6;
  color: #8a5a00;
}

.sales-status--confirmed,
.sales-status--ticket-sold {
  background: #e3f6e9;
  color: #1d6b3c;
}

.sales-status--used,
.sales-status--ticket-used {
  background: #e8e9e4;
  color: #30332d;
}

.sales-status--cancelled,
.sales-status--ticket-cancelled,
.sales-status--pay-refunded,
.sales-status--pay-cancelled {
  background: #fde7e5;
  color: #a3261d;
}

.sales-status--pay-awaiting {
  background: #fff4d6;
  color: #8a5a00;
}

.sales-status--pay-paid {
  background: #e3f6e9;
  color: #1d6b3c;
}

.sales-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 42px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 12px;
  font-size: 0.88rem;
  font-weight: 600;
  white-space: nowrap;
  text-decoration: none;
  cursor: pointer;
}

.sales-btn--small {
  min-height: 36px;
  padding: 0 13px;
}

.sales-btn--primary {
  background: var(--ink);
  color: #fff;
}

.sales-btn--primary:hover:not(:disabled) {
  background: var(--lime);
  color: #000;
}

.sales-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
  color: #141414;
}

.sales-btn--ghost:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.sales-btn--danger {
  background: #a3261d;
  color: #fff;
}

.sales-btn--danger:hover:not(:disabled) {
  background: #842019;
}

.sales-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.sales-alert {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
  padding: 12px 16px;
  border-radius: 14px;
}

.sales-alert--error {
  border: 1px solid #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.sales-alert--success {
  border: 1px solid #cfe8a1;
  background: #f7fbd9;
  color: #2f3b08;
}

.sales-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 48px 20px;
  border: 1px dashed #d8dad2;
  border-radius: 18px;
  background: #fff;
  text-align: center;
}

.sales-empty > span {
  width: 56px;
  height: 56px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: var(--ink);
  color: var(--lime);
  font-size: 1.4rem;
}

.sales-empty h2 {
  margin: 6px 0 0;
  font-size: 1.15rem;
}

.sales-empty p {
  max-width: 460px;
  margin: 0;
  color: #6d716a;
}

.sales-skeleton {
  min-height: 76px;
  background: linear-gradient(90deg, #f4f5f0 25%, #eceee7 50%, #f4f5f0 75%);
}

.is-spinning {
  animation: sales-spin 0.8s linear infinite;
}

@keyframes sales-spin {
  to { transform: rotate(360deg); }
}

.order-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1080;
  display: flex;
  justify-content: flex-end;
  background: rgba(0, 0, 0, 0.45);
}

.order-card {
  display: flex;
  flex-direction: column;
  width: min(520px, 100%);
  height: 100%;
  overflow-y: auto;
  background: #fff;
  box-shadow: -12px 0 40px rgba(0, 0, 0, 0.18);
}

.order-card__head {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding: 24px;
  background: var(--ink);
  color: #fff;
}

.order-card__head p {
  margin: 0 0 4px;
  color: var(--lime);
  font-size: 0.78rem;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
}

.order-card__head h2 {
  margin: 0 0 10px;
  color: #fff;
  font-size: 1.4rem;
}

.order-card__close {
  width: 38px;
  height: 38px;
  flex-shrink: 0;
  border: 0;
  border-radius: 12px;
  background: #242424;
  color: #fff;
}

.order-card__close:hover {
  background: var(--lime);
  color: #000;
}

.order-card__facts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
  margin: 0;
  padding: 20px 24px;
  border-bottom: 1px solid #eceee7;
}

.order-card__facts dt {
  color: #74786f;
  font-size: 0.78rem;
  font-weight: 600;
}

.order-card__facts dd {
  margin: 3px 0 0;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.order-card__facts a {
  color: #141414;
}

.order-card__id {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  font-size: 0.78rem;
  font-weight: 500 !important;
}

.order-card__id button {
  border: 0;
  background: transparent;
  padding: 0;
  font-size: 0.8rem;
  font-weight: 600;
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
}

.order-card__receipt {
  padding: 20px 24px 0;
}

.order-card__receipt h3 {
  margin: 0 0 8px;
  font-size: 1rem;
}

.order-card__receipt-check {
  margin: 0 0 10px;
  padding: 10px 12px;
  border-radius: 12px;
  background: #f6f7f1;
  color: #2b2f28;
}

.order-card__receipt-check--ok { background: #eef8e8; color: #1d6b3c; }
.order-card__receipt-check--warn { background: #fff4d6; color: #8a5a00; }

.order-card__receipt-image,
.order-card__receipt-pdf {
  display: block;
  width: 100%;
  margin: 10px 0;
  border: 1px solid #e5e6e0;
  border-radius: 12px;
  background: #f7f7f2;
}

.order-card__receipt-image {
  max-height: 360px;
  object-fit: contain;
}

.order-card__receipt-pdf {
  height: 360px;
}

.sales-status--receipt {
  background: #eef6ff;
  color: #1d4f91;
}

.sales-status--matched {
  background: #e3f6e9;
  color: #1d6b3c;
}

.order-card__tickets {
  padding: 20px 24px;
}

.order-card__tickets h3 {
  margin: 0 0 12px;
  font-size: 1rem;
}

.order-ticket {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
  padding: 12px;
  border: 1px solid #e5e6e0;
  border-radius: 14px;
}

.order-ticket__check {
  margin: 0;
}

.order-ticket__check input {
  width: 18px;
  height: 18px;
  accent-color: #0b0b0b;
}

.order-ticket__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.order-ticket__body span,
.order-ticket__body small {
  color: #6d716a;
  font-size: 0.82rem;
}

.order-ticket__qr {
  color: #141414;
  font-size: 1.2rem;
}

.order-card__footer,
.order-action {
  margin-top: auto;
  padding: 18px 24px 24px;
  border-top: 1px solid #eceee7;
  background: #fafbf6;
}

.order-card__footer p,
.order-action p {
  margin: 0 0 12px;
  color: #5f635c;
  font-size: 0.86rem;
}

.order-card__buttons,
.order-action__buttons {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.order-action strong {
  display: block;
  margin-bottom: 4px;
}

.order-action label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 12px;
  font-size: 0.86rem;
  font-weight: 600;
}

.order-action input {
  min-height: 42px;
  padding: 8px 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
}

@media (max-width: 1100px) {
  .sales-list__head {
    display: none;
  }

  .sales-row--orders,
  .sales-row--tickets {
    grid-template-columns: 1fr 1fr;
  }

  .sales-row__main {
    grid-column: 1 / -1;
  }

  .sales-row__label {
    display: block;
    color: #8a8e85;
    font-size: 0.72rem;
    font-weight: 600;
    text-transform: uppercase;
  }

  .sales-row__actions {
    justify-content: flex-start;
  }
}

@media (max-width: 767px) {
  .sales {
    padding: 18px 14px 36px;
  }

  .sales--embedded {
    padding: 0;
  }

  .sales__header,
  .sales__embedded-head {
    flex-direction: column;
    align-items: flex-start;
  }

  .sales-summary {
    grid-template-columns: 1fr 1fr;
  }

  .sales-select {
    width: 100%;
    max-width: none;
  }

  .sales-date {
    flex: 1 1 calc(50% - 10px);
  }

  .sales-date input {
    flex: 1;
    min-width: 0;
    width: 100%;
  }

  .sales-row--orders,
  .sales-row--tickets {
    grid-template-columns: 1fr;
  }

  .sales-row__actions .sales-btn {
    width: 100%;
  }

  .order-card__facts {
    grid-template-columns: 1fr;
  }

  .order-card__buttons .sales-btn,
  .order-action__buttons .sales-btn {
    flex: 1 1 100%;
  }
}
</style>
