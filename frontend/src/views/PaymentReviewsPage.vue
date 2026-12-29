<template>
  <section class="reviews">
    <header class="reviews__header">
      <div>
        <h1>Проверка оплат</h1>
        <p>Чек — подсказка для поиска перевода. Подтверждайте заказ только после того, как входящая сумма видна в банке.</p>
      </div>
      <button type="button" class="reviews-btn reviews-btn--ghost" :disabled="loading" @click="load">
        <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
        Обновить
      </button>
    </header>

    <div class="reviews-tabs" role="tablist" aria-label="Очередь проверки">
      <button
        v-for="option in filters"
        :key="option.value"
        type="button"
        class="reviews-tabs__item"
        :class="{ 'is-active': filter === option.value }"
        @click="filter = option.value"
      >
        {{ option.label }}
        <span>{{ counts[option.value] }}</span>
      </button>
    </div>

    <p v-if="error" class="reviews-alert">{{ error }}</p>
    <p v-if="notice" class="reviews-alert reviews-alert--ok">{{ notice }}</p>

    <div v-if="loading && !items.length" class="reviews-empty">Загружаем очередь…</div>
    <div v-else-if="!visible.length" class="reviews-empty">
      <h2>{{ items.length ? 'В этой группе пусто' : 'Заказов на проверке нет' }}</h2>
      <p>Когда покупатель оставит бронь, заказ появится здесь. Если он загрузит чек, заказ поднимется в начало очереди.</p>
    </div>

    <div v-else class="reviews-list">
      <article v-for="item in visible" :key="item.reservationId" class="reviews-card">
        <div class="reviews-card__main">
          <p class="reviews-card__kicker">{{ item.orderNumber }}</p>
          <h2>{{ item.concertTitle }}</h2>
          <p>{{ item.buyerName || 'Покупатель не указан' }}</p>
          <p class="reviews-card__meta">
            {{ money(item.amountCents) }}
            <template v-if="item.receiptSubmitted"> · чек загружен</template>
            <template v-else> · чек ещё не загружен</template>
            <template v-if="item.bankMatched"> · перевод найден</template>
          </p>
          <p v-if="item.receiptCheckNote" class="reviews-card__check" :class="`reviews-card__check--${receiptCheckTone(item.receiptCheckStatus, item.receiptAmountMatches)}`">
            {{ receiptCheckTitle(item.receiptCheckStatus) || 'Проверка чека' }}: {{ item.receiptCheckNote }}
          </p>
        </div>
        <div class="reviews-card__actions">
          <RouterLink
            class="reviews-btn reviews-btn--ghost"
            :to="{ path: '/admin/orders', query: { order: item.reservationId, q: item.orderNumber } }"
          >
            Открыть заказ
          </RouterLink>
          <button
            v-if="!item.bankMatched"
            type="button"
            class="reviews-btn reviews-btn--primary"
            :disabled="matchingId === item.reservationId"
            @click="markFound(item)"
          >
            {{ matchingId === item.reservationId ? 'Сохраняем…' : 'Перевод найден в банке' }}
          </button>
          <span v-else class="reviews-card__ready">Можно подтверждать заказ</span>
        </div>
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { RouterLink } from 'vue-router';
import { fetchPaymentReviews, markBankMatched } from '../services/api';
import type { PaymentReview } from '../types';
import { money, receiptCheckTitle, receiptCheckTone } from '../utils/payment';

type Filter = 'receipt' | 'waiting' | 'matched' | 'all';

const items = ref<PaymentReview[]>([]);
const loading = ref(false);
const error = ref('');
const notice = ref('');
const matchingId = ref('');
const filter = ref<Filter>('all');

const filters: Array<{ value: Filter; label: string }> = [
  { value: 'receipt', label: 'Чек на проверке' },
  { value: 'waiting', label: 'Ждут перевод' },
  { value: 'matched', label: 'Можно подтвердить' },
  { value: 'all', label: 'Все ожидающие' }
];

const counts = computed(() => ({
  receipt: items.value.filter((item) => item.receiptSubmitted && !item.bankMatched).length,
  waiting: items.value.filter((item) => !item.receiptSubmitted && !item.bankMatched).length,
  matched: items.value.filter((item) => item.bankMatched).length,
  all: items.value.length
}));

const visible = computed(() => {
  if (filter.value === 'receipt') return items.value.filter((item) => item.receiptSubmitted && !item.bankMatched);
  if (filter.value === 'waiting') return items.value.filter((item) => !item.receiptSubmitted && !item.bankMatched);
  if (filter.value === 'matched') return items.value.filter((item) => item.bankMatched);
  return items.value;
});

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    items.value = await fetchPaymentReviews();
    window.dispatchEvent(new Event('payment-reviews-changed'));
  } catch {
    items.value = [];
    error.value = 'Не удалось загрузить очередь проверки.';
  } finally {
    loading.value = false;
  }
};

const markFound = async (item: PaymentReview) => {
  matchingId.value = item.reservationId;
  error.value = '';
  notice.value = '';
  try {
    await markBankMatched(item.reservationId);
    notice.value = `По заказу ${item.orderNumber} перевод отмечен. Теперь заказ можно подтвердить.`;
    await load();
  } catch (err: unknown) {
    const message = (err as { response?: { data?: { message?: string } } }).response?.data?.message;
    error.value = message || 'Не удалось отметить сверку.';
  } finally {
    matchingId.value = '';
  }
};

onMounted(() => {
  void load();
});
</script>

<style scoped>
.reviews { padding: 28px 32px 48px; color: #141414; }
.reviews__header { display: flex; justify-content: space-between; gap: 16px; align-items: flex-start; margin-bottom: 20px; }
.reviews__header h1 { margin: 0 0 8px; font-size: 1.7rem; }
.reviews__header p { margin: 0; color: #5d615a; max-width: 640px; }
.reviews-tabs { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 18px; }
.reviews-tabs__item {
  border: 0;
  border-radius: 999px;
  padding: 8px 14px;
  background: #f3f4ee;
  font-weight: 700;
}
.reviews-tabs__item span { margin-left: 6px; color: #6d716a; }
.reviews-tabs__item.is-active { background: #141414; color: #fff; }
.reviews-tabs__item.is-active span { color: #dbff06; }
.reviews-alert { padding: 12px 14px; border-radius: 12px; background: #fde7e5; color: #a3261d; }
.reviews-alert--ok { background: #e3f6e9; color: #1d6b3c; }
.reviews-empty { padding: 36px 20px; border-radius: 18px; background: #f7f7f2; }
.reviews-empty h2 { margin: 0 0 8px; }
.reviews-empty p { margin: 0; color: #5d615a; }
.reviews-list { display: grid; gap: 12px; }
.reviews-card {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding: 18px;
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}
.reviews-card__kicker { margin: 0 0 4px; color: #6d716a; font-size: 0.8rem; font-weight: 700; letter-spacing: 0.04em; }
.reviews-card h2 { margin: 0 0 6px; font-size: 1.15rem; }
.reviews-card p { margin: 0; }
.reviews-card__meta { margin-top: 8px !important; color: #5d615a; }
.reviews-card__check { margin-top: 8px !important; font-size: 0.9rem; }
.reviews-card__check--ok { color: #1d6b3c; }
.reviews-card__check--warn { color: #8a5a00; }
.reviews-card__check--muted { color: #5d615a; }
.reviews-card__actions { display: flex; flex-direction: column; gap: 8px; min-width: 220px; }
.reviews-card__ready { color: #1d6b3c; font-weight: 700; }
.reviews-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 42px;
  padding: 0 14px;
  border: 0;
  border-radius: 12px;
  font-weight: 700;
  text-decoration: none;
  cursor: pointer;
}
.reviews-btn--primary { background: #141414; color: #fff; }
.reviews-btn--ghost { background: #f3f4ee; color: #141414; }
.reviews-btn:disabled { opacity: 0.6; cursor: not-allowed; }
.is-spinning { animation: reviews-spin 0.8s linear infinite; }
@keyframes reviews-spin { to { transform: rotate(360deg); } }
@media (max-width: 767px) {
  .reviews { padding: 18px 14px 36px; }
  .reviews__header, .reviews-card { flex-direction: column; }
  .reviews-card__actions { min-width: 0; }
}
</style>
