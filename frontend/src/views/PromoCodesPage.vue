<template>
  <section class="promo">
    <header class="promo__header">
      <div>
        <h1>Промокоды</h1>
        <p>Скидки для покупателей. Код можно ограничить категориями, сроком и числом использований.</p>
      </div>
      <div class="promo__actions">
        <button type="button" class="promo-btn promo-btn--ghost" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
        <button type="button" class="promo-btn promo-btn--primary" @click="openCreate">
          <i class="bi bi-plus-lg"></i>
          Создать промокод
        </button>
      </div>
    </header>

    <form v-if="formOpen" class="promo-form" @submit.prevent="save">
      <h2>{{ editing ? 'Промокод ' + editing.code : 'Новый промокод' }}</h2>
      <div class="promo-form__grid">
        <label>Код *<input v-model="form.code" required maxlength="64" placeholder="NEWYEAR" /></label>
        <label>Скидка, % *<input v-model.number="form.discountPercent" type="number" min="1" max="100" required /></label>
        <label>Действует с<input v-model="form.validFrom" type="datetime-local" /></label>
        <label>Действует до<input v-model="form.validTo" type="datetime-local" /></label>
        <label>Лимит использований<input v-model.number="form.usageLimit" type="number" min="1" placeholder="Без лимита" /></label>
        <label class="promo-check">
          <input v-model="form.active" type="checkbox" />
          Промокод активен
        </label>
      </div>
      <label class="promo-categories">
        Категории
        <select v-model="form.applicableCategoryIds" multiple size="5">
          <option v-for="category in categories" :key="category.id" :value="category.id">{{ category.name }}</option>
        </select>
        <small>Если ничего не выбрано, скидка действует на все категории.</small>
      </label>
      <div class="promo-form__actions">
        <button class="promo-btn promo-btn--primary" :disabled="saving">Сохранить</button>
        <button type="button" class="promo-btn promo-btn--ghost" @click="closeForm">Отмена</button>
      </div>
      <p v-if="formError" class="promo-alert promo-alert--error">{{ formError }}</p>
    </form>

    <p v-if="error" class="promo-alert promo-alert--error">{{ error }}</p>
    <div v-if="loading && promoCodes.length === 0" class="promo-empty">Загружаем промокоды…</div>
    <div v-else-if="!error && promoCodes.length === 0" class="promo-empty">
      <span class="promo-empty__icon"><i class="bi bi-tag"></i></span>
      <h2>Промокодов пока нет</h2>
      <p>Нажмите «Создать промокод», укажите код и размер скидки.</p>
    </div>
    <div v-else class="promo-list">
      <article v-for="item in promoCodes" :key="item.id" class="promo-card">
        <div class="promo-card__head">
          <div>
            <h2>{{ item.code }}</h2>
            <p>Скидка {{ item.discountPercent }}%</p>
          </div>
          <span class="promo-status" :class="item.active ? 'promo-status--on' : 'promo-status--off'">
            {{ item.active ? 'Активен' : 'Выключен' }}
          </span>
        </div>
        <dl>
          <div>
            <dt>Использовано</dt>
            <dd>{{ item.usedCount }}<template v-if="item.usageLimit"> из {{ item.usageLimit }}</template></dd>
          </div>
          <div>
            <dt>Срок</dt>
            <dd>{{ formatDate(item.validFrom) }}<template v-if="item.validTo"> — {{ formatDate(item.validTo) }}</template></dd>
          </div>
          <div>
            <dt>Категории</dt>
            <dd>{{ item.applicableCategoryIds?.length ? item.applicableCategoryIds.length : 'Все' }}</dd>
          </div>
        </dl>
        <div class="promo-card__actions">
          <button type="button" class="promo-btn promo-btn--ghost promo-btn--small" @click="openEdit(item)">Изменить</button>
          <button type="button" class="promo-btn promo-btn--danger promo-btn--small" @click="remove(item)">Удалить</button>
        </div>
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import {
  createPromoCode,
  deletePromoCode,
  fetchPromoCodes,
  fetchSeatCategories,
  updatePromoCode,
  type CreatePromoCodeRequest,
  type PromoCodeDto
} from '../services/api';
import type { SeatCategorySummary } from '../types';

const promoCodes = ref<PromoCodeDto[]>([]);
const categories = ref<SeatCategorySummary[]>([]);
const loading = ref(false);
const saving = ref(false);
const error = ref('');
const formError = ref('');
const formOpen = ref(false);
const editing = ref<PromoCodeDto | null>(null);

const form = reactive({
  code: '',
  discountPercent: 10,
  applicableCategoryIds: [] as number[],
  active: true,
  validFrom: '',
  validTo: '',
  usageLimit: null as number | null
});

const toLocalInput = (value?: string | null) => {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
};

const resetForm = () => {
  form.code = '';
  form.discountPercent = 10;
  form.applicableCategoryIds = [];
  form.active = true;
  form.validFrom = '';
  form.validTo = '';
  form.usageLimit = null;
  formError.value = '';
};

const openCreate = () => {
  editing.value = null;
  resetForm();
  formOpen.value = true;
};

const openEdit = (item: PromoCodeDto) => {
  editing.value = item;
  form.code = item.code;
  form.discountPercent = item.discountPercent;
  form.applicableCategoryIds = item.applicableCategoryIds ? [...item.applicableCategoryIds] : [];
  form.active = item.active;
  form.validFrom = toLocalInput(item.validFrom);
  form.validTo = toLocalInput(item.validTo);
  form.usageLimit = item.usageLimit;
  formError.value = '';
  formOpen.value = true;
};

const closeForm = () => {
  formOpen.value = false;
  editing.value = null;
  resetForm();
};

const payload = (): CreatePromoCodeRequest => ({
  code: form.code.trim().toUpperCase(),
  discountPercent: form.discountPercent,
  applicableCategoryIds: form.applicableCategoryIds.map(Number).filter((id) => Number.isFinite(id) && id > 0).length
    ? form.applicableCategoryIds.map(Number).filter((id) => Number.isFinite(id) && id > 0)
    : null,
  active: form.active,
  validFrom: form.validFrom ? new Date(form.validFrom).toISOString() : null,
  validTo: form.validTo ? new Date(form.validTo).toISOString() : null,
  usageLimit: form.usageLimit || null
});

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    const [codesResult, catsResult] = await Promise.allSettled([
      fetchPromoCodes(),
      fetchSeatCategories()
    ]);
    categories.value = catsResult.status === 'fulfilled' ? catsResult.value : [];
    if (codesResult.status === 'fulfilled') {
      promoCodes.value = codesResult.value;
    } else {
      throw codesResult.reason;
    }
  } catch (err: unknown) {
    const status = (err as { response?: { status?: number } })?.response?.status;
    error.value = status === 404 || status === 401
      ? 'Список промокодов сейчас недоступен. Перезапустите backend в IntelliJ и нажмите «Обновить».'
      : status === 403
        ? 'Недостаточно прав для просмотра промокодов'
        : 'Не удалось загрузить промокоды';
  } finally {
    loading.value = false;
  }
};

const save = async () => {
  saving.value = true;
  formError.value = '';
  try {
    if (editing.value) await updatePromoCode(editing.value.id, payload());
    else await createPromoCode(payload());
    closeForm();
    await load();
  } catch (err: unknown) {
    const data = (err as { response?: { data?: { message?: string } } })?.response?.data;
    formError.value = data?.message || 'Не удалось сохранить промокод';
  } finally {
    saving.value = false;
  }
};

const remove = async (item: PromoCodeDto) => {
  if (!confirm(`Удалить промокод ${item.code}?`)) return;
  try {
    await deletePromoCode(item.id);
    await load();
  } catch {
    error.value = 'Не удалось удалить промокод';
  }
};

const formatDate = (value?: string | null) => {
  if (!value) return 'без даты начала';
  return new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value));
};

onMounted(load);
</script>

<style scoped>
.promo {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.promo__header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 22px;
}

.promo__header h1 {
  margin: 0 0 6px;
  font-size: 1.7rem;
}

.promo__header p,
.promo-card p,
.promo-empty p,
.promo-categories small {
  margin: 0;
  color: #6d716a;
}

.promo__actions,
.promo-form__actions,
.promo-card__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.promo-btn {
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
  cursor: pointer;
}

.promo-btn--small {
  min-height: 36px;
  padding: 0 12px;
}

.promo-btn--primary {
  background: var(--ink);
  color: #fff;
}

.promo-btn--primary:hover:not(:disabled) {
  background: var(--lime);
  color: #000;
}

.promo-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
}

.promo-btn--ghost:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.promo-btn--danger {
  border-color: #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.promo-form,
.promo-card,
.promo-empty {
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.promo-form {
  display: grid;
  gap: 14px;
  margin-bottom: 18px;
  padding: 20px 22px;
}

.promo-form h2,
.promo-card h2,
.promo-empty h2 {
  margin: 0;
}

.promo-form__grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.promo-form label,
.promo-categories {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 0.84rem;
  font-weight: 600;
}

.promo-form input,
.promo-categories select {
  min-height: 42px;
  padding: 8px 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  font-weight: 400;
}

.promo-check {
  flex-direction: row !important;
  align-items: center;
}

.promo-list {
  display: grid;
  gap: 12px;
}

.promo-card {
  display: grid;
  gap: 12px;
  padding: 16px 18px;
}

.promo-card__head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
}

.promo-card dl {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  margin: 0;
}

.promo-card dt {
  color: #74786f;
  font-size: 0.76rem;
  font-weight: 600;
}

.promo-card dd {
  margin: 3px 0 0;
  font-weight: 600;
}

.promo-status {
  height: fit-content;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
}

.promo-status--on {
  background: #e3f6e9;
  color: #1d6b3c;
}

.promo-status--off {
  background: #e8e9e4;
}

.promo-alert {
  margin: 0 0 12px;
  padding: 12px 16px;
  border-radius: 14px;
}

.promo-alert--error {
  background: #fff4f3;
  color: #9f231b;
}

.promo-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 40px 20px;
  text-align: center;
}

.promo-empty__icon {
  width: 56px;
  height: 56px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: #0b0b0b;
  color: #dbff06;
  font-size: 1.4rem;
}

.is-spinning {
  animation: promo-spin 0.8s linear infinite;
}

@keyframes promo-spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 767px) {
  .promo {
    padding: 18px 14px 36px;
  }

  .promo-form__grid,
  .promo-card dl {
    grid-template-columns: 1fr;
  }
}
</style>
