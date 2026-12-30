<template>
  <div v-if="open" class="modal-backdrop-custom" @click.self="requestClose">
    <div class="modal-panel simple-ticket-panel p-4">
      <div class="d-flex justify-content-between align-items-center mb-3">
        <div>
          <h2 class="h4 mb-1">{{ successMessage ? 'Заявка принята' : selectedCategory ? 'Оформление заказа' : 'Купить билеты' }}</h2>
          <p class="text-body-secondary mb-0">
            {{ successMessage ? 'С вами свяжется менеджер' : selectedCategory ? `${selectedCategory.name} — ${formatPrice(selectedCategory.priceCents)} за билет` : 'Выберите категорию билетов' }}
          </p>
        </div>
        <button class="btn btn-outline-secondary" @click="requestClose">
          <i class="bi bi-x-lg me-1" /> Закрыть
        </button>
      </div>

      <div v-if="loading" class="text-center py-4">
        <div class="spinner-border" role="status">
          <span class="visually-hidden">Загрузка...</span>
        </div>
      </div>

      <div v-else-if="categories.length === 0" class="alert alert-warning">
        Нет доступных категорий билетов.
      </div>

      <!-- Шаг 1: Выбор категории -->
      <div v-else-if="!selectedCategory" class="simple-ticket-content">
        <!-- Карточки категорий -->
        <div class="category-cards">
          <div
            v-for="cat in categories"
            :key="cat.id"
            class="category-card border rounded-4 p-4 mb-3 cursor-pointer"
            :style="cat.colorHex ? { borderLeft: `4px solid ${cat.colorHex}` } : {}"
            @click="selectCategory(cat)"
          >
            <div class="d-flex justify-content-between align-items-center">
              <div class="flex-grow-1">
                <h3 class="h5 mb-2">{{ cat.name }}</h3>
                <p v-if="cat.description" class="text-body-secondary mb-2">{{ cat.description }}</p>
                <div class="d-flex align-items-center gap-3 mb-2">
                  <div>
                    <span class="fw-bold text-primary fs-4">{{ formatPrice(cat.priceCents) }}</span>
                    <span class="text-body-secondary small"> за билет</span>
                  </div>
                </div>
              </div>
              <div class="text-end">
                <button class="btn btn-primary btn-lg">
                  Выбрать
                  <i class="bi bi-arrow-right ms-2"></i>
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div v-else-if="successMessage" class="simple-ticket-content simple-success">
        <h3 class="h5 mb-2">Заявка принята</h3>
        <p class="mb-2">С вами свяжется менеджер.</p>
        <p v-if="successOrderNumber" class="mb-3">
          Номер заказа: <strong>{{ successOrderNumber }}</strong>
        </p>
        <p class="text-body-secondary mb-0">Он напишет или позвонит по контактам из заявки. После подтверждения билеты придут на почту.</p>
      </div>

      <!-- Шаг 2: Выбор количества и оформление -->
      <div v-else class="simple-ticket-content">
        <button class="btn btn-outline-secondary btn-sm mb-3" @click="selectedCategory = null">
          <i class="bi bi-arrow-left me-1"></i>
          Назад к выбору категории
        </button>

        <!-- Информация о выбранной категории -->
        <div class="selected-category-info border rounded-4 p-3 mb-4" 
             :style="selectedCategory.colorHex ? { borderLeft: `4px solid ${selectedCategory.colorHex}` } : {}">
          <h4 class="h6 mb-2">{{ selectedCategory.name }}</h4>
          <div class="d-flex align-items-center gap-3 mb-2">
            <div>
              <span class="fw-bold text-primary fs-5">{{ formatPrice(selectedCategory.priceCents) }}</span>
              <span class="text-body-secondary small"> за билет</span>
            </div>
          </div>
        </div>

        <!-- Выбор количества -->
        <div class="quantity-section mb-4">
          <label class="form-label fw-semibold">Количество билетов</label>
          <div class="quantity-controls-large d-flex align-items-center gap-3">
            <button
              type="button"
              class="btn btn-outline-secondary"
              :disabled="selectedQuantity <= 1"
              @click="selectedQuantity = Math.max(1, selectedQuantity - 1)"
            >
              <i class="bi bi-dash-lg"></i>
            </button>
            <input
              type="number"
              class="form-control form-control-lg quantity-input-large text-center"
              v-model.number="selectedQuantity"
              :min="1"
              :max="Math.min(selectedCategory.availableCount, 10)"
            />
            <button
              type="button"
              class="btn btn-outline-primary"
              :disabled="selectedQuantity >= Math.min(selectedCategory.availableCount, 10)"
              @click="selectedQuantity = Math.min(selectedCategory.availableCount, 10, selectedQuantity + 1)"
            >
              <i class="bi bi-plus-lg"></i>
            </button>
          </div>
          <small class="text-body-secondary">Один билет — один стул. На бланке будет номер стола. Максимум 10 билетов. Выбранные билеты удерживаются за вами 15 минут, пока вы заполняете данные. После отправки заявки место удерживается до подтверждения менеджером.</small>
          <div v-if="selectionHoldStore.active" class="d-flex align-items-center gap-2 mt-2">
            <span class="small">Билеты удерживаются</span>
            <HoldCountdown />
          </div>
          <p v-if="selectionHoldStore.expiredMessage" class="text-danger small mt-2 mb-0">{{ selectionHoldStore.expiredMessage }}</p>
          <p v-else-if="selectionHoldStore.error" class="text-danger small mt-2 mb-0">{{ selectionHoldStore.error }}</p>
        </div>

        <!-- Итого -->
        <div class="total-section border rounded-4 p-3 bg-light mb-4">
          <div class="d-flex justify-content-between align-items-center">
            <span class="fw-semibold">Итого:</span>
            <span class="fw-bold text-primary fs-4">{{ formatPrice(selectedQuantity * selectedCategory.priceCents) }}</span>
          </div>
          <small class="text-body-secondary">{{ selectedQuantity }} {{ ticketText(selectedQuantity) }}</small>
        </div>

        <ContactFields
          v-model:name="contact.name"
          v-model:phone="contact.phone"
          v-model:email="contact.email"
        />

        <div class="mb-3">
          <label class="form-label" for="promoSimple">Промокод</label>
          <div class="d-flex gap-2">
            <input id="promoSimple" v-model="promoCode" class="form-control" maxlength="64" placeholder="Если есть" />
            <button type="button" class="btn btn-outline-secondary" @click="applyPromo">Применить</button>
          </div>
          <p v-if="promoMessage" class="text-success small mb-0 mt-1">{{ promoMessage }}</p>
          <p v-if="promoError" class="text-danger small mb-0 mt-1">{{ promoError }}</p>
        </div>

        <!-- Согласие и кнопка -->
        <div class="form-check mb-3">
          <input
            class="form-check-input"
            type="checkbox"
            id="consentCheckboxSimple"
            v-model="consentToProcessing"
          />
          <label class="form-check-label" for="consentCheckboxSimple">
            Я согласен на обработку персональных данных
          </label>
        </div>

        <button
          class="btn btn-primary btn-lg w-100 btn-buy-accent"
          :disabled="!canSubmit || reservationLoading"
          @click="submitReservation"
        >
          <span v-if="reservationLoading" class="spinner-border spinner-border-sm me-2"></span>
          Купить {{ selectedQuantity }} {{ ticketText(selectedQuantity) }}
          <HoldCountdown class="ms-2" />
        </button>

        <p v-if="error" class="text-danger mt-3 mb-0">
          <i class="bi bi-exclamation-circle me-1"></i>{{ error }}
        </p>
        <p v-else class="text-body-secondary small mt-3 mb-0">
          После заявки с вами свяжется менеджер. Если у организатора включена оплата на карту или tips.tips, откроется страница оплаты.
        </p>
      </div>
    </div>

    <div
      v-if="showCloseConfirm"
      class="close-confirm-backdrop"
      @click.self="showCloseConfirm = false"
    >
      <div class="close-confirm" role="dialog" aria-modal="true" aria-labelledby="simple-close-confirm-title">
        <div class="close-confirm-header">
          <div class="close-confirm-icon">
            <i class="bi bi-ticket-perforated"></i>
          </div>
          <h3 id="simple-close-confirm-title" class="close-confirm-title">Закрыть покупку билетов?</h3>
        </div>
        <div class="close-confirm-body">
          <p>
            В корзине {{ selectedQuantity }} {{ ticketText(selectedQuantity) }}.
            Если закрыть покупку, выбранные билеты освободятся и станут доступны другим покупателям.
          </p>
        </div>
        <div class="close-confirm-actions">
          <button type="button" class="close-confirm-stay" @click="showCloseConfirm = false">Остаться</button>
          <button type="button" class="close-confirm-leave" @click="handleClose">Закрыть</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import type { SeatCategoryWithAvailability } from '../types';
import { fetchConcertCategoriesWithAvailabilityBySlug, createReservation, previewPromoCode } from '../services/api';
import { isEmbedCheckout, paymentPath, shouldOpenPaymentPage } from '../utils/paymentPath';
import { publicOrderNumber } from '../utils/orderNumber';
import ContactFields from './ContactFields.vue';
import HoldCountdown from './HoldCountdown.vue';
import { useSelectionHoldStore } from '../stores/selectionHoldStore';
import { isCompleteRussianPhone, isEmail, normalizeRussianPhone } from '../utils/contact';

const props = defineProps<{
  open: boolean;
  concertId: number;
  sessionId?: number | null;
  concertSlug: string;
}>();

const emit = defineEmits(['close']);

const route = useRoute();
const router = useRouter();
const selectionHoldStore = useSelectionHoldStore();
const promoCode = ref('');
const promoMessage = ref('');
const promoError = ref('');
const embedCheckout = computed(() => route.meta.widget === true || route.query.embed === '1' || isEmbedCheckout());
const restoringSimple = ref(false);
const loading = ref(false);
const categories = ref<SeatCategoryWithAvailability[]>([]);
const selectedCategory = ref<SeatCategoryWithAvailability | null>(null);
const selectedQuantity = ref(1);
const consentToProcessing = ref(false);
const reservationLoading = ref(false);
const successMessage = ref<string | null>(null);
const successOrderNumber = ref<string | null>(null);
const error = ref<string | null>(null);

const contact = ref({
  name: '',
  phone: '',
  email: ''
});

const canSubmit = computed(() =>
  selectedQuantity.value > 0 &&
  contact.value.name.trim().length > 0 &&
  isCompleteRussianPhone(contact.value.phone) &&
  isEmail(contact.value.email) &&
  consentToProcessing.value
);

const formatPrice = (cents: number) =>
  new Intl.NumberFormat('ru-RU', {
    style: 'currency',
    currency: 'RUB'
  }).format(cents / 100);

const selectCategory = (cat: SeatCategoryWithAvailability) => {
  selectedCategory.value = cat;
  selectedQuantity.value = 1;
  error.value = null;
};

const ticketText = (count: number): string => {
  const lastDigit = count % 10;
  const lastTwoDigits = count % 100;
  if (lastTwoDigits >= 11 && lastTwoDigits <= 19) return 'билетов';
  if (lastDigit === 1) return 'билет';
  if (lastDigit >= 2 && lastDigit <= 4) return 'билета';
  return 'билетов';
};

const loadCategories = async () => {
  if (!props.concertSlug) return;
  loading.value = true;
  error.value = null;
  try {
    categories.value = await fetchConcertCategoriesWithAvailabilityBySlug(props.concertSlug, props.sessionId);
  } catch (e) {
    error.value = 'Не удалось загрузить категории';
    categories.value = [];
  } finally {
    loading.value = false;
  }
};

const submitReservation = async () => {
  if (!selectedCategory.value || selectedQuantity.value === 0) return;
  if (!contact.value.name.trim()) {
    error.value = 'Укажите имя';
    return;
  }
  if (!isCompleteRussianPhone(contact.value.phone)) {
    error.value = 'Телефон должен быть российским: +7 и 10 цифр';
    return;
  }
  if (!isEmail(contact.value.email)) {
    error.value = 'Укажите почту в формате name@mail.ru';
    return;
  }
  if (!consentToProcessing.value) {
    error.value = 'Необходимо дать согласие на обработку персональных данных';
    return;
  }

  reservationLoading.value = true;
  error.value = null;
  successMessage.value = null;

  try {
    await selectionHoldStore.waitForSync();
    if (selectionHoldStore.expiredMessage) {
      error.value = selectionHoldStore.expiredMessage;
      return;
    }
    const res = await createReservation({
      concertId: props.concertId,
      sessionId: props.sessionId,
      categoryQuantities: [{
        categoryId: selectedCategory.value.id,
        quantity: selectedQuantity.value
      }],
      buyerName: contact.value.name.trim(),
      buyerPhone: normalizeRussianPhone(contact.value.phone),
      buyerEmail: contact.value.email.trim(),
      holdToken: selectionHoldStore.holdToken,
      promoCode: promoCode.value.trim() || null
    });
    selectionHoldStore.forgetAfterReservation(props.concertId);

    successMessage.value = 'ok';
    successOrderNumber.value = publicOrderNumber(res.reservationId);
    if (await shouldOpenPaymentPage(res.reservationId)) {
      await router.push(paymentPath(res.reservationId, embedCheckout.value));
      return;
    }
  } catch (e) {
    const apiMessage = (e as { response?: { data?: { message?: string } } }).response?.data?.message;
    error.value = apiMessage || 'Не удалось создать бронь';
  } finally {
    reservationLoading.value = false;
  }
};

const applyPromo = async () => {
  promoMessage.value = '';
  promoError.value = '';
  const code = promoCode.value.trim();
  if (!code) {
    promoError.value = 'Введите промокод';
    return;
  }
  try {
    const preview = await previewPromoCode({
      code,
      concertId: props.concertId,
      categoryQuantities: selectedCategory.value
        ? [{ categoryId: selectedCategory.value.id, quantity: selectedQuantity.value }]
        : []
    });
    promoMessage.value = `${preview.message}: ${Math.round(preview.discountedAmountCents / 100).toLocaleString('ru-RU')} ₽`;
  } catch (err: unknown) {
    const message = (err as { response?: { data?: { message?: string } } }).response?.data?.message;
    promoError.value = message || 'Промокод не подошёл';
  }
};

const showCloseConfirm = ref(false);

const requestClose = () => {
  if (selectedCategory.value && !successMessage.value) {
    showCloseConfirm.value = true;
    return;
  }
  handleClose();
};

const handleClose = () => {
  showCloseConfirm.value = false;
  selectedCategory.value = null;
  selectedQuantity.value = 1;
  if (!successMessage.value) selectionHoldStore.release(props.concertId);
  emit('close');
};

watch(
  () => [selectedCategory.value?.id ?? null, selectedQuantity.value] as const,
  async ([categoryId, quantity]) => {
    if (!props.open || restoringSimple.value) return;
    try {
      if (categoryId == null) {
        if (selectionHoldStore.holdToken) await selectionHoldStore.release(props.concertId);
        return;
      }
      await selectionHoldStore.sync(props.concertId, {
        categoryQuantities: [{ categoryId, quantity: Math.max(1, Number(quantity) || 1) }]
      });
    } catch {
      await loadCategories();
    }
  }
);

watch(
  () => selectionHoldStore.expiredMessage,
  (message) => {
    if (message) selectedCategory.value = null;
  }
);

const close = () => emit('close');

const simpleSelectionKey = () => `selection-hold-category:${props.concertId}`;

const rememberSimpleSelection = () => {
  try {
    if (selectedCategory.value) {
      sessionStorage.setItem(simpleSelectionKey(), JSON.stringify({
        categoryId: selectedCategory.value.id,
        quantity: selectedQuantity.value
      }));
    } else {
      sessionStorage.removeItem(simpleSelectionKey());
    }
  } catch {
    // Хранилище браузера может быть недоступно.
  }
};

watch([selectedCategory, selectedQuantity], () => {
  if (props.open && selectedCategory.value) rememberSimpleSelection();
});

const restoreSimpleSelection = async () => {
  selectionHoldStore.useSession(props.sessionId);
  const restored = await selectionHoldStore.restore(props.concertId);
  if (!restored || restored.seatIds.length + restored.danceFloorSeatIds.length === 0) return;
  try {
    const saved = JSON.parse(sessionStorage.getItem(simpleSelectionKey()) || 'null') as { categoryId: number; quantity: number } | null;
    if (!saved) return;
    const category = categories.value.find((item) => item.id === saved.categoryId);
    if (!category) return;
    selectedQuantity.value = restored.seatIds.length + restored.danceFloorSeatIds.length || saved.quantity;
    selectedCategory.value = {
      ...category,
      availableCount: category.availableCount + selectedQuantity.value
    };
  } catch {
    // Сохранённый выбор повреждён.
  }
};

watch(
  () => [props.open, props.concertSlug],
  async () => {
    if (props.open && props.concertSlug) {
      restoringSimple.value = true;
      selectedCategory.value = null;
      selectedQuantity.value = 1;
      consentToProcessing.value = false;
      successMessage.value = null;
      successOrderNumber.value = null;
      error.value = null;
      await loadCategories();
      await restoreSimpleSelection();
      restoringSimple.value = false;
    }
  },
  { immediate: true }
);
</script>

<style scoped>
.modal-backdrop-custom {
  position: fixed;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  background: rgba(0, 0, 0, 0.6);
  backdrop-filter: blur(4px);
  z-index: 1050;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding: 20px;
  overflow-y: auto;
}

.simple-ticket-panel {
  background: white;
  border-radius: 16px;
  max-width: 700px;
  width: 100%;
  max-height: calc(100dvh - 40px);
  overflow-y: auto;
  box-shadow: 0 10px 40px rgba(0, 0, 0, 0.2);
  margin: auto 0;
}

.simple-success {
  padding: 8px 0 4px;
}

.category-card {
  transition: all 0.2s ease;
  cursor: pointer;
}

.category-card:hover {
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.12);
  transform: translateY(-2px);
}

.cursor-pointer {
  cursor: pointer;
}

.quantity-input-large {
  width: 120px;
  font-size: 1.5rem;
  font-weight: 600;
}

.quantity-controls-large .btn {
  width: 50px;
  height: 50px;
}

.availability-badge {
  font-size: 0.85rem;
  color: #155724;
}

.selected-category-info {
  background: #f8f9fa;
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

/* Mobile responsive */
@media (max-width: 576px) {
  .modal-backdrop-custom {
    padding: 10px;
  }
  
  .simple-ticket-panel {
    max-height: calc(100dvh - 20px);
    border-radius: 12px;
  }
  
  .quantity-input-large {
    width: 80px;
    font-size: 1.2rem;
  }
  
  .quantity-controls-large .btn {
    width: 44px;
    height: 44px;
  }
}
</style>
