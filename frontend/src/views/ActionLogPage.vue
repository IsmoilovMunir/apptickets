<template>
  <section class="action-log">
    <header class="action-log__header">
      <div>
        <h1>Журнал действий</h1>
        <p>Кто изменил цену, подтвердил заказ или оформил возврат. Записи появляются после этих действий.</p>
      </div>
      <button type="button" class="action-log-btn action-log-btn--ghost" :disabled="loading" @click="reload">
        <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
        Обновить
      </button>
    </header>

    <p v-if="!live" class="action-log-alert">
      Журнал появится после перезапуска backend в IntelliJ. Пока список пустой.
    </p>
    <p v-if="error" class="action-log-alert action-log-alert--error">{{ error }}</p>

    <div class="action-log-filters">
      <label>
        Мероприятие
        <select v-model="concertId">
          <option value="">Все мероприятия</option>
          <option v-for="event in events" :key="event.id" :value="String(event.id)">{{ event.title }}</option>
        </select>
      </label>
      <label>
        Действие
        <select v-model="action">
          <option value="">Все действия</option>
          <option value="PRICE_CHANGE">Изменение цены</option>
          <option value="ORDER_CONFIRM">Подтверждение заказа</option>
          <option value="REFUND">Возврат</option>
        </select>
      </label>
    </div>

    <section class="action-log-list">
      <div v-if="loading && items.length === 0" class="action-log-empty">Загружаем журнал…</div>
      <div v-else-if="items.length === 0" class="action-log-empty">Записей пока нет.</div>
      <article v-for="item in items" :key="item.id" class="action-log-row">
        <div>
          <strong>{{ actionKindLabel(item.action) }}</strong>
          <span>{{ item.details || 'Действие записано' }}</span>
        </div>
        <div>
          <strong>{{ item.actor }}</strong>
          <span>{{ item.concertTitle || 'Без мероприятия' }}</span>
        </div>
        <time :datetime="item.createdAt">{{ formatWhen(item.createdAt) }}</time>
      </article>
    </section>
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref, watch } from 'vue';
import { fetchAllConcerts } from '../services/api';
import { actionKindLabel, loadActionLog } from '../services/actionLog';
import type { ActionKind, ActionLogEntry, Concert } from '../types';
import { previewHasEvent } from '../utils/organizerPreview';

const events = ref<Concert[]>([]);
const items = ref<ActionLogEntry[]>([]);
const concertId = ref('');
const action = ref<ActionKind | ''>('');
const loading = ref(false);
const live = ref(true);
const error = ref('');

const formatWhen = (value: string) => new Intl.DateTimeFormat('ru-RU', {
  timeZone: 'Europe/Moscow',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit'
}).format(new Date(value));

const reload = async () => {
  loading.value = true;
  error.value = '';
  try {
    const list = await fetchAllConcerts();
    events.value = list.filter((event) => previewHasEvent(event.id));
    const result = await loadActionLog(concertId.value ? Number(concertId.value) : null, action.value);
    items.value = result.items;
    live.value = result.live;
  } catch {
    error.value = 'Не удалось загрузить журнал';
  } finally {
    loading.value = false;
  }
};

watch([concertId, action], () => {
  reload();
});

onMounted(reload);
</script>

<style scoped>
.action-log { padding: 24px 28px 40px; }
.action-log__header { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: 16px; margin-bottom: 18px; }
.action-log__header h1 { margin: 0 0 6px; font-size: 1.7rem; }
.action-log__header p { max-width: 680px; margin: 0; color: #6d716a; }
.action-log-btn { display: inline-flex; align-items: center; justify-content: center; gap: 7px; min-height: 42px; padding: 0 16px; border: 1px solid transparent; border-radius: 12px; font-size: 0.88rem; font-weight: 600; cursor: pointer; }
.action-log-btn--ghost { border-color: #dedfd9; background: #fff; color: #141414; }
.action-log-btn--ghost:hover:not(:disabled) { border-color: #dbff06; background: #dbff06; }
.action-log-btn:disabled { opacity: 0.45; cursor: not-allowed; }
.action-log-filters { display: grid; grid-template-columns: repeat(2, minmax(0, 280px)); gap: 12px; margin-bottom: 16px; }
.action-log-filters label { display: flex; flex-direction: column; gap: 6px; font-size: 0.82rem; font-weight: 600; }
.action-log-filters select { min-height: 42px; padding: 0 12px; border: 1px solid #dedfd9; border-radius: 12px; font-weight: 400; background: #fff; }
.action-log-list { padding: 8px 18px 10px; border: 1px solid #e5e6e0; border-radius: 18px; background: #fff; }
.action-log-row { display: grid; grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr) auto; gap: 16px; align-items: center; padding: 14px 0; border-top: 1px solid #ecece6; }
.action-log-row:first-child { border-top: 0; }
.action-log-row strong { display: block; }
.action-log-row span { display: block; margin-top: 4px; color: #6d716a; font-size: 0.86rem; }
.action-log-row time { color: #6d716a; font-size: 0.86rem; white-space: nowrap; }
.action-log-alert { margin: 0 0 14px; padding: 12px 16px; border-radius: 14px; background: #f7fbd9; color: #2f3b08; }
.action-log-alert--error { border: 1px solid #f1c4c0; background: #fff4f3; color: #9f231b; }
.action-log-empty { padding: 24px 0; color: #6d716a; }
.is-spinning { animation: action-log-spin 0.8s linear infinite; }
@keyframes action-log-spin { to { transform: rotate(360deg); } }
@media (max-width: 900px) {
  .action-log { padding: 18px 14px 36px; }
  .action-log-filters, .action-log-row { grid-template-columns: 1fr; }
  .action-log-row time { white-space: normal; }
}
</style>
