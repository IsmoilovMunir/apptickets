<template>
  <section class="used">
    <header class="used__header">
      <div>
        <h1>Использованные билеты</h1>
        <p>Билеты, которые уже отметили на входе. Если отметку поставили по ошибке, билет можно вернуть в продажу.</p>
      </div>
      <button type="button" class="used-btn used-btn--ghost" :disabled="loading" @click="load">
        <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
        Обновить
      </button>
    </header>

    <label class="used-search">
      <i class="bi bi-search"></i>
      <input v-model="query" type="search" placeholder="Покупатель, телефон или место" aria-label="Поиск использованных билетов" />
    </label>

    <p v-if="error" class="used-alert">{{ error }}</p>
    <div v-if="loading && tickets.length === 0" class="used-empty">Загружаем использованные билеты…</div>
    <div v-else-if="!error && visible.length === 0" class="used-empty">
      <span class="used-empty__icon"><i class="bi bi-check2-circle"></i></span>
      <h2>{{ tickets.length ? 'Билеты не найдены' : 'Использованных билетов пока нет' }}</h2>
      <p>{{ tickets.length ? 'Измените поиск.' : 'Они появятся здесь после проверки на входе.' }}</p>
    </div>
    <div v-else class="used-list">
      <article v-for="ticket in visible" :key="ticket.id" class="used-card">
        <div>
          <h2>{{ ticket.buyerName || 'Покупатель не указан' }}</h2>
          <p>{{ ticket.buyerPhone || 'Телефон не указан' }}</p>
          <p v-if="ticket.concertTitle">{{ ticket.concertTitle }}</p>
          <p>{{ ticket.seat ? formatSeatPlace(ticket.seat) : 'Место не указано' }}</p>
          <p v-if="ticket.checkedInAt">Отмечен {{ formatDate(ticket.checkedInAt) }}</p>
        </div>
        <button type="button" class="used-btn used-btn--ghost" :disabled="reverting[ticket.id]" @click="revert(ticket)">
          Вернуть в продажу
        </button>
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { fetchUsedTickets, revertTicketStatus } from '../services/api';
import type { Ticket } from '../types';
import { formatSeatPlace } from '../utils/seatLabel';

const tickets = ref<Ticket[]>([]);
const loading = ref(false);
const error = ref('');
const query = ref('');
const reverting = reactive<Record<string, boolean>>({});

const visible = computed(() => {
  const needle = query.value.trim().toLowerCase();
  if (!needle) return tickets.value;
  return tickets.value.filter((ticket) => {
    const place = ticket.seat ? formatSeatPlace(ticket.seat).toLowerCase() : '';
    return [ticket.buyerName, ticket.buyerPhone, ticket.concertTitle || '', place]
      .some((value) => (value || '').toLowerCase().includes(needle));
  });
});

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    tickets.value = await fetchUsedTickets();
  } catch {
    error.value = 'Не удалось загрузить использованные билеты';
  } finally {
    loading.value = false;
  }
};

const revert = async (ticket: Ticket) => {
  if (!confirm(`Вернуть билет ${ticket.buyerName || ''} в продажу?`)) return;
  reverting[ticket.id] = true;
  try {
    await revertTicketStatus(ticket.id);
    await load();
  } catch {
    error.value = 'Не удалось вернуть билет в продажу';
  } finally {
    reverting[ticket.id] = false;
  }
};

const formatDate = (value: string) =>
  new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value));

onMounted(load);
</script>

<style scoped>
.used {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.used__header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}

.used__header h1 {
  margin: 0 0 6px;
  font-size: 1.7rem;
}

.used__header p,
.used-card p,
.used-empty p {
  margin: 0;
  color: #6d716a;
}

.used-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 42px;
  padding: 0 16px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
  color: #141414;
  font-weight: 600;
  cursor: pointer;
}

.used-btn:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.used-search {
  position: relative;
  display: block;
  max-width: 420px;
  margin-bottom: 16px;
}

.used-search i {
  position: absolute;
  left: 12px;
  top: 50%;
  transform: translateY(-50%);
  color: #8a8e85;
}

.used-search input {
  width: 100%;
  min-height: 42px;
  padding: 0 12px 0 34px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
}

.used-list {
  display: grid;
  gap: 12px;
}

.used-card,
.used-empty {
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.used-card {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 12px;
  padding: 16px 18px;
}

.used-card h2,
.used-empty h2 {
  margin: 0 0 4px;
  font-size: 1.05rem;
}

.used-alert {
  padding: 12px 16px;
  border-radius: 14px;
  background: #fff4f3;
  color: #9f231b;
}

.used-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 40px 20px;
  text-align: center;
}

.used-empty__icon {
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
  animation: used-spin 0.8s linear infinite;
}

@keyframes used-spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 767px) {
  .used {
    padding: 18px 14px 36px;
  }
}
</style>
