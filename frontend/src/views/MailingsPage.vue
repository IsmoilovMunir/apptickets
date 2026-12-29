<template>
  <section class="mailings">
    <header class="mailings__header">
      <div>
        <h1>Рассылки</h1>
        <p>Письма покупателям об изменении даты, отмене мероприятия и напоминание перед началом.</p>
      </div>
      <button type="button" class="mailings-btn mailings-btn--ghost" :disabled="loading" @click="reload">
        <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
        Обновить
      </button>
    </header>

    <p v-if="preview && !preview.live" class="mailings-alert">
      Отправка и история появятся после перезапуска backend в IntelliJ. Сейчас можно выбрать мероприятие и проверить текст и список получателей.
    </p>
    <p v-if="error" class="mailings-alert mailings-alert--error">{{ error }}</p>
    <p v-if="notice" class="mailings-alert">{{ notice }}</p>

    <form class="mailings-form" @submit.prevent="askSend">
      <div class="mailings-form__grid">
        <label>
          Мероприятие
          <select v-model="concertId" @change="refreshPreview">
            <option value="">Выберите мероприятие</option>
            <option v-for="event in events" :key="event.id" :value="String(event.id)">{{ event.title }}</option>
          </select>
        </label>
        <label>
          Тип письма
          <select v-model="kind" @change="onKindChange">
            <option value="REMINDER">Напоминание</option>
            <option value="DATE_CHANGE">Изменение даты</option>
            <option value="CANCELLATION">Отмена мероприятия</option>
            <option value="CUSTOM">Своё письмо</option>
          </select>
        </label>
        <label>
          Кому
          <select v-model="audience" @change="refreshPreview">
            <option value="TICKET_HOLDERS">Покупатели с билетами</option>
            <option value="WITH_HOLDS">Билеты и текущие брони</option>
          </select>
        </label>
        <label v-if="sessions.length > 1">
          Сеанс
          <select v-model="sessionId" @change="refreshPreview">
            <option value="">Все сеансы</option>
            <option v-for="session in sessions" :key="session.id" :value="String(session.id)">
              {{ formatSessionWhen(session.startsAt) }}
            </option>
          </select>
        </label>
      </div>

      <div v-if="preview" class="mailings-preview">
        <div class="mailings-metrics">
          <article>
            <span>Получатели</span>
            <strong>{{ preview.recipientCount }}</strong>
          </article>
          <article>
            <span>Мероприятие</span>
            <strong>{{ preview.concertTitle }}</strong>
          </article>
        </div>
        <label>
          Тема
          <input v-model="subject" maxlength="255" />
        </label>
        <label>
          Текст
          <textarea v-model="body" rows="10"></textarea>
          <small>Подстановки {name} и {date} заменяются именем покупателя и датой его сеанса.</small>
        </label>
        <div class="mailings-recipients">
          <h2>Получатели</h2>
          <p v-if="preview.recipients.length === 0">Для выбранного мероприятия нет покупателей с почтой.</p>
          <ul v-else>
            <li v-for="item in preview.recipients" :key="item.email">
              <strong>{{ item.buyerName || 'Покупатель' }}</strong>
              <span>{{ item.email }}</span>
            </li>
          </ul>
        </div>
        <div class="mailings-form__actions">
          <button type="submit" class="mailings-btn mailings-btn--primary" :disabled="!canSend">
            Отправить рассылку
          </button>
        </div>
      </div>
    </form>

    <div v-if="confirmSend" class="mailings-confirm">
      <strong>Отправить {{ preview?.recipientCount || 0 }} писем?</strong>
      <p>Письма уйдут на почту покупателей выбранного мероприятия.</p>
      <div class="mailings-form__actions">
        <button type="button" class="mailings-btn mailings-btn--primary" :disabled="sending" @click="send">Отправить</button>
        <button type="button" class="mailings-btn mailings-btn--ghost" :disabled="sending" @click="confirmSend = false">Отмена</button>
      </div>
    </div>

    <section class="mailings-history">
      <h2>История</h2>
      <p v-if="history.length === 0">Рассылок пока нет.</p>
      <article v-for="item in history" :key="item.id" class="mailings-history__row">
        <div>
          <strong>{{ item.subject }}</strong>
          <span>{{ item.concertTitle || 'Мероприятие' }} · {{ mailingKindLabel(item.kind) }}</span>
        </div>
        <span>{{ item.sentCount }} из {{ item.recipientCount }}</span>
        <span class="mailings-status" :class="`mailings-status--${item.status.toLowerCase()}`">{{ mailingStatusLabel(item.status) }}</span>
      </article>
    </section>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { fetchAllConcerts, sendMailing } from '../services/api';
import { defaultAudience, loadMailingHistory, loadMailingPreview, mailingKindLabel, mailingStatusLabel } from '../services/mailings';
import { formatSessionWhen, loadAdminSessions } from '../services/sessions';
import type { Concert, ConcertSession, MailingAudience, MailingKind, MailingPreview, MailingRecord } from '../types';
import { previewHasEvent } from '../utils/organizerPreview';

const route = useRoute();
const events = ref<Concert[]>([]);
const sessions = ref<ConcertSession[]>([]);
const concertId = ref(typeof route.query.event === 'string' ? route.query.event : '');
const sessionId = ref('');
const kind = ref<MailingKind>('REMINDER');
const audience = ref<MailingAudience>('TICKET_HOLDERS');
const subject = ref('');
const body = ref('');
const preview = ref<MailingPreview | null>(null);
const history = ref<MailingRecord[]>([]);
const loading = ref(false);
const sending = ref(false);
const confirmSend = ref(false);
const error = ref('');
const notice = ref('');

const canSend = computed(() =>
  !!preview.value?.live
  && preview.value.recipientCount > 0
  && !!subject.value.trim()
  && !!body.value.trim()
  && !sending.value
);

const onKindChange = () => {
  audience.value = defaultAudience(kind.value);
  refreshPreview();
};

const selectedSession = () => sessions.value.find((session) => String(session.id) === sessionId.value) || null;

const loadSessions = async () => {
  const concert = events.value.find((event) => String(event.id) === concertId.value);
  if (!concert) {
    sessions.value = [];
    sessionId.value = '';
    return;
  }
  const loaded = await loadAdminSessions(concert);
  sessions.value = loaded.sessions.filter((session) => session.id > 0);
  if (sessionId.value && !sessions.value.some((session) => String(session.id) === sessionId.value)) {
    sessionId.value = '';
  }
};

const refreshPreview = async () => {
  if (!concertId.value) {
    preview.value = null;
    return;
  }
  loading.value = true;
  error.value = '';
  try {
    await loadSessions();
    const session = selectedSession();
    preview.value = await loadMailingPreview(
      Number(concertId.value),
      kind.value,
      audience.value,
      session?.id || null,
      session?.startsAt || null,
      sessions.value.length > 1
    );
    subject.value = preview.value.subject;
    body.value = preview.value.body;
  } catch {
    preview.value = null;
    error.value = 'Не удалось собрать рассылку';
  } finally {
    loading.value = false;
  }
};

const loadHistory = async () => {
  const result = await loadMailingHistory(concertId.value ? Number(concertId.value) : null);
  history.value = result.items;
};

const reload = async () => {
  loading.value = true;
  error.value = '';
  try {
    const list = await fetchAllConcerts();
    events.value = list.filter((event) => previewHasEvent(event.id));
    if (!concertId.value && events.value[0]) {
      concertId.value = String(events.value[0].id);
    }
    await Promise.all([refreshPreview(), loadHistory()]);
  } catch {
    error.value = 'Не удалось загрузить рассылки';
  } finally {
    loading.value = false;
  }
};

const askSend = () => {
  if (!canSend.value) return;
  confirmSend.value = true;
};

const send = async () => {
  if (!preview.value?.live || !concertId.value) return;
  sending.value = true;
  error.value = '';
  notice.value = '';
  try {
    const result = await sendMailing({
      concertId: Number(concertId.value),
      kind: kind.value,
      audience: audience.value,
      subject: subject.value.trim(),
      body: body.value.trim(),
      sessionId: selectedSession()?.id || null
    });
    notice.value = `Отправлено ${result.sentCount} из ${result.recipientCount}`;
    confirmSend.value = false;
    await loadHistory();
  } catch (err: unknown) {
    const message = (err as { response?: { data?: { message?: string } } }).response?.data?.message;
    error.value = message || 'Не удалось отправить рассылку';
  } finally {
    sending.value = false;
  }
};

watch(concertId, () => {
  confirmSend.value = false;
  sessionId.value = '';
  loadHistory();
});

onMounted(reload);
</script>

<style scoped>
.mailings { padding: 24px 28px 40px; }
.mailings__header { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: 16px; margin-bottom: 18px; }
.mailings__header h1 { margin: 0 0 6px; font-size: 1.7rem; }
.mailings__header p { max-width: 680px; margin: 0; color: #6d716a; }
.mailings-btn { display: inline-flex; align-items: center; justify-content: center; gap: 7px; min-height: 42px; padding: 0 16px; border: 1px solid transparent; border-radius: 12px; font-size: 0.88rem; font-weight: 600; cursor: pointer; }
.mailings-btn--primary { background: #141414; color: #fff; }
.mailings-btn--primary:hover:not(:disabled) { background: #dbff06; color: #000; }
.mailings-btn--ghost { border-color: #dedfd9; background: #fff; color: #141414; }
.mailings-btn--ghost:hover:not(:disabled) { border-color: #dbff06; background: #dbff06; }
.mailings-btn:disabled { opacity: 0.45; cursor: not-allowed; }
.mailings-form, .mailings-history, .mailings-confirm { margin-bottom: 16px; padding: 18px; border: 1px solid #e5e6e0; border-radius: 18px; background: #fff; }
.mailings-form__grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 12px; }
.mailings-form label, .mailings-preview label { display: flex; flex-direction: column; gap: 6px; margin-top: 12px; font-size: 0.86rem; font-weight: 600; }
.mailings-form select, .mailings-form input, .mailings-form textarea { min-height: 42px; padding: 8px 12px; border: 1px solid #dedfd9; border-radius: 12px; font-weight: 400; }
.mailings-form textarea { min-height: 180px; resize: vertical; }
.mailings-form small { color: #6d716a; font-weight: 400; }
.mailings-metrics { display: grid; grid-template-columns: 180px 1fr; gap: 12px; margin-top: 16px; }
.mailings-metrics article { padding: 14px; border-radius: 14px; background: #f6f7f1; }
.mailings-metrics span { color: #6d716a; font-size: 0.8rem; font-weight: 600; }
.mailings-metrics strong { display: block; margin-top: 4px; }
.mailings-recipients { margin-top: 16px; }
.mailings-recipients h2, .mailings-history h2 { margin: 0 0 10px; font-size: 1.05rem; }
.mailings-recipients ul { display: grid; gap: 8px; margin: 0; padding: 0; list-style: none; max-height: 240px; overflow: auto; }
.mailings-recipients li { display: flex; justify-content: space-between; gap: 12px; padding: 8px 0; border-bottom: 1px solid #ecece6; }
.mailings-recipients span, .mailings-history__row span { color: #6d716a; }
.mailings-form__actions { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 14px; }
.mailings-history__row { display: grid; grid-template-columns: 1fr auto auto; gap: 12px; align-items: center; padding: 12px 0; border-top: 1px solid #ecece6; }
.mailings-status { display: inline-flex; padding: 4px 10px; border-radius: 999px; background: #e3f6e9; color: #1d6b3c; font-weight: 700; }
.mailings-status--partial { background: #fff4d6; color: #8a5a00; }
.mailings-status--failed { background: #fde7e5; color: #a3261d; }
.mailings-alert { margin: 0 0 14px; padding: 12px 16px; border-radius: 14px; background: #f7fbd9; color: #2f3b08; }
.mailings-alert--error { border: 1px solid #f1c4c0; background: #fff4f3; color: #9f231b; }
.is-spinning { animation: mailings-spin 0.8s linear infinite; }
@keyframes mailings-spin { to { transform: rotate(360deg); } }
@media (max-width: 900px) {
  .mailings { padding: 18px 14px 36px; }
  .mailings-form__grid, .mailings-metrics, .mailings-history__row, .mailings-recipients li { grid-template-columns: 1fr; display: grid; }
}
</style>
