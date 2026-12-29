<template>
  <section class="card-page">
    <header class="card-page__header">
      <div>
        <h1>Способы оплаты</h1>
        <p v-if="hasAccess">Покупатель увидит эти способы на странице своего заказа. Изменения применяются к новым заказам.</p>
      </div>
    </header>

    <p v-if="error" class="card-page__alert card-page__alert--error">{{ error }}</p>
    <p v-if="success" class="card-page__alert card-page__alert--success">{{ success }}</p>

    <p v-if="loading" class="card-page__hint">Загружаем способы оплаты…</p>
    <p v-else-if="loaded && !hasAccess" class="card-page__empty">
      Способы оплаты пока не подключены. Чтобы принимать оплату через tips.tips или по номеру карты, обратитесь к администратору.
    </p>

    <form v-else-if="hasAccess" class="card-page__form" @submit.prevent="save">
      <fieldset v-if="tipsEnabled" class="card-page__group">
        <legend>Оплата через tips.tips</legend>
        <label>
          Ссылка на страницу оплаты
          <input
            v-model="form.tipsLink"
            maxlength="500"
            inputmode="url"
            autocomplete="off"
            placeholder="https://tips.tips/…"
          />
        </label>
        <p class="card-page__hint">
          Скопируйте ссылку из личного кабинета tips.tips. Этот способ покупатель увидит первым.
          <template v-if="cardEnabled">Если оставить поле пустым, оплата будет только по номеру карты.</template>
        </p>
      </fieldset>

      <fieldset v-if="cardEnabled" class="card-page__group">
        <legend>Перевод по номеру карты</legend>
        <label>
          ФИО получателя, как в банке
          <input v-model="form.holder" maxlength="255" autocomplete="name" />
        </label>
        <label>
          Банк
          <input v-model="form.bank" maxlength="128" placeholder="Например, Сбербанк" />
        </label>
        <label>
          Номер карты
          <input
            :value="form.number"
            maxlength="23"
            inputmode="numeric"
            autocomplete="off"
            placeholder="0000 0000 0000 0000"
            @input="onNumberInput"
          />
        </label>
        <p class="card-page__hint">Чтобы убрать карту с оплаты, очистите эти поля и сохраните.</p>
      </fieldset>

      <button class="card-page__btn" :disabled="saving">{{ saving ? 'Сохраняем…' : 'Сохранить' }}</button>
    </form>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { fetchPayoutCard, updatePayoutCard } from '../services/api';
import type { PayoutCard } from '../types';
import { formatCardNumber } from '../utils/cardNumber';

const form = reactive({
  holder: '',
  bank: '',
  number: '',
  tipsLink: ''
});
const cardEnabled = ref(false);
const tipsEnabled = ref(false);
const hasAccess = computed(() => cardEnabled.value || tipsEnabled.value);
const loading = ref(true);
const loaded = ref(false);
const saving = ref(false);
const error = ref('');
const success = ref('');

const messageOf = (err: unknown) => {
  const data = (err as { response?: { data?: { message?: string; error?: string } } })?.response?.data;
  return data?.message || data?.error || 'Не удалось сохранить способы оплаты';
};

const fill = (settings: PayoutCard) => {
  cardEnabled.value = !!settings.cardEnabled;
  tipsEnabled.value = !!settings.tipsLinkEnabled;
  form.holder = settings.holder || '';
  form.bank = settings.bank || '';
  form.number = formatCardNumber(settings.number);
  form.tipsLink = settings.tipsLink || '';
};

const onNumberInput = (event: Event) => {
  const input = event.target as HTMLInputElement;
  form.number = formatCardNumber(input.value);
};

const load = async () => {
  error.value = '';
  try {
    fill(await fetchPayoutCard());
    loaded.value = true;
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
};

const savedMessage = (settings: PayoutCard) => {
  if (settings.tipsLink && settings.configured) {
    return 'Сохранено. Покупатель увидит оплату через tips.tips и сможет выбрать перевод на карту.';
  }
  if (settings.tipsLink) return 'Сохранено. Покупатель сможет оплатить через tips.tips.';
  if (settings.configured) return 'Сохранено. Покупатель сможет перевести оплату на карту.';
  return 'Сохранено. Пока способы оплаты не указаны, покупатель ждёт менеджера.';
};

const save = async () => {
  saving.value = true;
  error.value = '';
  success.value = '';
  try {
    const settings = await updatePayoutCard({
      ...(cardEnabled.value ? {
        holder: form.holder.trim(),
        bank: form.bank.trim(),
        number: form.number.trim()
      } : {}),
      ...(tipsEnabled.value ? { tipsLink: form.tipsLink.trim() } : {})
    });
    fill(settings);
    success.value = savedMessage(settings);
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    saving.value = false;
  }
};

onMounted(() => {
  void load();
});
</script>

<style scoped>
.card-page { display: grid; gap: 16px; padding: 28px 32px 48px; }
@media (max-width: 767px) { .card-page { padding: 18px 14px 36px; } }
.card-page__header h1 { margin: 0 0 8px; font-size: 1.6rem; }
.card-page__header p { margin: 0; color: #5d615a; max-width: 640px; }
.card-page__form {
  display: grid;
  gap: 16px;
  max-width: 520px;
}
.card-page__group {
  display: grid;
  gap: 12px;
  min-width: 0;
  margin: 0;
  padding: 20px 22px;
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}
.card-page__group legend {
  float: left;
  width: 100%;
  margin: 0;
  padding: 0;
  font-size: 1.05rem;
  font-weight: 700;
}
.card-page__form label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 0.84rem;
  font-weight: 600;
}
.card-page__form input {
  min-height: 42px;
  padding: 8px 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  font-weight: 400;
}
.card-page__hint { margin: 0; color: #6d716a; font-size: 0.86rem; }
.card-page__empty {
  max-width: 520px;
  margin: 0;
  padding: 18px 20px;
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
  color: #5d615a;
}
.card-page__btn {
  min-height: 42px;
  border: 0;
  border-radius: 12px;
  background: #141414;
  color: #fff;
  font-weight: 700;
  cursor: pointer;
}
.card-page__btn:disabled { opacity: 0.5; cursor: not-allowed; }
.card-page__alert { margin: 0; padding: 12px 14px; border-radius: 12px; }
.card-page__alert--error { background: #fde7e5; color: #9f231b; }
.card-page__alert--success { background: #e3f6e9; color: #1d6b3c; }
</style>
