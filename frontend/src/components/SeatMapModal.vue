<template>
  <div v-if="open" class="modal-backdrop-custom" @click.self="requestClose">
    <div class="modal-panel seat-picker">
      <div class="seat-picker__header">
        <div>
          <h2 class="seat-picker__title">{{ concertTitle || 'Выбор мест' }}</h2>
          <p v-if="eventMeta" class="seat-picker__meta">{{ eventMeta }}</p>
        </div>
        <button class="seat-picker__close" type="button" aria-label="Закрыть" @click="requestClose">
          <i class="bi bi-x-lg" />
        </button>
      </div>
      <LegendPanel class="seat-picker__legend" plain />
      <div class="seat-map seat-picker__map">
        <HallMap class="flex-grow-1" :scheme-url="props.schemeUrl" @danceFloorClicked="onDanceFloorClicked" />
      </div>
      <p v-if="selectionHoldStore.expiredMessage" class="text-danger small mb-0 mt-2">
        {{ selectionHoldStore.expiredMessage }}
      </p>
      <p v-else-if="selectionHoldStore.error" class="text-danger small mb-0 mt-2">
        {{ selectionHoldStore.error }}
      </p>
      <div v-if="hasTickets && checkoutStep === 'map'" class="selection-bar">
        <div class="selection-bar__info">
          <div class="selection-bar__tickets">
            <div v-for="seat in selectedSeats" :key="seat.id" class="selection-bar__place">
              <button
                class="selection-bar__remove"
                type="button"
                :aria-label="`Убрать ${formatSeatPlace(seat)}`"
                @click="removeSelectedSeat(seat.id)"
              >
                <i class="bi bi-x"></i>
              </button>
              <div class="fw-semibold">{{ formatSeatPlace(seat) }}</div>
              <div class="text-body-secondary small">{{ formatRub(seat.priceCents) }}</div>
              <div class="text-body-secondary small">{{ seat.zoneName || getCategoryDisplayName(seat.categoryName) }}</div>
            </div>
            <div v-if="seatStore.danceFloorQuantity > 0" class="selection-bar__place">
              <button
                class="selection-bar__remove"
                type="button"
                aria-label="Убрать билеты на танцпол"
                @click="removeDanceFloorTickets"
              >
                <i class="bi bi-x"></i>
              </button>
              <div class="fw-semibold">Танцпол × {{ seatStore.danceFloorQuantity }}</div>
              <div class="text-body-secondary small">{{ formatRub(seatStore.danceFloorQuantity * seatStore.danceFloorPrice) }}</div>
              <div class="text-body-secondary small">Стоячие места</div>
            </div>
          </div>
        </div>
        <div class="selection-bar__buy">
          <div class="selection-bar__total">{{ formatRub(total) }}</div>
          <button class="selection-bar__btn" type="button" @click="openConfirm">
            <span class="selection-bar__btn-desktop">Купить</span>
            <span class="selection-bar__btn-mobile">Купить {{ getTicketText(ticketCount) }} за {{ formatRub(total) }}</span>
            <HoldCountdown class="ms-2" />
          </button>
        </div>
      </div>
    </div>

    <div v-if="checkoutStep !== 'map'" class="checkout-sheet-wrapper">
      <div class="checkout-sheet-backdrop" @click="checkoutStep === 'done' ? requestClose() : (checkoutStep = 'map')"></div>
      <div class="checkout-sheet">
        <div class="checkout-sheet__top">
          <HoldCountdown />
          <button class="seat-picker__close" type="button" aria-label="Закрыть" @click="requestClose">
            <i class="bi bi-x-lg" />
          </button>
        </div>

        <template v-if="checkoutStep === 'confirm'">
          <h3 class="checkout-sheet__title">Всё правильно?</h3>
          <div class="checkout-sheet__event">
            <div class="fw-semibold">{{ concertTitle }}</div>
            <div class="text-body-secondary small">{{ eventMeta }}</div>
          </div>
          <div class="checkout-sheet__seats">
            <div v-for="seat in selectedSeats" :key="seat.id" class="checkout-sheet__seat">
              <div>
                <div class="fw-semibold">{{ formatSeatPlace(seat) }}</div>
                <div class="text-body-secondary small">{{ seat.zoneName || getCategoryDisplayName(seat.categoryName) }}</div>
              </div>
              <div class="fw-semibold">{{ formatRub(seat.priceCents) }}</div>
            </div>
            <div v-if="seatStore.danceFloorQuantity > 0" class="checkout-sheet__seat">
              <div>
                <div class="fw-semibold">Танцпол × {{ seatStore.danceFloorQuantity }}</div>
                <div class="text-body-secondary small">Стоячие места</div>
              </div>
              <div class="d-flex align-items-center gap-2">
                <div class="fw-semibold">{{ formatRub(seatStore.danceFloorQuantity * seatStore.danceFloorPrice) }}</div>
                <button class="btn btn-sm btn-outline-danger p-1" type="button" title="Удалить билеты на танцпол" @click="removeDanceFloorTickets">
                  <i class="bi bi-x"></i>
                </button>
              </div>
            </div>
          </div>
          <div class="checkout-sheet__total">{{ formatRub(total) }}</div>
          <button
            v-if="!promoOpen"
            class="checkout-sheet__promo-link"
            type="button"
            @click="promoOpen = true"
          >
            ввести промокод
          </button>
          <div v-else class="mb-3">
            <div class="d-flex gap-2">
              <input v-model="reservationStore.promoCode" class="form-control form-control-sm" maxlength="64" placeholder="Промокод" />
              <button type="button" class="btn btn-outline-secondary btn-sm" @click="applyPromo">Применить</button>
            </div>
            <p v-if="promoMessage" class="text-success small mb-0 mt-1">{{ promoMessage }}</p>
            <p v-if="promoError" class="text-danger small mb-0 mt-1">{{ promoError }}</p>
          </div>
          <div class="checkout-sheet__actions">
            <button type="button" class="checkout-sheet__back" @click="checkoutStep = 'map'">Назад</button>
            <button type="button" class="checkout-sheet__next" @click="checkoutStep = 'contacts'">Продолжить</button>
          </div>
        </template>

        <template v-else-if="checkoutStep === 'done'">
          <h3 class="checkout-sheet__title">Заявка принята</h3>
          <p class="mb-2">С вами свяжется менеджер.</p>
          <p v-if="successOrderNumber" class="mb-3">
            Номер заказа: <strong>{{ successOrderNumber }}</strong>
          </p>
          <p class="text-body-secondary mb-3">Он напишет или позвонит по контактам из заявки. После подтверждения билеты придут на почту.</p>
          <div class="checkout-sheet__actions">
            <button type="button" class="checkout-sheet__next" @click="requestClose">Закрыть</button>
          </div>
        </template>

        <template v-else>
          <h3 class="checkout-sheet__title">Контактные данные</h3>
          <ContactFields
            v-model:name="reservationStore.contact.name"
            v-model:phone="reservationStore.contact.phone"
            v-model:email="reservationStore.contact.email"
            compact
          />
          <div class="form-check mb-3">
            <input
              class="form-check-input"
              type="checkbox"
              id="consentCheckbox"
              v-model="consentToProcessing"
            />
            <label class="form-check-label small" for="consentCheckbox">
              Я согласен на обработку персональных данных
            </label>
          </div>
          <p v-if="reservationError" class="text-danger small">{{ reservationError }}</p>
          <div class="checkout-sheet__actions">
            <button type="button" class="checkout-sheet__back" @click="checkoutStep = 'confirm'">Назад</button>
            <button
              type="button"
              class="checkout-sheet__next"
              :disabled="!hasTickets || reservationLoading || !consentToProcessing || !reservationStore.contactReady"
              @click="submitReservation"
            >
              <span v-if="reservationLoading" class="spinner-border spinner-border-sm me-2"></span>
              Купить билет
            </button>
          </div>
        </template>
      </div>
    </div>

    <div
      v-if="showCloseConfirm"
      class="close-confirm-backdrop"
      @click.self="stayInPurchase"
    >
      <div class="close-confirm" role="dialog" aria-modal="true" aria-labelledby="close-confirm-title">
        <div class="close-confirm-header">
          <div class="close-confirm-icon">
            <i class="bi bi-ticket-perforated"></i>
          </div>
          <h3 id="close-confirm-title" class="close-confirm-title">Закрыть покупку билетов?</h3>
        </div>
        <div class="close-confirm-body">
          <p>
            В корзине {{ getTicketText(selectedSeats.length + seatStore.danceFloorQuantity) }}.
            Если закрыть покупку, выбранные билеты освободятся и станут доступны другим покупателям.
          </p>
        </div>
        <div class="close-confirm-actions">
          <button type="button" class="close-confirm-stay" @click="stayInPurchase">Остаться</button>
          <button type="button" class="close-confirm-leave" @click="close">Закрыть</button>
        </div>
      </div>
    </div>

    <!-- Quantity Selector для танцпола -->
    <div
      v-if="showDanceFloorSelector"
      class="dance-floor-modal-backdrop"
      @click.self="showDanceFloorSelector = false"
    >
      <div class="dance-floor-modal">
        <!-- Заголовок -->
        <div class="dance-floor-modal-header">
          <div class="dance-floor-heading">
            <div class="dance-floor-icon">
              <i class="bi bi-music-note-beamed"></i>
            </div>
            <h3 class="dance-floor-modal-title">Танцпол</h3>
          </div>
          <button
            class="dance-floor-close-btn"
            type="button"
            aria-label="Закрыть"
            @click="showDanceFloorSelector = false"
          >
            <i class="bi bi-x-lg"></i>
          </button>
        </div>

        <!-- Описание -->
        <div class="dance-floor-modal-body">
          <p class="dance-floor-description">
            Стоячие места для свободного движения, пения и танцев!
          </p>

          <!-- Цена -->
          <div class="dance-floor-price">
            <div class="price-amount">{{ formatPrice(danceFloorPrice) }}</div>
            <div class="price-label">за билет</div>
            <div class="dance-floor-remaining">осталось {{ danceFloorAvailableSeats }} {{ ticketWord(danceFloorAvailableSeats) }}</div>
          </div>
          <div v-if="selectionHoldStore.active" class="dance-floor-hold">
            <span>Билеты удерживаются</span>
            <HoldCountdown />
          </div>

          <!-- Quantity Selector -->
          <div class="quantity-section">
            <div class="quantity-heading">
              <span>Количество билетов</span>
              <span class="quantity-limits">
                до {{ Math.min(danceFloorAvailableSeats, 10 - seatStore.selected.size) }}
              </span>
            </div>
            <div class="quantity-controls">
              <button
                class="quantity-btn quantity-minus"
                type="button"
                aria-label="Убрать билет"
                @click="seatStore.setDanceFloorQuantity(Math.max(0, seatStore.danceFloorQuantity - 1))"
                :disabled="seatStore.danceFloorQuantity <= 0"
              >
                <i class="bi bi-dash-lg"></i>
              </button>

              <div class="quantity-display">
                <input
                  type="number"
                  class="quantity-input"
                  aria-label="Количество билетов"
                  v-model.number="seatStore.danceFloorQuantity"
                  @input="seatStore.setDanceFloorQuantity(Number(($event.target as HTMLInputElement).value) || 0)"
                  min="0"
                  :max="Math.min(danceFloorAvailableSeats, 10 - seatStore.selected.size)"
                />
              </div>

              <button
                class="quantity-btn quantity-plus"
                type="button"
                aria-label="Добавить билет"
                @click="seatStore.setDanceFloorQuantity(Math.min(danceFloorAvailableSeats, 10 - seatStore.selected.size, seatStore.danceFloorQuantity + 1))"
                :disabled="seatStore.danceFloorQuantity >= Math.min(danceFloorAvailableSeats, 10 - seatStore.selected.size)"
              >
                <i class="bi bi-plus-lg"></i>
              </button>
            </div>
          </div>

          <!-- Итого -->
          <div v-if="seatStore.danceFloorQuantity > 0" class="total-section">
            <div class="total-row">
              <span class="total-label">Итого:</span>
              <span class="total-amount">{{ formatPrice(seatStore.danceFloorQuantity * danceFloorPrice) }}</span>
            </div>
          </div>
        </div>

        <!-- Кнопки действий -->
        <div class="dance-floor-modal-footer">
          <button
            class="btn-add"
            type="button"
            @click="addDanceFloorTickets(seatStore.danceFloorQuantity)"
            :disabled="seatStore.danceFloorQuantity <= 0"
          >
            <i class="bi bi-cart-plus"></i>
            <span class="btn-text">Добавить в корзину</span>
            <span v-if="seatStore.danceFloorQuantity > 0" class="btn-quantity">{{ seatStore.danceFloorQuantity }}</span>
          </button>
          <button
            class="btn-cancel"
            type="button"
            @click="showDanceFloorSelector = false"
          >
            Отмена
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, watch, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { isEmbedCheckout, paymentPath, shouldOpenPaymentPage } from '../utils/paymentPath';
import { publicOrderNumber } from '../utils/orderNumber';
import { previewPromoCode } from '../services/api';
import HallMap from './HallMap.vue';
import { formatSeatPlace } from '../utils/seatLabel';
import LegendPanel from './LegendPanel.vue';
import { useSeatStore } from '../stores/seatStore';
import { useReservationStore } from '../stores/reservationStore';
import ContactFields from './ContactFields.vue';
import HoldCountdown from './HoldCountdown.vue';
import { useSelectionHoldStore } from '../stores/selectionHoldStore';

const props = defineProps<{
  open: boolean;
  concertId: number;
  sessionId?: number | null;
  schemeUrl?: string | null;
  concertTitle?: string | null;
  concertDate?: string | null;
  venue?: string | null;
}>();

const concertTitle = computed(() => (props.concertTitle || '').trim());
const eventMeta = computed(() => {
  const parts: string[] = [];
  if (props.concertDate) {
    const date = new Date(props.concertDate);
    if (!Number.isNaN(date.getTime())) {
      const day = date.toLocaleDateString('ru-RU', {
        timeZone: 'Europe/Moscow',
        day: 'numeric',
        month: 'long'
      });
      const time = date.toLocaleTimeString('ru-RU', {
        timeZone: 'Europe/Moscow',
        hour: '2-digit',
        minute: '2-digit'
      });
      const weekday = date.toLocaleDateString('ru-RU', {
        timeZone: 'Europe/Moscow',
        weekday: 'short'
      }).replace('.', '');
      parts.push(`${day} ${time} (${weekday})`);
    }
  }
  const venue = (props.venue || '').trim();
  if (venue) parts.push(venue);
  return parts.join(' · ');
});

const emit = defineEmits(['close']);

const route = useRoute();
const router = useRouter();
const seatStore = useSeatStore();
const reservationStore = useReservationStore();
const promoMessage = ref('');
const promoError = ref('');
const selectionHoldStore = useSelectionHoldStore();
const holdReady = ref(false);

const ticketWord = (count: number) => {
  const lastDigit = count % 10;
  const lastTwoDigits = count % 100;
  if (lastTwoDigits >= 11 && lastTwoDigits <= 19) return 'билетов';
  if (lastDigit === 1) return 'билет';
  if (lastDigit >= 2 && lastDigit <= 4) return 'билета';
  return 'билетов';
};

let selectionClosed = false;
let restoreGeneration = 0;

const restoreSelectionHold = async () => {
  const generation = ++restoreGeneration;
  selectionClosed = false;
  holdReady.value = false;
  selectionHoldStore.useSession(props.sessionId);
  await seatStore.init(props.concertId, props.sessionId);
  const restored = await selectionHoldStore.restore(props.concertId);
  if (selectionClosed || generation !== restoreGeneration) return;
  if (restored && (restored.seatIds.length > 0 || restored.danceFloorSeatIds.length > 0)) {
    seatStore.selected = new Set(restored.seatIds.filter((id) => seatStore.seats.some((seat) => seat.id === id && seat.tableNumber !== 0)));
    seatStore.danceFloorQuantity = restored.danceFloorSeatIds.length;
    const danceSeat = seatStore.seats.find((seat) => restored.danceFloorSeatIds.includes(seat.id));
    if (danceSeat) seatStore.danceFloorPrice = danceSeat.priceCents;
  }
  holdReady.value = true;
  if (seatStore.selected.size > 0 || seatStore.danceFloorQuantity > 0) {
    await syncSelectionHold();
  }
};

const syncSelectionHold = async () => {
  if (!holdReady.value || selectionClosed) return;
  try {
    await selectionHoldStore.sync(props.concertId, {
      seatIds: Array.from(seatStore.selected.values()),
      danceFloorQuantity: seatStore.danceFloorQuantity
    });
    await seatStore.loadSeats();
  } catch {
    const held = new Set(selectionHoldStore.seatIds);
    seatStore.selected = new Set(Array.from(seatStore.selected.values()).filter((id) => held.has(id)));
    seatStore.danceFloorQuantity = selectionHoldStore.danceFloorSeatIds.length;
    await seatStore.loadSeats();
  }
};
const consentToProcessing = ref(false);
const checkoutStep = ref<'map' | 'confirm' | 'contacts' | 'done'>('map');
const successOrderNumber = ref<string | null>(null);
const promoOpen = ref(false);
const showDanceFloorSelector = ref(false);
const danceFloorAvailableSeats = ref(0);
const danceFloorPrice = ref(0);

// Функция форматирования цены
const formatPrice = (cents: number) =>
  new Intl.NumberFormat('ru-RU', {
    style: 'currency',
    currency: 'RUB'
  }).format(cents / 100);

const formatRub = (cents: number) =>
  `${Math.round(cents / 100).toLocaleString('ru-RU')} руб.`;

const selectedSeats = computed(() => seatStore.selectedSeats);
const ticketCount = computed(() => selectedSeats.value.length + seatStore.danceFloorQuantity);
const hasTickets = computed(() => ticketCount.value > 0);
const total = computed(() => seatStore.totalSelectedPrice);
const reservationLoading = computed(() => reservationStore.loading);
const reservationError = computed(() => reservationStore.error);

const openConfirm = () => {
  if (!hasTickets.value) return;
  checkoutStep.value = 'confirm';
};

onMounted(() => {
  if (props.open) {
    restoreSelectionHold();
  }
});

watch(
  () => [
    Array.from(seatStore.selected.values()).sort((a, b) => a - b).join(','),
    seatStore.danceFloorQuantity
  ],
  () => {
    syncSelectionHold();
  }
);

watch(
  () => selectionHoldStore.expiredMessage,
  (message) => {
    if (!message || !holdReady.value) return;
    if (seatStore.selected.size > 0 || seatStore.danceFloorQuantity > 0) {
      seatStore.selected = new Set();
      seatStore.danceFloorQuantity = 0;
      seatStore.loadSeats();
    }
  }
);

watch(
  () => props.open,
  (open) => {
    if (open) {
      restoreSelectionHold();
      consentToProcessing.value = false;
      checkoutStep.value = 'map';
      promoOpen.value = false;
    }
  }
);

watch(
  () => ticketCount.value,
  (count) => {
    if (count === 0 && checkoutStep.value !== 'done') checkoutStep.value = 'map';
  }
);

const embedCheckout = computed(() => route.meta.widget === true || route.query.embed === '1' || isEmbedCheckout());

const applyPromo = async () => {
  promoMessage.value = '';
  promoError.value = '';
  const code = reservationStore.promoCode.trim();
  if (!code) {
    promoError.value = 'Введите промокод';
    return;
  }
  try {
    const preview = await previewPromoCode({
      code,
      concertId: props.concertId,
      seatIds: [
        ...selectedSeats.value.map((seat) => seat.id),
        ...selectionHoldStore.danceFloorSeatIds
      ]
    });
    promoMessage.value = `${preview.message}: ${Math.round(preview.discountedAmountCents / 100).toLocaleString('ru-RU')} ₽`;
  } catch (err: unknown) {
    const message = (err as { response?: { data?: { message?: string } } }).response?.data?.message;
    promoError.value = message || 'Промокод не подошёл';
  }
};

const submitReservation = async () => {
  if (!consentToProcessing.value) {
    reservationStore.error = 'Необходимо дать согласие на обработку персональных данных';
    return;
  }
  await reservationStore.submitReservation(props.concertId, consentToProcessing.value);
  const reservationId = reservationStore.lastReservation?.reservationId;
  if (reservationStore.successMessage && reservationId) {
    if (await shouldOpenPaymentPage(reservationId)) {
      await router.push(paymentPath(reservationId, embedCheckout.value));
      return;
    }
    successOrderNumber.value = publicOrderNumber(reservationId);
    checkoutStep.value = 'done';
  }
};

const releaseSelectionOnClose = async () => {
  if (selectionClosed) return;
  selectionClosed = true;
  restoreGeneration++;
  holdReady.value = false;
  seatStore.clearSelection();
  showDanceFloorSelector.value = false;
  checkoutStep.value = 'map';
  await selectionHoldStore.release(props.concertId);
};

const close = () => {
  showCloseConfirm.value = false;
  void releaseSelectionOnClose();
  emit('close');
};

const showCloseConfirm = ref(false);

const requestClose = () => {
  const hasTickets = selectedSeats.value.length > 0 || seatStore.danceFloorQuantity > 0;
  if (hasTickets && !reservationStore.successMessage) {
    showCloseConfirm.value = true;
    return;
  }
  close();
};

const stayInPurchase = () => {
  showCloseConfirm.value = false;
};

onBeforeUnmount(() => {
  void releaseSelectionOnClose();
});

const onDanceFloorClicked = (data: { availableSeats: number; price: number }) => {
  danceFloorAvailableSeats.value = data.availableSeats;
  danceFloorPrice.value = data.price;
  showDanceFloorSelector.value = true;
};

const addDanceFloorTickets = (quantity: number) => {
  seatStore.setDanceFloorQuantity(quantity);
  seatStore.danceFloorPrice = danceFloorPrice.value;
  showDanceFloorSelector.value = false;
};

const removeDanceFloorTickets = () => {
  seatStore.setDanceFloorQuantity(0);
};

const removeSelectedSeat = (seatId: number) => {
  if (seatStore.selected.has(seatId)) {
    seatStore.toggleSeat(seatId);
  }
};

const getCategoryDisplayName = (categoryName: string) => {
  // Убираем цену из названия категории (удаляем все цифры, пробелы и символ ₽)
  return categoryName.replace(/\s*\d+[\s₽]*/g, '').trim() || categoryName;
};

const getTicketText = (count: number): string => {
  const lastDigit = count % 10;
  const lastTwoDigits = count % 100;
  
  if (lastTwoDigits >= 11 && lastTwoDigits <= 19) {
    return `${count} билетов`;
  }
  
  if (lastDigit === 1) {
    return `${count} билет`;
  } else if (lastDigit >= 2 && lastDigit <= 4) {
    return `${count} билета`;
  } else {
    return `${count} билетов`;
  }
};
</script>

<style scoped>
.seat-picker {
  padding: 20px 24px 16px;
  background: #fff;
}

.seat-picker__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 12px;
}

.seat-picker__title {
  margin: 0;
  font-size: 1.35rem;
  font-weight: 700;
  line-height: 1.2;
}

.seat-picker__meta {
  margin: 4px 0 0;
  color: #6c757d;
  font-size: 0.9rem;
}

.seat-picker__close {
  width: 36px;
  height: 36px;
  border: 0;
  border-radius: 50%;
  background: #f1f3f5;
  color: #212529;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.seat-picker__legend {
  margin-bottom: 12px;
}

.seat-picker__map {
  flex: 1 1 auto;
  min-height: 0;
  border: 1px solid rgba(0, 0, 0, 0.08);
  border-radius: 16px;
  padding: 12px;
  display: flex;
  flex-direction: column;
  position: relative;
  background: #fff;
}

.selection-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid rgba(0, 0, 0, 0.06);
}

.selection-bar__info {
  min-width: 0;
  flex: 1;
}

.selection-bar__tickets {
  display: flex;
  flex-wrap: nowrap;
  gap: 10px;
  overflow-x: auto;
  overflow-y: hidden;
  padding-bottom: 4px;
  -webkit-overflow-scrolling: touch;
}

.selection-bar__place {
  position: relative;
  flex: 0 0 auto;
  min-width: 168px;
  padding: 8px 28px 8px 10px;
  border: 1px solid rgba(0, 0, 0, 0.08);
  border-radius: 12px;
  background: #f8f9fa;
}

.selection-bar__remove {
  position: absolute;
  top: 6px;
  right: 6px;
  width: 20px;
  height: 20px;
  border: 0;
  border-radius: 50%;
  background: #e9ecef;
  color: #212529;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0;
  line-height: 1;
}

.selection-bar__remove:hover {
  background: #dee2e6;
}

.selection-bar__buy {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-shrink: 0;
}

.selection-bar__total {
  font-size: 1.35rem;
  font-weight: 700;
  white-space: nowrap;
}

.selection-bar__btn-mobile {
  display: none;
}

.selection-bar__btn,
.checkout-sheet__next {
  border: 0;
  border-radius: 10px;
  background: #1aa37a;
  color: #fff;
  font-weight: 700;
  padding: 10px 18px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 140px;
}

.selection-bar__btn:disabled,
.checkout-sheet__next:disabled {
  opacity: 0.55;
}

.checkout-sheet-wrapper {
  position: fixed;
  inset: 0;
  z-index: 1200;
}

.checkout-sheet-backdrop {
  position: absolute;
  inset: 0;
  background: rgba(0, 0, 0, 0.35);
}

.checkout-sheet {
  position: absolute;
  top: 0;
  right: 0;
  width: min(420px, 100%);
  height: 100%;
  background: #fff;
  box-shadow: -8px 0 24px rgba(0, 0, 0, 0.12);
  padding: 20px 22px 24px;
  display: flex;
  flex-direction: column;
  overflow-y: auto;
}

.checkout-sheet__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 18px;
}

.checkout-sheet__title {
  margin: 0 0 16px;
  font-size: 1.6rem;
  font-weight: 800;
}

.checkout-sheet__event {
  padding-bottom: 14px;
  margin-bottom: 8px;
  border-bottom: 1px solid #eceff1;
}

.checkout-sheet__seats {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 12px 0 8px;
}

.checkout-sheet__seat {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid #eceff1;
}

.checkout-sheet__total {
  font-size: 1.4rem;
  font-weight: 800;
  margin: 8px 0 16px;
}

.checkout-sheet__promo-link {
  align-self: flex-start;
  border: 0;
  background: none;
  color: #1aa37a;
  padding: 0;
  margin-bottom: 24px;
}

.checkout-sheet__actions {
  margin-top: auto;
  display: flex;
  gap: 10px;
}

.checkout-sheet__back {
  flex: 1;
  border: 0;
  border-radius: 10px;
  background: #f1f3f5;
  color: #212529;
  font-weight: 600;
  padding: 12px 16px;
}

.checkout-sheet__next {
  flex: 1;
}

@keyframes fadeIn {
  from { opacity: 0; }
  to { opacity: 1; }
}

@media (max-width: 767px) {
  .seat-picker {
    height: 100dvh;
    padding: 0;
    overflow: hidden;
    background: #f3f4f6;
  }

  .seat-picker__header {
    margin: 0;
    padding: 14px 16px 10px;
    background: #fff;
  }

  .seat-picker__title {
    font-size: 1.2rem;
  }

  .seat-picker__close {
    background: #1a1a1a;
    color: #fff;
  }

  .seat-picker__legend {
    margin: 0;
    padding: 10px 16px 8px;
  }

  .seat-picker__map {
    border: 0;
    border-radius: 0;
    padding: 0;
    background: #f3f4f6;
  }

  .selection-bar {
    flex-direction: column;
    align-items: stretch;
    margin: 0;
    padding: 10px 16px calc(12px + env(safe-area-inset-bottom));
    border: 0;
    background: #f3f4f6;
  }

  .selection-bar__info,
  .selection-bar__total,
  .selection-bar__btn-desktop {
    display: none;
  }

  .selection-bar__btn-mobile {
    display: inline;
  }

  .selection-bar__buy {
    width: 100%;
  }

  .selection-bar__btn {
    width: 100%;
    min-height: 48px;
    border-radius: 12px;
    font-size: 1rem;
  }
}

/* Модальное окно Quantity Selector для танцпола */
.dance-floor-modal-backdrop {
  position: fixed;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  background: rgba(0, 0, 0, 0.6);
  backdrop-filter: blur(8px);
  z-index: 1070;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 1rem;
  animation: fadeIn 0.3s ease-out;
}

@keyframes fadeIn {
  from {
    opacity: 0;
  }
  to {
    opacity: 1;
  }
}

.dance-floor-modal {
  background: #ffffff;
  border-radius: 24px;
  border: 1px solid rgba(0, 0, 0, 0.06);
  box-shadow: 0 24px 64px rgba(0, 0, 0, 0.28);
  width: 100%;
  max-width: 400px;
  max-height: 90vh;
  overflow-x: hidden;
  overflow-y: auto;
  animation: slideUp 0.35s cubic-bezier(0.22, 1, 0.36, 1);
  position: relative;
}

@keyframes slideUp {
  from {
    transform: translateY(24px) scale(0.97);
    opacity: 0;
  }
  to {
    transform: translateY(0) scale(1);
    opacity: 1;
  }
}

.dance-floor-modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 20px 22px;
  background: #0b0b0b;
  border-bottom: 3px solid #dbff06;
  color: #fff;
}

.dance-floor-heading {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.dance-floor-icon {
  width: 44px;
  height: 44px;
  flex: 0 0 44px;
  background: #dbff06;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.dance-floor-icon i {
  font-size: 1.25rem;
  color: #0b0b0b;
}

.dance-floor-modal-title {
  margin: 0;
  font-size: 1.25rem;
  font-weight: 800;
  line-height: 1.2;
  color: #fff;
}

.dance-floor-close-btn {
  width: 36px;
  height: 36px;
  flex: 0 0 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.18);
  background: rgba(255, 255, 255, 0.08);
  color: #fff;
  cursor: pointer;
  transition: background 0.2s ease, color 0.2s ease, border-color 0.2s ease;
}

.dance-floor-close-btn:hover,
.dance-floor-close-btn:focus-visible {
  background: #dbff06;
  border-color: #dbff06;
  color: #0b0b0b;
  outline: none;
}

.dance-floor-close-btn i {
  font-size: 0.85rem;
}

.dance-floor-modal-body {
  padding: 22px 22px 8px;
}

.dance-floor-description {
  color: #5f6368;
  font-size: 0.92rem;
  line-height: 1.5;
  margin: 0 0 16px;
  text-align: center;
}

.dance-floor-price {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 16px 12px;
  margin-bottom: 20px;
  border-radius: 18px;
  background: #f6f7f4;
  border: 1px solid #eceee8;
}

.price-amount {
  font-size: 2rem;
  font-weight: 800;
  line-height: 1.15;
  color: #111;
  letter-spacing: -0.02em;
}

.price-label {
  color: #6b7075;
  font-size: 0.78rem;
  font-weight: 600;
}

.availability-info {
  display: inline-flex;
  align-items: center;
  gap: 0.4rem;
  background: linear-gradient(135deg, #d4edda 0%, #c3e6cb 100%);
  color: #155724;
  padding: 0.4rem 0.8rem;
  border-radius: 16px;
  font-size: 0.8rem;
  font-weight: 600;
  margin-bottom: 1rem;
  border: 1px solid rgba(21, 87, 36, 0.1);
}

.availability-info i {
  font-size: 0.9rem;
}

.quantity-section {
  margin-bottom: 18px;
}

.quantity-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  font-size: 0.88rem;
  font-weight: 700;
  color: #1d1f23;
}

.quantity-limits {
  padding: 3px 10px;
  border-radius: 999px;
  background: #f1f2ef;
  color: #5f6368;
  font-size: 0.75rem;
  font-weight: 600;
}

.quantity-controls {
  display: grid;
  grid-template-columns: 52px 1fr 52px;
  align-items: center;
  gap: 6px;
  padding: 6px;
  border-radius: 18px;
  background: #f6f7f4;
  border: 1px solid #e6e8e2;
}

.quantity-btn {
  width: 52px;
  height: 48px;
  border-radius: 14px;
  border: 1px solid #1a1a1a;
  background: #1a1a1a;
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  transition: background 0.2s ease, color 0.2s ease, border-color 0.2s ease;
  font-size: 1rem;
}

.quantity-btn:hover:not(:disabled),
.quantity-btn:focus-visible:not(:disabled) {
  background: #dbff06;
  border-color: #dbff06;
  color: #0b0b0b;
  outline: none;
}

.quantity-btn:disabled {
  background: #fff;
  border-color: #e1e3de;
  color: #b4b8bd;
  cursor: not-allowed;
}

.quantity-display {
  display: flex;
  align-items: center;
  justify-content: center;
  min-width: 0;
}

.quantity-input {
  width: 100%;
  height: 48px;
  text-align: center;
  border: none;
  border-radius: 12px;
  padding: 0;
  font-size: 1.5rem;
  font-weight: 800;
  color: #111;
  background: transparent;
  -moz-appearance: textfield;
  appearance: textfield;
}

.quantity-input::-webkit-outer-spin-button,
.quantity-input::-webkit-inner-spin-button {
  -webkit-appearance: none;
  margin: 0;
}

.quantity-input:focus {
  outline: none;
  background: #fff;
  box-shadow: 0 0 0 2px #dbff06;
}

.total-section {
  background: #f7ffd1;
  border-radius: 16px;
  padding: 14px 16px;
  border: 1px solid #e4f58a;
  margin-bottom: 4px;
}

.total-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.total-label {
  color: #30332b;
  font-weight: 600;
  font-size: 0.92rem;
}

.total-amount {
  font-size: 1.2rem;
  font-weight: 800;
  color: #111;
}

.dance-floor-modal-footer {
  display: grid;
  grid-template-columns: 1fr;
  gap: 8px;
  padding: 16px 22px 22px;
  background: #fff;
}

.btn-add {
  min-height: 50px;
  padding: 0.8rem 1rem;
  border-radius: 14px;
  border: 1px solid #1a1a1a;
  background: #1a1a1a;
  color: #fff;
  font-weight: 700;
  font-size: 0.95rem;
  cursor: pointer;
  transition: background 0.2s ease, color 0.2s ease, border-color 0.2s ease;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.5rem;
}

.btn-add:hover:not(:disabled),
.btn-add:active:not(:disabled),
.btn-add:focus-visible:not(:disabled) {
  background: #dbff06;
  border-color: #dbff06;
  color: #0b0b0b;
  outline: none;
}

.btn-add:disabled {
  background: #eceeeb;
  border-color: #eceeeb;
  color: #9aa0a6;
  cursor: not-allowed;
}

.btn-add i {
  font-size: 1rem;
}

.btn-text {
  line-height: 1;
}

.btn-quantity {
  min-width: 24px;
  height: 24px;
  padding: 0 7px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #dbff06;
  color: #0b0b0b;
  font-size: 0.8rem;
  font-weight: 800;
}

.btn-add:hover:not(:disabled) .btn-quantity,
.btn-add:focus-visible:not(:disabled) .btn-quantity {
  background: #0b0b0b;
  color: #dbff06;
}

.btn-cancel {
  min-height: 44px;
  padding: 0.6rem 1rem;
  border-radius: 14px;
  border: 1px solid transparent;
  background: transparent;
  color: #3c4043;
  font-weight: 600;
  font-size: 0.92rem;
  cursor: pointer;
  transition: background 0.2s ease, color 0.2s ease;
}

.btn-cancel:hover,
.btn-cancel:active,
.btn-cancel:focus-visible {
  background: #f1f2ef;
  color: #111;
  outline: none;
}

/* Адаптивность */
@media (max-width: 480px) {
  .dance-floor-modal {
    margin: 0.5rem;
    max-width: calc(100vw - 1rem);
    max-height: calc(100vh - 2rem);
    border-radius: 20px;
  }

  .dance-floor-modal-header {
    padding: 16px 16px;
  }

  .dance-floor-modal-body {
    padding: 18px 16px 6px;
  }

  .dance-floor-modal-footer {
    padding: 12px 16px 16px;
  }

  .price-amount {
    font-size: 1.75rem;
  }

  .dance-floor-modal-title {
    font-size: 1.1rem;
  }
}

.close-confirm-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1090;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 1rem;
  background: rgba(0, 0, 0, 0.62);
  backdrop-filter: blur(6px);
}

.close-confirm {
  width: 100%;
  max-width: 420px;
  overflow: hidden;
  border-radius: 22px;
  background: #fff;
  box-shadow: 0 24px 64px rgba(0, 0, 0, 0.3);
  animation: slideUp 0.25s cubic-bezier(0.22, 1, 0.36, 1);
}

.close-confirm-header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 18px 22px;
  background: #0b0b0b;
  border-bottom: 3px solid #dbff06;
  color: #fff;
}

.close-confirm-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 42px;
  height: 42px;
  border-radius: 12px;
  background: #dbff06;
  color: #0b0b0b;
  font-size: 1.25rem;
}

.close-confirm-title {
  margin: 0;
  font-size: 1.15rem;
  font-weight: 700;
}

.close-confirm-body {
  padding: 20px 22px 8px;
  color: #30332b;
  font-size: 0.95rem;
  line-height: 1.45;
}

.close-confirm-body p {
  margin: 0;
}

.close-confirm-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  padding: 16px 22px 22px;
}

.close-confirm-stay,
.close-confirm-leave {
  min-height: 48px;
  border-radius: 12px;
  font-weight: 700;
  transition: background 0.18s ease, color 0.18s ease, border-color 0.18s ease;
}

.close-confirm-stay {
  border: 1px solid #0b0b0b;
  background: #0b0b0b;
  color: #fff;
}

.close-confirm-stay:hover {
  background: #dbff06;
  border-color: #dbff06;
  color: #0b0b0b;
}

.close-confirm-leave {
  border: 1px solid #d0d3d6;
  background: #fff;
  color: #1f2328;
}

.close-confirm-leave:hover {
  border-color: #1f2328;
  background: #f3f4f5;
}

.dance-floor-remaining {
  margin-top: 6px;
  color: #5f6368;
  font-size: 0.82rem;
}

.dance-floor-hold {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin: -6px 0 16px;
  color: #30332b;
  font-size: 0.85rem;
  font-weight: 600;
}
</style>

