<template>
  <section class="pay">
    <header class="pay__brand">
      <RouterLink v-if="route.query.embed !== '1'" to="/" class="pay__logo">AppTickets</RouterLink>
      <span v-else class="pay__logo">AppTickets</span>
    </header>
    <article class="pay-card">
      <p class="pay-card__kicker">Оплата заказа</p>
      <h1>{{ payment?.concertTitle || 'Заказ' }}</h1>
      <p v-if="loading" class="pay-card__text">Загружаем сведения об оплате…</p>
      <template v-else>
        <p class="pay-card__text">{{ statusMessage }}</p>

        <button
          v-if="receiptNeedsReplace"
          type="button"
          class="pay-check pay-check--error"
          @click="openReceiptError"
        >
          <p class="pay-check__title">{{ receiptErrorTitle }}</p>
          <p>{{ receiptErrorText }}</p>
          <p class="pay-check__hint">Нажмите, чтобы добавить новый чек перевода.</p>
        </button>

        <div v-else-if="receiptSubmitted && payment?.receiptCheckNote" class="pay-check" :class="`pay-check--${receiptCheckClass}`">
          <p class="pay-check__title">{{ receiptCheckHeading }}</p>
          <p>{{ payment.receiptCheckNote }}</p>
          <p class="pay-check__hint">Сумма на чеке совпала с заказом. Оплату подтверждает организатор после поступления перевода.</p>
        </div>

        <div v-if="payment" class="pay-summary">
          <div>
            <span>К оплате</span>
            <strong>{{ money(payment.amountCents) }}</strong>
          </div>
          <div>
            <span>Номер заказа</span>
            <strong class="pay-card__order">{{ orderNumber }}</strong>
          </div>
          <div>
            <span>Статус</span>
            <strong>
              <span class="pay-status" :class="statusClass">{{ statusLabel }}</span>
            </strong>
          </div>
        </div>

        <ol v-if="waitingForCardPayment || receiptSubmitted || receiptNeedsReplace" class="pay-progress">
          <li :class="{ 'is-done': receiptSubmitted && !receiptNeedsReplace, 'is-current': !receiptSubmitted && !receiptNeedsReplace }">Переведите сумму</li>
          <li :class="{ 'is-done': receiptSubmitted && !receiptNeedsReplace, 'is-current': receiptNeedsReplace || (!receiptSubmitted && waitingForCardPayment), 'is-error': receiptNeedsReplace }">Загрузите чек</li>
          <li :class="{ 'is-current': receiptSubmitted && !receiptNeedsReplace }">Получите билеты на почту</li>
        </ol>

        <button
          v-if="receiptSubmitted && !receiptNeedsReplace"
          type="button"
          class="pay-success pay-success--button"
          @click="receiptSuccessOpen = true"
        >
          <span class="pay-success__title">Чек успешно отправлен</span>
          <span>Ждите ответ на почту. После проверки оплаты билеты и вся информация по заказу придут на вашу почту.</span>
          <span v-if="receiptUploadedLabel" class="pay-success__meta">Чек получен {{ receiptUploadedLabel }}</span>
        </button>

        <div v-if="waitingForCardPayment" class="pay-wait">
          <section class="pay-block">
            <h2>{{ payMethod === 'tips' ? '1. Оплатите заказ через tips.tips' : '1. Переведите деньги на карту' }}</h2>
            <div v-if="hasTips && hasCard" class="pay-methods" role="group" aria-label="Способ оплаты">
              <button
                type="button"
                :class="{ 'is-active': payMethod === 'tips' }"
                :aria-pressed="payMethod === 'tips'"
                @click="chosenMethod = 'tips'"
              >
                <i class="bi bi-lightning-charge" aria-hidden="true"></i>
                tips.tips
              </button>
              <button
                type="button"
                :class="{ 'is-active': payMethod === 'card' }"
                :aria-pressed="payMethod === 'card'"
                @click="chosenMethod = 'card'"
              >
                <i class="bi bi-credit-card" aria-hidden="true"></i>
                На карту
              </button>
            </div>
            <p v-if="payMethod === 'tips'">Откройте страницу оплаты, укажите сумму заказа и оплатите картой или через СБП.</p>
            <p v-else>Откройте приложение банка и сверьте получателя. Переведите ровно указанную сумму.</p>
            <dl class="pay-details">
              <div v-if="payMethod === 'card'">
                <dt>Получатель</dt>
                <dd>{{ payment?.payoutCardHolder }}</dd>
              </div>
              <div v-if="payMethod === 'card' && payment?.payoutCardBank">
                <dt>Банк</dt>
                <dd>{{ payment.payoutCardBank }}</dd>
              </div>
              <div v-if="payMethod === 'card'">
                <dt>Карта</dt>
                <dd class="pay-card__order">{{ payment?.payoutCardNumber }}</dd>
                <button
                  type="button"
                  class="pay-copy"
                  :aria-label="copiedCard ? 'Номер карты скопирован' : 'Скопировать номер карты'"
                  :title="copiedCard ? 'Скопировано' : 'Скопировать номер карты'"
                  @click="copyCard"
                >
                  <i class="bi" :class="copiedCard ? 'bi-check-lg' : 'bi-copy'" aria-hidden="true"></i>
                </button>
              </div>
              <div>
                <dt>Сумма</dt>
                <dd>{{ payment ? money(payment.amountCents) : '' }}</dd>
                <button
                  type="button"
                  class="pay-copy"
                  :aria-label="copiedAmount ? 'Сумма скопирована' : 'Скопировать сумму'"
                  :title="copiedAmount ? 'Скопировано' : 'Скопировать сумму'"
                  @click="copyAmount"
                >
                  <i class="bi" :class="copiedAmount ? 'bi-check-lg' : 'bi-copy'" aria-hidden="true"></i>
                </button>
              </div>
              <div>
                <dt>Комментарий</dt>
                <dd class="pay-card__order">{{ orderNumber }}</dd>
                <button
                  type="button"
                  class="pay-copy"
                  :aria-label="copied ? 'Номер заказа скопирован' : 'Скопировать номер заказа'"
                  :title="copied ? 'Скопировано' : 'Скопировать номер заказа'"
                  @click="copyOrder"
                >
                  <i class="bi" :class="copied ? 'bi-check-lg' : 'bi-copy'" aria-hidden="true"></i>
                </button>
              </div>
            </dl>
            <template v-if="payMethod === 'tips'">
              <a class="pay-btn" :href="payment?.tipsLink || undefined" target="_blank" rel="noopener noreferrer">
                Перейти к оплате tips.tips
                <i class="bi bi-box-arrow-up-right" aria-hidden="true"></i>
              </a>
              <div class="pay-qr">
                <img :src="`/api/reservations/${orderId}/payment/tips-qr`" width="140" height="140" alt="QR-код для оплаты через tips.tips" />
                <span>Или отсканируйте QR-код камерой телефона.</span>
              </div>
              <p class="pay-card__hint">Укажите номер заказа в комментарии. После оплаты вернитесь сюда и загрузите чек или скриншот.</p>
            </template>
            <p v-else class="pay-card__hint">Если банк просит комментарий, укажите номер заказа.</p>
          </section>
        </div>

        <div v-else-if="waitingForManager" class="pay-wait">
          <section class="pay-block">
            <h2>Что делать дальше</h2>
            <ol class="pay-steps">
              <li>Сохраните номер заказа {{ orderNumber }}.</li>
              <li>Дождитесь ответа менеджера: он напишет или позвонит по контактам из заявки.</li>
              <li>Оплатите заказ так, как скажет менеджер.</li>
              <li>После подтверждения билеты придут на почту.</li>
            </ol>
            <button type="button" class="pay-btn" @click="copyOrder">
              {{ copied ? 'Номер скопирован' : 'Скопировать номер заказа' }}
            </button>
          </section>
        </div>

        <section v-if="canUploadReceipt" class="pay-receipt" :class="{ 'pay-receipt--done': receiptSubmitted && !receiptNeedsReplace, 'pay-receipt--error': receiptNeedsReplace }">
          <h2>{{ receiptNeedsReplace ? 'Добавьте новый чек перевода' : (receiptSubmitted && !receiptNeedsReplace ? 'Чек уже у организатора' : (waitingForCardPayment ? '2. Загрузите чек перевода' : 'Загрузите чек перевода')) }}</h2>
          <p v-if="receiptNeedsReplace" class="pay-receipt__status">
            Чек принимается только если файл похож на чек перевода и сумма совпадает с заказом.
          </p>
          <p v-else-if="receiptSubmitted && !receiptNeedsReplace" class="pay-receipt__status">
            Если отправили не тот файл, его можно заменить, пока заказ ждёт проверку.
          </p>
          <p v-else class="pay-receipt__status">
            Выберите чек, затем нажмите «Отправить чек». Подойдут JPEG, PNG, WEBP или PDF до 8 МБ.
          </p>
          <p v-if="pendingReceiptName" class="pay-receipt__status">Выбран файл: {{ pendingReceiptName }}</p>
          <label class="pay-receipt__pick">
            <input
              ref="receiptInput"
              type="file"
              accept="image/jpeg,image/png,image/webp,application/pdf"
              :disabled="uploadingReceipt"
              @change="onReceiptPicked"
            />
            <span>{{ receiptNeedsReplace || receiptSubmitted ? 'Выбрать новый чек' : 'Выбрать файл чека' }}</span>
          </label>
          <button
            type="button"
            class="pay-btn"
            :disabled="!pendingReceiptFile || uploadingReceipt"
            @click="sendReceipt"
          >
            {{ uploadingReceipt ? 'Проверяем и отправляем чек…' : 'Отправить чек' }}
          </button>
        </section>

        <section v-if="receiptSubmitted && !receiptNeedsReplace" class="pay-next">
          <h2>3. Дождитесь письма</h2>
          <p>Ждите ответ на почту. Эту страницу можно закрыть: статус обновится сам.</p>
        </section>

        <button
          v-if="payment && payment.paymentStatus === 'AWAITING' && payment.onlineAvailable"
          type="button"
          class="pay-btn"
          :disabled="paying"
          @click="pay"
        >
          Оплатить онлайн
        </button>

        <p v-if="payment?.paymentStatus === 'AWAITING' && holdUntilLabel" class="pay-card__hint">
          Места держатся до {{ holdUntilLabel }}.
        </p>
        <p v-else-if="payment?.paymentStatus === 'AWAITING'" class="pay-card__hint">
          Места держатся до окончания брони.
        </p>

        <a class="pay-help" :href="telegramUrl" target="_blank" rel="noopener noreferrer">
          Нужна помощь? Напишите в Telegram @apptickit
        </a>

        <p v-if="notice" class="pay-card__notice">{{ notice }}</p>
        <p v-if="error" class="pay-card__error">{{ error }}</p>
      </template>
    </article>

    <Teleport to="body">
      <div
        v-if="receiptErrorOpen"
        class="pay-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="pay-receipt-error-title"
        @click.self="closeReceiptError"
      >
        <div class="pay-modal__panel">
          <p class="pay-modal__kicker">Ошибка проверки</p>
          <h2 id="pay-receipt-error-title">{{ receiptErrorTitle }}</h2>
          <p>{{ receiptErrorText }} Можно приложить скриншот перевода из банка.</p>
          <button type="button" class="pay-btn" :disabled="uploadingReceipt" @click="pickNewReceipt">
            {{ uploadingReceipt ? 'Отправляем и проверяем чек…' : 'Добавить новый чек' }}
          </button>
          <button type="button" class="pay-modal__close" @click="closeReceiptError">Закрыть</button>
        </div>
      </div>
      <div
        v-if="receiptSuccessOpen"
        class="pay-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="pay-receipt-success-title"
      >
        <div class="pay-modal__panel pay-modal__panel--success">
          <p class="pay-modal__kicker pay-modal__kicker--success">Оплата</p>
          <h2 id="pay-receipt-success-title">Чек успешно отправлен</h2>
          <p>Ждите ответ на почту. После проверки оплаты билеты и вся информация по заказу придут на вашу почту.</p>
          <p v-if="receiptUploadedLabel" class="pay-success__meta">Чек получен {{ receiptUploadedLabel }}</p>
          <button ref="receiptSuccessOk" type="button" class="pay-btn" @click="goToConcert">OK</button>
        </div>
      </div>
    </Teleport>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import { fetchPublicPayment, startPublicPayment, uploadPaymentReceipt } from '../services/api';
import type { PaymentInfo } from '../types';
import { cardDigits } from '../utils/cardNumber';
import { publicOrderNumber } from '../utils/orderNumber';
import { money, paymentStatusLabel, receiptCheckTitle, receiptCheckTone } from '../utils/payment';

const route = useRoute();
const router = useRouter();
const orderId = String(route.params.id || '');
const loading = ref(true);
const paying = ref(false);
const uploadingReceipt = ref(false);
const payment = ref<PaymentInfo | null>(null);
const receiptInput = ref<HTMLInputElement | null>(null);
const pendingReceiptFile = ref<File | null>(null);
const pendingReceiptName = computed(() => pendingReceiptFile.value?.name || '');
const receiptUploadError = ref('');
const error = ref('');
const notice = ref('');
const copied = ref(false);
const copiedCard = ref(false);
const copiedAmount = ref(false);
const telegramUrl = 'https://t.me/apptickit';
let pollTimer: number | null = null;
let copiedTimer: number | null = null;
let copiedCardTimer: number | null = null;
let copiedAmountTimer: number | null = null;

const receiptNeedsReplace = computed(() => {
  if (receiptUploadError.value) return true;
  const status = payment.value?.receiptCheckStatus;
  return status === 'NOT_RECEIPT'
    || status === 'UNREADABLE'
    || status === 'PARTIAL'
    || status === 'UNAVAILABLE'
    || payment.value?.receiptAmountMatches === false;
});

const hasCard = computed(() => !!payment.value?.cardPaymentAvailable && !!payment.value.payoutCardNumber);
const hasTips = computed(() => !!payment.value?.tipsLink);
const chosenMethod = ref<'tips' | 'card'>('tips');
const payMethod = computed<'tips' | 'card'>(() => {
  if (!hasTips.value) return 'card';
  if (!hasCard.value) return 'tips';
  return chosenMethod.value;
});

const waitingForCardPayment = computed(() =>
  !!payment.value
  && payment.value.paymentStatus === 'AWAITING'
  && !payment.value.onlineAvailable
  && (hasCard.value || hasTips.value)
  && (!payment.value.receiptSubmitted || receiptNeedsReplace.value)
);

const waitingForManager = computed(() =>
  !!payment.value
  && payment.value.paymentStatus === 'AWAITING'
  && !payment.value.onlineAvailable
  && !hasCard.value
  && !hasTips.value
);

const canUploadReceipt = computed(() =>
  !!payment.value
  && payment.value.paymentStatus === 'AWAITING'
  && !payment.value.onlineAvailable
  && (hasCard.value || hasTips.value)
  && payment.value.receiptUploadAvailable !== false
);

const receiptSubmitted = computed(() =>
  !!payment.value
  && payment.value.paymentStatus === 'AWAITING'
  && !!payment.value.receiptSubmitted
);

const orderNumber = computed(() => payment.value?.orderNumber || publicOrderNumber(orderId));

const formatDateTime = (value?: string | null) => {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  return date.toLocaleString('ru-RU');
};

const receiptUploadedLabel = computed(() => formatDateTime(payment.value?.receiptUploadedAt));
const holdUntilLabel = computed(() => formatDateTime(payment.value?.expiresAt));
const receiptCheckHeading = computed(() => receiptCheckTitle(payment.value?.receiptCheckStatus) || 'Проверка чека');
const receiptCheckClass = computed(() => receiptCheckTone(payment.value?.receiptCheckStatus, payment.value?.receiptAmountMatches));
const receiptSuccessOpen = ref(false);
const receiptSuccessOk = ref<HTMLButtonElement | null>(null);
const receiptErrorOpen = ref(false);
const receiptErrorShownFor = ref('');
const receiptErrorTitle = computed(() => {
  if (receiptUploadError.value.includes('сумма')) return 'Ошибка: сумма на чеке не совпадает';
  if (payment.value?.receiptAmountMatches === false) return 'Ошибка: сумма на чеке не совпадает';
  if (receiptUploadError.value.includes('прочитать') || payment.value?.receiptCheckStatus === 'UNREADABLE') {
    return 'Ошибка: чек не удалось прочитать';
  }
  return 'Ошибка: файл не похож на чек';
});
const receiptErrorText = computed(() => {
  const raw = receiptUploadError.value || payment.value?.receiptCheckNote || '';
  if (!raw || /сохранён|вручную/i.test(raw)) {
    if (payment.value?.receiptAmountMatches === false || /сумма/i.test(raw)) {
      return 'Сумма на чеке не совпадает с суммой заказа. Добавьте новый чек.';
    }
    return 'Файл не похож на чек перевода. Добавьте новый чек.';
  }
  return raw;
});

const statusLabel = computed(() => {
  if (!payment.value) return '';
  if (receiptNeedsReplace.value) return 'Нужен новый чек';
  if (receiptSubmitted.value) return 'Чек на проверке';
  return paymentStatusLabel(payment.value.paymentStatus);
});

const statusClass = computed(() => {
  if (receiptNeedsReplace.value) return 'pay-status--cancelled';
  if (receiptSubmitted.value) return 'pay-status--review';
  return `pay-status--${(payment.value?.paymentStatus || 'AWAITING').toLowerCase()}`;
});

const statusMessage = computed(() => {
  if (!payment.value) {
    return 'Онлайн-оплата на сайте пока проходит через менеджера.';
  }
  if (payment.value.paymentStatus === 'PAID') {
    return 'Оплата получена. Билеты отправлены на почту.';
  }
  if (receiptNeedsReplace.value) {
    return 'Нужен новый чек перевода. Добавьте файл ещё раз.';
  }
  if (receiptSubmitted.value) {
    return 'Чек отправлен. Ждите ответ на почту.';
  }
  if (payment.value.paymentStatus === 'AWAITING' && !payment.value.onlineAvailable && hasTips.value) {
    return 'Оплатите заказ, затем загрузите чек на этой странице.';
  }
  if (payment.value.paymentStatus === 'AWAITING' && !payment.value.onlineAvailable && payment.value.cardPaymentAvailable) {
    return 'Сделайте перевод, затем загрузите чек на этой странице.';
  }
  if (payment.value.paymentStatus === 'AWAITING' && !payment.value.onlineAvailable) {
    return 'Заявка принята. Дождитесь ответа менеджера: оплату сейчас подтверждают вручную.';
  }
  return payment.value.message;
});

const stopPolling = () => {
  if (pollTimer != null) {
    window.clearInterval(pollTimer);
    pollTimer = null;
  }
};

const startPolling = () => {
  stopPolling();
  pollTimer = window.setInterval(() => {
    void refresh(false);
  }, 8000);
};

const refresh = async (showLoader: boolean) => {
  if (showLoader) loading.value = true;
  error.value = '';
  try {
    payment.value = await fetchPublicPayment(orderId);
    maybeShowReceiptError();
    if (showLoader) await openReceiptSuccess();
    if (payment.value.paymentStatus === 'AWAITING') startPolling();
    else stopPolling();
  } catch (err: unknown) {
    if (showLoader) payment.value = null;
    const status = (err as { response?: { status?: number } }).response?.status;
    error.value = status === 404
      ? 'Заказ не найден.'
      : 'Сведения об оплате сейчас недоступны. Заказ остаётся у менеджера на подтверждении.';
    stopPolling();
  } finally {
    loading.value = false;
  }
};

const pay = async () => {
  paying.value = true;
  notice.value = '';
  error.value = '';
  try {
    payment.value = await startPublicPayment(orderId);
    notice.value = payment.value.message;
  } catch {
    error.value = 'Не удалось получить сведения об оплате.';
  } finally {
    paying.value = false;
  }
};

const copyText = async (value: string, fallback: string) => {
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value);
      return true;
    }
  } catch {
    // Fall through to the hidden field copy.
  }
  const field = document.createElement('textarea');
  field.value = value;
  field.setAttribute('readonly', '');
  field.style.position = 'fixed';
  field.style.left = '-9999px';
  document.body.appendChild(field);
  field.select();
  const ok = document.execCommand('copy');
  document.body.removeChild(field);
  if (!ok) notice.value = fallback;
  return ok;
};

const flashCopied = (flag: typeof copied, timer: 'order' | 'card' | 'amount') => {
  flag.value = true;
  const clear = () => {
    flag.value = false;
  };
  if (timer === 'order') {
    if (copiedTimer != null) window.clearTimeout(copiedTimer);
    copiedTimer = window.setTimeout(clear, 2000);
  } else if (timer === 'card') {
    if (copiedCardTimer != null) window.clearTimeout(copiedCardTimer);
    copiedCardTimer = window.setTimeout(clear, 2000);
  } else {
    if (copiedAmountTimer != null) window.clearTimeout(copiedAmountTimer);
    copiedAmountTimer = window.setTimeout(clear, 2000);
  }
};

const copyOrder = async () => {
  error.value = '';
  if (await copyText(orderNumber.value, 'Скопируйте номер заказа вручную: он указан выше.')) {
    flashCopied(copied, 'order');
  }
};

const copyCard = async () => {
  error.value = '';
  const number = cardDigits(payment.value?.payoutCardNumber);
  if (!number) return;
  if (await copyText(number, 'Скопируйте номер карты вручную: он указан выше.')) {
    flashCopied(copiedCard, 'card');
  }
};

const onReceiptPicked = (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file) return;
  if (file.size > 8 * 1024 * 1024) {
    pendingReceiptFile.value = null;
    error.value = 'Чек должен быть не больше 8 МБ.';
    return;
  }
  pendingReceiptFile.value = file;
  error.value = '';
  notice.value = '';
};

const sendReceipt = async () => {
  const file = pendingReceiptFile.value;
  if (!file || !orderId) return;
  uploadingReceipt.value = true;
  notice.value = '';
  error.value = '';
  try {
    payment.value = await uploadPaymentReceipt(orderId, file);
    pendingReceiptFile.value = null;
    if (
      !payment.value.receiptSubmitted
      || payment.value.receiptCheckStatus === 'NOT_RECEIPT'
      || payment.value.receiptCheckStatus === 'UNREADABLE'
      || payment.value.receiptCheckStatus === 'PARTIAL'
      || payment.value.receiptCheckStatus === 'UNAVAILABLE'
      || payment.value.receiptAmountMatches === false
    ) {
      receiptUploadError.value = payment.value.receiptCheckNote || 'Файл не похож на чек перевода. Добавьте новый чек.';
      error.value = '';
      receiptErrorShownFor.value = '';
      maybeShowReceiptError();
      return;
    }
    receiptUploadError.value = '';
    receiptErrorOpen.value = false;
    notice.value = '';
    await openReceiptSuccess();
  } catch (err: unknown) {
    const message = (err as { response?: { data?: { message?: string } } }).response?.data?.message;
    pendingReceiptFile.value = null;
    receiptUploadError.value = message || 'Файл не похож на чек перевода. Добавьте новый чек.';
    error.value = '';
    receiptErrorShownFor.value = '';
    maybeShowReceiptError();
  } finally {
    uploadingReceipt.value = false;
    if (receiptInput.value) receiptInput.value.value = '';
  }
};

const copyAmount = async () => {
  error.value = '';
  if (!payment.value) return;
  const rubles = String(Math.round(payment.value.amountCents / 100));
  if (await copyText(rubles, 'Скопируйте сумму вручную: она указана выше.')) {
    flashCopied(copiedAmount, 'amount');
  }
};

const receiptErrorKey = () =>
  `${receiptUploadError.value}|${payment.value?.receiptUploadedAt || ''}|${payment.value?.receiptCheckStatus || ''}|${payment.value?.receiptAmountMatches ?? ''}`;

const maybeShowReceiptError = () => {
  if (!receiptNeedsReplace.value) {
    receiptErrorOpen.value = false;
    return;
  }
  const key = receiptErrorKey();
  if (receiptErrorShownFor.value === key) return;
  receiptErrorShownFor.value = key;
  receiptErrorOpen.value = true;
};

const openReceiptError = () => {
  if (!receiptNeedsReplace.value) return;
  receiptErrorOpen.value = true;
};

const closeReceiptError = () => {
  receiptErrorOpen.value = false;
};

const pickNewReceipt = async () => {
  receiptErrorOpen.value = false;
  await nextTick();
  receiptInput.value?.click();
};

const openReceiptSuccess = async () => {
  if (!receiptSubmitted.value || receiptNeedsReplace.value) return;
  receiptSuccessOpen.value = true;
  await nextTick();
  receiptSuccessOk.value?.focus();
};

const goToConcert = async () => {
  const slug = payment.value?.concertSlug;
  const embed = route.query.embed === '1';
  if (!slug) {
    await router.push('/');
    return;
  }
  await router.push(embed ? `/widget/${slug}` : `/${slug}`);
};

const onReceiptErrorKey = (event: KeyboardEvent) => {
  if (event.key === 'Escape' && receiptErrorOpen.value) closeReceiptError();
};

onMounted(() => {
  window.addEventListener('keydown', onReceiptErrorKey);
  void refresh(true);
});

onUnmounted(() => {
  window.removeEventListener('keydown', onReceiptErrorKey);
  stopPolling();
  if (copiedTimer != null) window.clearTimeout(copiedTimer);
  if (copiedCardTimer != null) window.clearTimeout(copiedCardTimer);
  if (copiedAmountTimer != null) window.clearTimeout(copiedAmountTimer);
});
</script>

<style scoped>
.pay {
  min-height: 100vh;
  padding: 28px 16px 48px;
  background: #0b0b0b;
  color: #141414;
}
.pay__brand { max-width: 640px; margin: 0 auto 18px; }
.pay__logo {
  color: #dbff06;
  font-size: 1.2rem;
  font-weight: 800;
  text-decoration: none;
}
.pay-card {
  max-width: 640px;
  margin: 0 auto;
  padding: 24px;
  border-radius: 22px;
  background: #fff;
}
.pay-card__kicker { margin: 0 0 8px; color: #6d716a; font-size: 0.82rem; font-weight: 700; letter-spacing: 0.04em; text-transform: uppercase; }
.pay-card h1 { margin: 0 0 10px; font-size: 1.55rem; }
.pay-card h2 { margin: 0 0 8px; font-size: 1.05rem; }
.pay-card__text { margin: 0 0 16px; color: #4d514a; }
.pay-check { margin: 0 0 16px; }
.pay-summary {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 16px;
}
.pay-summary div {
  display: grid;
  gap: 4px;
  padding: 12px;
  border-radius: 14px;
  background: #f6f7f1;
}
.pay-summary span { color: #6d716a; font-size: 0.78rem; }
.pay-summary strong { font-size: 1.05rem; word-break: break-word; }
.pay-card__order { user-select: all; letter-spacing: 0.04em; }
.pay-status { display: inline-flex; padding: 4px 10px; border-radius: 999px; font-size: 0.8rem; }
.pay-status--awaiting { background: #fff4d6; color: #8a5a00; }
.pay-status--review { background: #e7f1ff; color: #0d4ea6; }
.pay-status--paid { background: #e3f6e9; color: #1d6b3c; }
.pay-status--refunded,
.pay-status--cancelled { background: #fde7e5; color: #a3261d; }
.pay-progress {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin: 0 0 16px;
  padding: 0;
  list-style: none;
  counter-reset: pay-step;
}
.pay-progress li {
  counter-increment: pay-step;
  padding: 10px 10px 10px 12px;
  border-radius: 12px;
  background: #f3f4ee;
  color: #5c6158;
  font-size: 0.82rem;
  font-weight: 700;
}
.pay-progress li::before {
  content: counter(pay-step);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  margin-right: 6px;
  border-radius: 999px;
  background: #d9ddd2;
  color: #141414;
  font-size: 0.75rem;
}
.pay-progress li.is-current { background: #141414; color: #fff; }
.pay-progress li.is-current::before { background: #dbff06; }
.pay-progress li.is-done { background: #e3f6e9; color: #1d6b3c; }
.pay-progress li.is-done::before { background: #1d6b3c; color: #fff; content: "✓"; }
.pay-success {
  margin-bottom: 16px;
  padding: 16px;
  border-radius: 16px;
  background: #e3f6e9;
  color: #1d4d32;
}
.pay-success__title { margin: 0 0 6px; font-size: 1.1rem; font-weight: 800; }
.pay-success span { display: block; }
.pay-success__meta { margin-top: 8px; color: #3d6b50; font-size: 0.86rem; }
.pay-success--button {
  display: grid;
  gap: 6px;
  width: 100%;
  border: 0;
  text-align: left;
  cursor: pointer;
}
.pay-check {
  padding: 16px;
  border-radius: 16px;
  background: #f6f7f1;
  color: #2b2f28;
}
.pay-check--ok { background: #eef8e8; }
.pay-check--warn { background: #fff4d6; }
.pay-check--error {
  display: grid;
  gap: 6px;
  width: 100%;
  border: 0;
  background: #fde7e5;
  color: #a3261d;
  text-align: left;
  cursor: pointer;
}
.pay-check--error .pay-check__hint { color: #a3261d; }
.pay-check__title { margin: 0 0 6px; font-weight: 800; }
.pay-check p { margin: 0; }
.pay-check__hint { margin-top: 8px !important; color: #5d615a; font-size: 0.86rem; }
.pay-progress li.is-error { background: #fde7e5; color: #a3261d; }
.pay-progress li.is-error::before { background: #a3261d; color: #fff; content: "!"; }
.pay-receipt--error { background: #fde7e5; }
.pay-wait { display: grid; gap: 14px; }
.pay-methods {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
  padding: 4px;
  border-radius: 14px;
  background: #fff;
}
.pay-methods button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 42px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: #2b2f28;
  font-weight: 700;
  cursor: pointer;
}
.pay-methods button.is-active { background: #141414; color: #fff; }
.pay-methods button.is-active .bi { color: #dbff06; }
.pay-qr {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 10px 12px;
  border-radius: 12px;
  background: #fff;
  color: #4d514a;
  font-size: 0.9rem;
}
.pay-qr img { flex: 0 0 auto; }
.pay-block,
.pay-next {
  display: grid;
  gap: 10px;
  padding: 16px;
  border-radius: 16px;
  background: #f6f7f1;
}
.pay-block p,
.pay-next p { margin: 0; color: #2b2f28; }
.pay-details { display: grid; gap: 10px; margin: 0; }
.pay-details div {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  grid-template-areas:
    "label label"
    "value value";
  gap: 4px 10px;
  padding: 10px 12px;
  border-radius: 12px;
  background: #fff;
}
.pay-details div:has(.pay-copy) {
  grid-template-areas:
    "label action"
    "value action";
}
.pay-details dt { grid-area: label; color: #6d716a; font-size: 0.8rem; }
.pay-details dd { grid-area: value; margin: 0; font-weight: 800; word-break: break-all; }
.pay-copy {
  grid-area: action;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  align-self: center;
  width: 40px;
  height: 40px;
  padding: 0;
  border: 0;
  border-radius: 10px;
  background: #141414;
  color: #fff;
  font-size: 1.05rem;
  cursor: pointer;
}
.pay-copy:hover { background: #dbff06; color: #000; }
.pay-steps {
  margin: 0;
  padding: 0 0 0 20px;
  color: #2b2f28;
}
.pay-steps li + li { margin-top: 8px; }
.pay-btn {
  display: inline-flex;
  gap: 8px;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 46px;
  border: 0;
  border-radius: 12px;
  background: #141414;
  color: #fff;
  font-weight: 700;
  text-decoration: none;
  cursor: pointer;
}
.pay-btn:hover:not(:disabled) { background: #dbff06; color: #000; }
a.pay-btn { padding: 8px 12px; text-align: center; }
.pay-btn:disabled { opacity: 0.5; cursor: not-allowed; }
.pay-receipt {
  display: grid;
  gap: 10px;
  margin-top: 16px;
  padding: 16px;
  border-radius: 16px;
  background: #fff8e8;
}
.pay-receipt--done { background: #f6f7f1; }
.pay-receipt__status { margin: 0; color: #2b2f28; font-size: 0.92rem; }
.pay-receipt__pick {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 46px;
  border-radius: 12px;
  background: #141414;
  color: #fff;
  font-weight: 700;
  cursor: pointer;
}
.pay-receipt__pick:hover { background: #dbff06; color: #000; }
.pay-receipt .pay-btn { margin-top: 4px; }
.pay-receipt__pick input {
  position: absolute;
  inset: 0;
  opacity: 0;
  cursor: pointer;
}
.pay-next { margin-top: 16px; background: #eef6ff; }
.pay-help {
  display: inline-block;
  margin-top: 14px;
  color: #1f8f4e;
  font-weight: 700;
}
.pay-card__hint { margin: 12px 0 0; color: #6d716a; font-size: 0.86rem; }
.pay-card__notice { margin: 12px 0 0; padding: 12px; border-radius: 12px; background: #f7fbd9; }
.pay-card__error { margin: 12px 0 0; color: #9f231b; }
.pay-modal {
  position: fixed;
  inset: 0;
  z-index: 1200;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  overflow: auto;
  background: rgba(11, 11, 11, 0.62);
}
.pay-modal__panel {
  width: min(440px, 100%);
  max-height: calc(100vh - 32px);
  overflow: auto;
  padding: 22px;
  border-radius: 20px;
  background: #fff;
  color: #141414;
  box-shadow: 0 18px 50px rgba(0, 0, 0, 0.28);
}
.pay-modal__kicker {
  margin: 0 0 8px;
  color: #a3261d;
  font-size: 0.78rem;
  font-weight: 800;
  letter-spacing: 0.04em;
  text-transform: uppercase;
}
.pay-modal__panel h2 { margin: 0 0 10px; font-size: 1.3rem; }
.pay-modal__panel p { margin: 0 0 10px; color: #2b2f28; }
.pay-modal__kicker--success { color: #1d6b3c; }
.pay-modal__panel--success .pay-success__meta { margin-bottom: 16px; }
.pay-modal__close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  min-height: 42px;
  margin-top: 8px;
  border: 0;
  border-radius: 12px;
  background: #f3f4ee;
  color: #141414;
  font-weight: 700;
  cursor: pointer;
}

@media (max-width: 640px) {
  .pay-summary,
  .pay-progress { grid-template-columns: 1fr; }
  .pay-card__order { word-break: keep-all; }
  .pay-qr { display: none; }
  .pay-modal { padding: 12px; }
  .pay-modal__panel { padding: 18px; }
}
</style>
