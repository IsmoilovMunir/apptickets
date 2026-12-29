<template>
  <section class="ticket-categories">
    <p class="ticket-categories__intro">
      Покупатель выбирает категорию билета и количество. Цена категории действует только для этого мероприятия.
    </p>

    <div v-if="loading" class="ticket-categories__loading">
      <span class="spinner-border spinner-border-sm"></span>
      Загружаем билеты…
    </div>

    <div v-else-if="groups.length" class="ticket-categories__list">
      <article v-for="group in groups" :key="group.key" class="ticket-category">
        <div class="ticket-category__name">
          <strong>{{ group.name }}</strong>
          <span>{{ group.total }} {{ ticketWord(group.total) }}</span>
        </div>
        <div class="ticket-category__stats">
          <span>Свободно: {{ group.available }}</span>
          <span>Продано: {{ group.sold }}</span>
          <span v-if="group.held">Забронировано: {{ group.held }}</span>
        </div>
        <div class="ticket-category__price">
          <label>
            <span>Цена, ₽</span>
            <input
              v-model="group.price"
              type="number"
              min="0"
              step="1"
              :aria-label="`Цена категории ${group.name}`"
            />
          </label>
          <button type="button" class="ticket-btn" :disabled="savingPrice === group.key" @click="savePrice(group)">
            <span v-if="savingPrice === group.key" class="spinner-border spinner-border-sm"></span>
            Сохранить цену
          </button>
        </div>
        <div class="ticket-category__add">
          <label>
            <span>Добавить билетов</span>
            <input v-model="group.addQuantity" type="number" min="1" :aria-label="`Сколько билетов добавить в категорию ${group.name}`" placeholder="0" />
          </label>
          <button type="button" class="ticket-btn ticket-btn--ghost" :disabled="adding === group.key || !Number(group.addQuantity)" @click="addMore(group)">
            Добавить
          </button>
        </div>
      </article>
    </div>

    <div v-else class="ticket-categories__empty">
      Категорий билетов пока нет. Добавьте первую категорию ниже.
    </div>

    <form class="ticket-category-form" @submit.prevent="createCategory">
      <h3>Новая категория билетов</h3>
      <div class="ticket-category-form__fields">
        <label>
          <span>Название</span>
          <input v-model="draft.name" type="text" maxlength="64" placeholder="Например, Стандарт" required />
        </label>
        <label>
          <span>Цена, ₽</span>
          <input v-model="draft.price" type="number" min="0" step="1" placeholder="1500" required />
        </label>
        <label>
          <span>{{ restaurantTables ? 'Количество столов' : 'Количество билетов' }}</span>
          <input v-model="draft.quantity" type="number" min="1" :placeholder="restaurantTables ? '50' : '100'" required />
        </label>
        <label v-if="restaurantTables">
          <span>Стульев за столом</span>
          <input v-model="draft.chairs" type="number" min="1" max="30" placeholder="10" required />
        </label>
      </div>
      <label class="ticket-category-form__check">
        <input v-model="restaurantTables" type="checkbox" />
        <span>Столы и стулья: билеты нумеруются как «стол 1, место 1», «стол 1, место 2» и дальше</span>
      </label>
      <button type="submit" class="ticket-btn" :disabled="creating">
        <span v-if="creating" class="spinner-border spinner-border-sm"></span>
        <i v-else class="bi bi-plus-lg"></i>
        Добавить категорию
      </button>
    </form>

    <p v-if="error" class="ticket-categories__message is-error">{{ error }}</p>
    <p v-if="success" class="ticket-categories__message is-success">{{ success }}</p>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import {
  addCategorySeats,
  addRestaurantTables,
  createSeatCategory,
  fetchSeats,
  overrideSeatPrice
} from '../services/api';
import type { Seat, SeatCategorySummary } from '../types';

interface CategoryGroup {
  key: string;
  name: string;
  categoryId: number | null;
  total: number;
  available: number;
  sold: number;
  held: number;
  price: string;
  addQuantity: string;
  seats: Seat[];
}

const props = defineProps<{
  concertId: number;
  sessionId?: number;
  seats: Seat[];
  categories: SeatCategorySummary[];
  loading: boolean;
}>();

const emit = defineEmits<{
  changed: [];
  'categories-changed': [];
}>();

const groups = ref<CategoryGroup[]>([]);
const savingPrice = ref('');
const adding = ref('');
const creating = ref(false);
const error = ref('');
const success = ref('');
const restaurantTables = ref(false);
const draft = ref({ name: '', price: '', quantity: '', chairs: '' });

const ticketWord = (count: number) => {
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (mod10 === 1 && mod100 !== 11) return 'билет';
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return 'билета';
  return 'билетов';
};

const rebuild = () => {
  const previous = new Map(groups.value.map((group) => [group.key, group]));
  const map = new Map<string, CategoryGroup>();
  for (const seat of props.seats) {
    const name = seat.categoryName || 'Без категории';
    const key = seat.categoryId != null ? `id-${seat.categoryId}` : name;
    const group = map.get(key) || {
      key,
      name,
      categoryId: seat.categoryId ?? props.categories.find((category) => category.name === name)?.id ?? null,
      total: 0,
      available: 0,
      sold: 0,
      held: 0,
      price: '',
      addQuantity: previous.get(key)?.addQuantity || '',
      seats: []
    };
    group.total += 1;
    group.seats.push(seat);
    if (seat.status === 'AVAILABLE') group.available += 1;
    if (seat.status === 'SOLD') group.sold += 1;
    if (seat.status === 'HELD') group.held += 1;
    map.set(key, group);
  }
  for (const group of map.values()) {
    const prices = Array.from(new Set(group.seats.map((seat) => seat.priceCents ?? 0))).sort((a, b) => a - b);
    const editable = group.seats.find((seat) => seat.status !== 'SOLD' && seat.status !== 'HELD');
    group.price = String(((editable?.priceCents ?? prices[0] ?? 0) / 100));
  }
  groups.value = Array.from(map.values()).sort((a, b) => a.name.localeCompare(b.name, 'ru'));
};

watch(() => props.seats, rebuild, { immediate: true });

const parsePrice = (value: string | number) => {
  if (value === '' || value === null || value === undefined) return null;
  const number = Number(value);
  if (!Number.isFinite(number) || number < 0) return null;
  return Math.round(number * 100);
};

const applyPriceToSeats = async (seats: Seat[], priceCents: number) => {
  const targets = seats.filter((seat) => seat.status !== 'SOLD' && seat.status !== 'HELD');
  for (let index = 0; index < targets.length; index += 20) {
    await Promise.all(
      targets.slice(index, index + 20).map((seat) =>
        overrideSeatPrice({ seatId: seat.id, concertId: props.concertId, sessionId: props.sessionId, priceCents })
      )
    );
  }
  return { updated: targets.length, skipped: seats.length - targets.length };
};

const savePrice = async (group: CategoryGroup) => {
  const priceCents = parsePrice(group.price);
  if (priceCents == null) {
    error.value = 'Укажите цену от 0 ₽';
    return;
  }
  savingPrice.value = group.key;
  error.value = '';
  success.value = '';
  try {
    const result = await applyPriceToSeats(group.seats, priceCents);
    success.value = `Цена категории «${group.name}» сохранена для ${result.updated} ${ticketWord(result.updated)} этого мероприятия.`
      + (result.skipped ? ` Проданные и забронированные билеты сохранили прежнюю цену: ${result.skipped}.` : '');
    emit('changed');
  } catch (err: any) {
    error.value = err.response?.data?.error || err.response?.data?.message || 'Не удалось сохранить цену';
  } finally {
    savingPrice.value = '';
  }
};

const addMore = async (group: CategoryGroup) => {
  const quantity = Number(group.addQuantity);
  if (!group.categoryId || !quantity || quantity < 1) return;
  adding.value = group.key;
  error.value = '';
  success.value = '';
  const before = new Set(group.seats.map((seat) => seat.id));
  const priceCents = parsePrice(group.price);
  try {
    await addCategorySeats({ concertId: props.concertId, sessionId: props.sessionId, categoryId: group.categoryId, quantity });
    if (priceCents != null) {
      const seats = await fetchSeats(props.concertId, props.sessionId);
      const created = seats.filter((seat) => !before.has(seat.id) && (seat.categoryId === group.categoryId || seat.categoryName === group.name));
      await applyPriceToSeats(created, priceCents);
    }
    group.addQuantity = '';
    success.value = `В категорию «${group.name}» добавлено ${quantity} ${ticketWord(quantity)}.`;
    emit('changed');
  } catch (err: any) {
    error.value = err.response?.data?.error || err.response?.data?.message || 'Не удалось добавить билеты';
  } finally {
    adding.value = '';
  }
};

const createCategory = async () => {
  const name = draft.value.name.trim();
  const priceCents = parsePrice(draft.value.price);
  const quantity = Number(draft.value.quantity);
  const chairs = Number(draft.value.chairs);
  if (!name) {
    error.value = 'Укажите название категории';
    return;
  }
  if (priceCents == null) {
    error.value = 'Укажите цену от 0 ₽';
    return;
  }
  if (!quantity || quantity < 1 || (restaurantTables.value && (!chairs || chairs < 1))) {
    error.value = restaurantTables.value ? 'Укажите количество столов и стульев' : 'Укажите количество билетов';
    return;
  }
  if (groups.value.some((group) => group.name.toLocaleLowerCase('ru-RU') === name.toLocaleLowerCase('ru-RU'))) {
    error.value = `Категория «${name}» уже есть у этого мероприятия. Добавьте билеты в её строке.`;
    return;
  }

  creating.value = true;
  error.value = '';
  success.value = '';
  try {
    let category = props.categories.find((item) => item.name.toLocaleLowerCase('ru-RU') === name.toLocaleLowerCase('ru-RU'));
    if (!category) {
      category = await createSeatCategory({ name, priceCents, description: 'Категория билетов мероприятия' });
      emit('categories-changed');
    }
    const before = new Set(props.seats.map((seat) => seat.id));
    if (restaurantTables.value) {
      await addRestaurantTables({
        concertId: props.concertId,
        sessionId: props.sessionId,
        categoryId: category.id,
        tablesCount: quantity,
        chairsPerTable: chairs
      });
    } else {
      await addCategorySeats({ concertId: props.concertId, sessionId: props.sessionId, categoryId: category.id, quantity });
    }
    const seats = await fetchSeats(props.concertId, props.sessionId);
    const created = seats.filter((seat) => !before.has(seat.id) && seat.categoryId === category!.id);
    await applyPriceToSeats(created.length ? created : seats.filter((seat) => seat.categoryId === category!.id), priceCents);
    const count = created.length || quantity;
    success.value = `Категория «${name}» добавлена: ${count} ${ticketWord(count)} по ${priceCents / 100} ₽.`;
    draft.value = { name: '', price: '', quantity: '', chairs: '' };
    emit('changed');
  } catch (err: any) {
    error.value = err.response?.data?.error || err.response?.data?.message || 'Не удалось добавить категорию';
  } finally {
    creating.value = false;
  }
};

const categoryCount = computed(() => groups.value.length);
defineExpose({ categoryCount });
</script>

<style scoped>
.ticket-categories {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.ticket-categories__intro,
.ticket-categories__empty {
  margin: 0;
  color: #6d716a;
}

.ticket-categories__loading {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #6d716a;
}

.ticket-categories__list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.ticket-category {
  display: grid;
  grid-template-columns: minmax(160px, 1.2fr) minmax(180px, 1fr) minmax(240px, 1.2fr) minmax(220px, 1fr);
  align-items: end;
  gap: 14px;
  padding: 16px;
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  background: #fff;
}

.ticket-category__name,
.ticket-category__stats {
  display: flex;
  flex-direction: column;
  gap: 3px;
  align-self: center;
}

.ticket-category__name span,
.ticket-category__stats {
  color: #74786f;
  font-size: 0.84rem;
}

.ticket-category__price,
.ticket-category__add {
  display: flex;
  align-items: flex-end;
  gap: 8px;
}

.ticket-category label,
.ticket-category-form label {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 5px;
  margin: 0;
  color: #4d514a;
  font-size: 0.8rem;
  font-weight: 600;
}

.ticket-category input,
.ticket-category-form input[type='number'],
.ticket-category-form input[type='text'] {
  width: 100%;
  min-height: 40px;
  padding: 0 12px;
  border: 1px solid #dedfd9;
  border-radius: 11px;
  outline: none;
}

.ticket-category input:focus,
.ticket-category-form input:focus {
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.ticket-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 40px;
  padding: 0 14px;
  border: 1px solid #0b0b0b;
  border-radius: 11px;
  background: #0b0b0b;
  color: #fff;
  font-size: 0.86rem;
  font-weight: 600;
  white-space: nowrap;
}

.ticket-btn:hover:not(:disabled) {
  border-color: #dbff06;
  background: #dbff06;
  color: #000;
}

.ticket-btn:disabled {
  opacity: 0.55;
}

.ticket-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
  color: #141414;
}

.ticket-category-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 18px;
  border: 1px dashed #cfd1c8;
  border-radius: 16px;
  background: #fafbf6;
}

.ticket-category-form h3 {
  margin: 0;
  font-size: 1rem;
}

.ticket-category-form__fields {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(160px, 1fr));
  gap: 12px;
}

.ticket-category-form__check {
  flex-direction: row !important;
  align-items: center;
  font-weight: 500 !important;
}

.ticket-category-form__check input {
  width: 18px;
  height: 18px;
  accent-color: #0b0b0b;
}

.ticket-category-form .ticket-btn {
  align-self: flex-start;
}

.ticket-categories__message {
  margin: 0;
  padding: 10px 14px;
  border-radius: 12px;
}

.ticket-categories__message.is-error {
  background: #fff4f3;
  color: #9f231b;
}

.ticket-categories__message.is-success {
  background: #f7fbd9;
  color: #2f3b08;
}

@media (max-width: 1100px) {
  .ticket-category {
    grid-template-columns: 1fr 1fr;
  }
}

@media (max-width: 640px) {
  .ticket-category {
    grid-template-columns: 1fr;
  }

  .ticket-category__price,
  .ticket-category__add {
    flex-wrap: wrap;
  }
}
</style>
