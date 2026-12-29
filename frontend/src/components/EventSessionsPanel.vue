<template>
  <section class="sessions">
    <header class="sessions__header">
      <div>
        <h2>Сеансы</h2>
        <p>У каждого сеанса своя дата, время и свободные места. Схема зала общая для мероприятия.</p>
      </div>
    </header>

    <p v-if="!live" class="sessions-alert">
      Добавление сеансов появится после перезапуска backend в IntelliJ. Сейчас мероприятие продаётся как один сеанс по текущей дате.
    </p>
    <p v-if="error" class="sessions-alert sessions-alert--error">{{ error }}</p>
    <p v-if="notice" class="sessions-alert">{{ notice }}</p>

    <div v-if="loading" class="sessions-empty">Загружаем сеансы…</div>
    <div v-else class="sessions-list">
      <article v-for="session in sessions" :key="session.id || session.startsAt" class="sessions-row">
        <div>
          <strong>{{ formatSessionWhen(session.startsAt) }}</strong>
          <span>
            {{ session.seatCount }} мест · свободно {{ session.availableCount }} · продано {{ session.soldCount }}
          </span>
        </div>
        <div class="sessions-row__flags">
          <span class="sessions-chip" :class="{ 'is-on': session.published }">{{ session.published ? 'На сайте' : 'Скрыт' }}</span>
          <span class="sessions-chip" :class="{ 'is-on': session.salesOpen }">{{ session.salesOpen ? 'Продажа открыта' : 'Продажа закрыта' }}</span>
        </div>
        <div class="sessions-row__actions">
          <button type="button" class="sessions-btn sessions-btn--ghost" :disabled="!live" @click="startEdit(session)">Изменить</button>
          <button
            type="button"
            class="sessions-btn sessions-btn--ghost"
            :disabled="!live || sessions.length < 2 || session.soldCount > 0"
            @click="remove(session)"
          >
            Удалить
          </button>
        </div>
      </article>
    </div>

    <form class="sessions-form" @submit.prevent="save">
      <h3>{{ editingId ? 'Изменить сеанс' : 'Новый сеанс' }}</h3>
      <div class="sessions-form__grid">
        <label>
          Дата и время
          <input v-model="form.startsAt" type="datetime-local" required />
        </label>
        <label>
          Начало
          <input v-model="form.eventStartTime" type="datetime-local" />
        </label>
        <label>
          Сбор гостей
          <input v-model="form.guestStartTime" type="datetime-local" />
        </label>
      </div>
      <label class="sessions-check">
        <input v-model="form.published" type="checkbox" />
        Показывать сеанс на сайте
      </label>
      <label class="sessions-check">
        <input v-model="form.salesOpen" type="checkbox" />
        Продажа открыта
      </label>
      <div class="sessions-form__actions">
        <button type="submit" class="sessions-btn sessions-btn--primary" :disabled="!live || saving">
          {{ editingId ? 'Сохранить сеанс' : 'Добавить сеанс' }}
        </button>
        <button v-if="editingId" type="button" class="sessions-btn sessions-btn--ghost" @click="resetForm">Отмена</button>
      </div>
    </form>
  </section>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue';
import type { Concert, ConcertSession } from '../types';
import { createConcertSession, deleteConcertSession, updateConcertSession } from '../services/api';
import { formatSessionWhen, loadAdminSessions } from '../services/sessions';

const props = defineProps<{ concert: Concert }>();
const emit = defineEmits<{ changed: [sessions: ConcertSession[]] }>();

const sessions = ref<ConcertSession[]>([]);
const live = ref(false);
const loading = ref(false);
const saving = ref(false);
const error = ref('');
const notice = ref('');
const editingId = ref<number | null>(null);
const form = reactive({
  startsAt: '',
  eventStartTime: '',
  guestStartTime: '',
  published: true,
  salesOpen: true
});

const toLocalInput = (value?: string | null) => {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 16);
};

const fromLocalInput = (value: string) => {
  if (!value) return null;
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? null : date.toISOString();
};

const resetForm = () => {
  editingId.value = null;
  form.startsAt = '';
  form.eventStartTime = '';
  form.guestStartTime = '';
  form.published = true;
  form.salesOpen = true;
};

const reload = async () => {
  loading.value = true;
  error.value = '';
  try {
    const loaded = await loadAdminSessions(props.concert);
    sessions.value = loaded.sessions;
    live.value = loaded.live;
    emit('changed', loaded.sessions);
  } catch {
    error.value = 'Не удалось загрузить сеансы';
  } finally {
    loading.value = false;
  }
};

const startEdit = (session: ConcertSession) => {
  editingId.value = session.id;
  form.startsAt = toLocalInput(session.startsAt);
  form.eventStartTime = toLocalInput(session.eventStartTime);
  form.guestStartTime = toLocalInput(session.guestStartTime);
  form.published = session.published;
  form.salesOpen = session.salesOpen;
};

const save = async () => {
  if (!live.value) return;
  const startsAt = fromLocalInput(form.startsAt);
  if (!startsAt) {
    error.value = 'Укажите дату и время сеанса';
    return;
  }
  saving.value = true;
  error.value = '';
  notice.value = '';
  try {
    const payload = {
      startsAt,
      eventStartTime: fromLocalInput(form.eventStartTime),
      guestStartTime: fromLocalInput(form.guestStartTime),
      published: form.published,
      salesOpen: form.salesOpen,
      copyFromSessionId: sessions.value[0]?.id || null
    };
    if (editingId.value) {
      await updateConcertSession(props.concert.id, editingId.value, payload);
      notice.value = 'Сеанс сохранён';
    } else {
      await createConcertSession(props.concert.id, payload);
      notice.value = 'Сеанс добавлен, места скопированы с первого сеанса';
    }
    resetForm();
    await reload();
  } catch (err: unknown) {
    const axiosError = err as { response?: { data?: { message?: string } } };
    error.value = axiosError.response?.data?.message || 'Не удалось сохранить сеанс';
  } finally {
    saving.value = false;
  }
};

const remove = async (session: ConcertSession) => {
  if (!live.value || !session.id) return;
  saving.value = true;
  error.value = '';
  try {
    await deleteConcertSession(props.concert.id, session.id);
    notice.value = 'Сеанс удалён';
    await reload();
  } catch (err: unknown) {
    const axiosError = err as { response?: { data?: { message?: string } } };
    error.value = axiosError.response?.data?.message || 'Не удалось удалить сеанс';
  } finally {
    saving.value = false;
  }
};

watch(() => props.concert.id, reload);
onMounted(reload);
</script>

<style scoped>
.sessions { margin-bottom: 16px; }
.sessions__header { margin-bottom: 14px; }
.sessions__header h2 { margin: 0 0 6px; font-size: 1.35rem; }
.sessions__header p { margin: 0; color: #6d716a; }
.sessions-alert { margin: 0 0 14px; padding: 12px 16px; border-radius: 14px; background: #f7fbd9; color: #2f3b08; }
.sessions-alert--error { border: 1px solid #f1c4c0; background: #fff4f3; color: #9f231b; }
.sessions-empty { padding: 16px 0; color: #6d716a; }
.sessions-list, .sessions-form { margin-bottom: 16px; padding: 18px; border: 1px solid #e5e6e0; border-radius: 18px; background: #fff; }
.sessions-row { display: grid; grid-template-columns: minmax(180px, 1.4fr) minmax(180px, 1fr) auto; gap: 12px; align-items: center; padding: 12px 0; border-top: 1px solid #ecece6; }
.sessions-row:first-child { border-top: 0; }
.sessions-row span { display: block; color: #6d716a; font-size: 0.84rem; }
.sessions-row__flags, .sessions-row__actions, .sessions-form__actions { display: flex; flex-wrap: wrap; gap: 8px; }
.sessions-chip { display: inline-flex; padding: 4px 10px; border-radius: 999px; background: #f1f1ec; color: #6d716a; font-size: 0.78rem; font-weight: 700; }
.sessions-chip.is-on { background: #e3f6e9; color: #1d6b3c; }
.sessions-form h3 { margin: 0 0 12px; font-size: 1.05rem; }
.sessions-form__grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.sessions-form label { display: flex; flex-direction: column; gap: 6px; font-size: 0.86rem; font-weight: 600; }
.sessions-form input[type='datetime-local'] { min-height: 42px; padding: 8px 12px; border: 1px solid #dedfd9; border-radius: 12px; font-weight: 400; }
.sessions-check { flex-direction: row !important; align-items: center; margin-top: 10px; font-weight: 500 !important; }
.sessions-btn { display: inline-flex; align-items: center; justify-content: center; min-height: 40px; padding: 0 14px; border: 1px solid transparent; border-radius: 12px; font-size: 0.86rem; font-weight: 600; cursor: pointer; }
.sessions-btn--primary { background: #141414; color: #fff; }
.sessions-btn--primary:hover:not(:disabled) { background: #dbff06; color: #000; }
.sessions-btn--ghost { border-color: #dedfd9; background: #fff; color: #141414; }
.sessions-btn--ghost:hover:not(:disabled) { border-color: #dbff06; background: #dbff06; }
.sessions-btn:disabled { opacity: 0.45; cursor: not-allowed; }
@media (max-width: 800px) {
  .sessions-row, .sessions-form__grid { grid-template-columns: 1fr; }
}
</style>
