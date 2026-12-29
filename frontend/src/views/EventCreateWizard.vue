<template>
  <section class="wizard">
    <RouterLink to="/admin/concerts" class="wizard-back">
      <i class="bi bi-arrow-left"></i>
      К мероприятиям
    </RouterLink>

    <header class="wizard__header">
      <div>
        <p class="wizard__eyebrow">{{ !eventId ? 'Новое мероприятие' : published ? 'Создание по шагам' : 'Черновик мероприятия' }}</p>
        <h1>{{ form.title || 'Создание мероприятия' }}</h1>
        <p v-if="eventId && published">Каждый шаг сохраняется. Мероприятие опубликовано, изменения сохраняются на странице мероприятия.</p>
        <p v-else>Каждый шаг сохраняется. Мероприятие остаётся черновиком, пока вы не опубликуете его на последнем шаге.</p>
      </div>
      <span v-if="eventId" class="wizard__draft">
        <i class="bi" :class="published ? 'bi-broadcast' : 'bi-pencil-square'"></i>
        {{ published ? 'Опубликовано' : 'Черновик, скрыто с сайта' }}
      </span>
    </header>

    <ol class="wizard-steps" aria-label="Шаги создания мероприятия">
      <li v-for="(step, index) in steps" :key="step.key">
        <button
          type="button"
          class="wizard-steps__item"
          :class="{ 'is-active': currentStep === index + 1, 'is-done': index + 1 < currentStep }"
          :disabled="!eventId && index > 0"
          :aria-current="currentStep === index + 1 ? 'step' : undefined"
          @click="goToStep(index + 1)"
        >
          <span class="wizard-steps__number">
            <i v-if="index + 1 < currentStep" class="bi bi-check-lg"></i>
            <template v-else>{{ index + 1 }}</template>
          </span>
          <span class="wizard-steps__text">
            <strong>{{ step.title }}</strong>
            <small>{{ step.hint }}</small>
          </span>
        </button>
      </li>
    </ol>

    <div v-if="loading" class="wizard-card wizard-loading">
      <span class="spinner-border spinner-border-sm"></span>
      Загружаем мероприятие…
    </div>

    <div v-else-if="loadError" class="wizard-card wizard-loading">
      <p>{{ loadError }}</p>
      <RouterLink to="/admin/concerts" class="wizard-btn wizard-btn--primary">К списку мероприятий</RouterLink>
    </div>

    <template v-else>
      <div v-if="error" class="wizard-alert wizard-alert--error">
        <i class="bi bi-exclamation-triangle"></i>
        <span>{{ error }}</span>
      </div>
      <div v-if="notice" class="wizard-alert wizard-alert--success">
        <i class="bi bi-check-circle"></i>
        <span>{{ notice }}</span>
      </div>

      <section v-if="currentStep === 1" class="wizard-card">
        <div class="wizard-card__head">
          <h2>О мероприятии</h2>
          <p>Название, описание, дата, площадка и афиша, которые увидят покупатели.</p>
        </div>
        <div class="wizard-grid">
          <label class="wizard-field wizard-field--wide">
            <span>Название мероприятия *</span>
            <input v-model="form.title" type="text" placeholder="Например, Новогодний банкет" @input="updateSlug" />
          </label>
          <label class="wizard-field wizard-field--wide">
            <span>Адрес страницы *</span>
            <input v-model="form.slug" type="text" placeholder="novogodniy-banket" @input="slugEdited = true" />
            <small>Страница на сайте: /{{ form.slug || 'адрес-страницы' }}. Латинские буквы, цифры и дефисы.</small>
          </label>
          <label class="wizard-field wizard-field--wide">
            <span>Описание</span>
            <textarea v-model="form.description" rows="4" placeholder="Расскажите о программе, гостях и особенностях мероприятия"></textarea>
          </label>
          <label class="wizard-field">
            <span>Дата и время мероприятия *</span>
            <input v-model="form.concertDate" type="datetime-local" />
          </label>
          <label class="wizard-field">
            <span>Начало события</span>
            <input v-model="form.eventStartTime" type="datetime-local" />
          </label>
          <label class="wizard-field">
            <span>Запуск гостей</span>
            <input v-model="form.guestStartTime" type="datetime-local" />
          </label>
          <div class="wizard-field wizard-field--wide">
            <VenuePicker v-model="form.venueId" :match-name="form.venue" @apply="applyVenue" />
          </div>
          <label class="wizard-field">
            <span>Место проведения</span>
            <input v-model="form.venue" type="text" placeholder="Название площадки" />
          </label>
          <label class="wizard-field">
            <span>Город / адрес</span>
            <input v-model="form.city" type="text" placeholder="Город, улица, дом" />
          </label>
          <div class="wizard-field">
            <span>Координаты для карты</span>
            <div class="wizard-coords">
              <input v-model.number="form.venueLat" type="number" step="any" placeholder="Широта" aria-label="Широта" />
              <input v-model.number="form.venueLon" type="number" step="any" placeholder="Долгота" aria-label="Долгота" />
            </div>
          </div>
          <label class="wizard-field">
            <span>Тип мероприятия</span>
            <input v-model="form.eventType" type="text" placeholder="Концерт" />
          </label>
          <label class="wizard-field">
            <span>Возрастное ограничение</span>
            <input v-model="form.ageRestriction" type="text" placeholder="18+" />
          </label>
          <label class="wizard-field">
            <span>Валюта</span>
            <select v-model="form.currency">
              <option value="RUB">RUB</option>
              <option value="USD">USD</option>
              <option value="EUR">EUR</option>
            </select>
          </label>
          <div class="wizard-field wizard-field--wide">
            <span>Афиша</span>
            <div class="wizard-poster">
              <div class="wizard-poster__preview" :style="form.posterUrl ? { backgroundImage: `url('${form.posterUrl}')` } : {}">
                <i v-if="!form.posterUrl" class="bi bi-image"></i>
              </div>
              <div class="wizard-poster__actions">
                <label class="wizard-btn wizard-btn--ghost">
                  <i class="bi bi-upload"></i>
                  {{ form.posterUrl ? 'Заменить афишу' : 'Загрузить афишу' }}
                  <input type="file" accept="image/*" :disabled="posterUploading" @change="uploadPosterFile" />
                </label>
                <button v-if="form.posterUrl" type="button" class="wizard-btn wizard-btn--ghost" @click="form.posterUrl = ''">
                  <i class="bi bi-trash"></i>
                  Удалить
                </button>
                <small v-if="posterUploading">Загрузка афиши…</small>
              </div>
            </div>
          </div>
        </div>
      </section>

      <section v-else-if="currentStep === 2" class="wizard-card">
        <div class="wizard-card__head">
          <h2>Способ продажи</h2>
          <p>Выберите, как покупатели будут выбирать билеты.</p>
        </div>
        <div class="wizard-modes">
          <button type="button" class="wizard-mode" :class="{ 'is-selected': !form.simpleMode }" @click="form.simpleMode = false">
            <span class="wizard-mode__icon"><i class="bi bi-grid-3x3-gap"></i></span>
            <strong>Со схемой зала</strong>
            <span>Покупатель выбирает место на схеме. Цены задаются по зонам, рядам и местам.</span>
            <i class="bi wizard-mode__check" :class="form.simpleMode ? 'bi-circle' : 'bi-check-circle-fill'"></i>
          </button>
          <button type="button" class="wizard-mode" :class="{ 'is-selected': form.simpleMode }" @click="form.simpleMode = true">
            <span class="wizard-mode__icon"><i class="bi bi-ticket-perforated"></i></span>
            <strong>По категориям, без схемы</strong>
            <span>Покупатель выбирает категорию билета и количество. Подходит для танцпола, входа и столов.</span>
            <i class="bi wizard-mode__check" :class="form.simpleMode ? 'bi-check-circle-fill' : 'bi-circle'"></i>
          </button>
        </div>
        <label class="wizard-field wizard-field--wide wizard-telegram">
          <span><i class="bi bi-telegram"></i> Telegram Chat ID менеджеров</span>
          <input v-model="form.telegramManagerChatIds" type="text" placeholder="123456789, 987654321" />
          <small>Необязательно. Через запятую. Менеджеры получают уведомления о бронях этого мероприятия.</small>
        </label>
      </section>

      <section v-else-if="currentStep === 3" class="wizard-card">
        <div class="wizard-card__head">
          <h2>{{ form.simpleMode ? 'Продажа без схемы' : 'Схема зала' }}</h2>
          <p v-if="form.simpleMode">Для продажи по категориям схема зала не нужна. На следующем шаге добавьте категории билетов и цены.</p>
          <p v-else>Выберите схему из библиотеки. Если подходящей схемы нет, отправьте заявку с образцом.</p>
        </div>

        <div v-if="form.simpleMode" class="wizard-note">
          <i class="bi bi-ticket-perforated"></i>
          <div>
            <strong>Выбрана продажа по категориям</strong>
            <p>Схему выбирать не нужно. Перейдите к категориям и ценам.</p>
          </div>
        </div>

        <template v-else>
          <ConcertSchemePicker
            :model-value="form.salesSchemeUrl || ''"
            :concert-id="eventId"
            :pending-scheme="pendingScheme"
            @update:model-value="form.salesSchemeUrl = $event"
            @update:pending-scheme="pendingScheme = $event"
            @assigned="onSchemeAssigned"
          />
          <div class="wizard-request">
            <div>
              <strong>Нет подходящей схемы?</strong>
              <p>Отправьте заявку и приложите образец. После подготовки схема появится в библиотеке.</p>
            </div>
            <button type="button" class="wizard-btn wizard-btn--ghost" @click="requestOpen = true">
              <i class="bi bi-send"></i>
              Запросить новую схему
            </button>
          </div>
        </template>
      </section>

      <section v-else-if="currentStep === 4" class="wizard-card">
        <div class="wizard-card__head">
          <h2>{{ form.simpleMode || !form.salesSchemeUrl ? 'Категории билетов и цены' : 'Цены по зонам, рядам и местам' }}</h2>
          <p v-if="form.simpleMode || !form.salesSchemeUrl">Добавьте категории, количество билетов и цену. Цена действует только для этого мероприятия.</p>
          <p v-else>Задайте цену зоне, ряду или отдельному месту. Для танцпола укажите количество мест и цену. Затем нажмите «Сохранить места и цены».</p>
        </div>

        <EventTicketCategories
          v-if="eventId && (form.simpleMode || !form.salesSchemeUrl)"
          :concert-id="eventId"
          :seats="seats"
          :categories="categories"
          :loading="seatsLoading"
          @changed="loadSeats"
          @categories-changed="loadCategories"
        />

        <SchemeSeatPricing
          v-else-if="eventId && form.salesSchemeUrl"
          :key="pricingKey"
          :concert-id="eventId"
          :categories="categories"
          @saved="loadSeats"
        />
      </section>

      <section v-else class="wizard-review">
        <div class="wizard-review__preview">
          <div class="wizard-card__head">
            <h2>Предварительный вид</h2>
            <p>Так карточка мероприятия выглядит для покупателя.</p>
          </div>
          <div v-if="savedEvent" class="wizard-preview" inert>
            <ConcertDetailCard :concert="previewConcert" :as-modal="false" hide-map />
          </div>
        </div>

        <aside class="wizard-card wizard-review__check">
          <div class="wizard-card__head">
            <h2>Проверка перед публикацией</h2>
            <p>{{ completedChecks }} из {{ checks.length }} пунктов заполнено</p>
          </div>
          <ul class="wizard-checks">
            <li v-for="item in checks" :key="item.label" :class="{ 'is-done': item.done, 'is-required': item.required && !item.done }">
              <i class="bi" :class="item.done ? 'bi-check-circle-fill' : 'bi-circle'"></i>
              <span>
                <strong>{{ item.label }}</strong>
                <small>{{ item.hint }}</small>
              </span>
              <button v-if="!item.done" type="button" @click="goToStep(item.step)">Заполнить</button>
            </li>
          </ul>

          <div class="wizard-publish">
            <p v-if="published">Мероприятие опубликовано и видно покупателям.</p>
            <p v-else-if="blockingChecks.length">Чтобы опубликовать мероприятие, заполните: {{ blockingChecks.map((item) => item.label.toLocaleLowerCase('ru-RU')).join(', ') }}.</p>
            <p v-else>Черновик готов к публикации. Покупатели увидят мероприятие после публикации.</p>
            <div class="wizard-publish__actions">
              <button v-if="!published" type="button" class="wizard-btn wizard-btn--primary" :disabled="saving || blockingChecks.length > 0" @click="publish">
                <i class="bi bi-broadcast"></i>
                Опубликовать
              </button>
              <button type="button" class="wizard-btn wizard-btn--ghost" :disabled="saving" @click="saveDraftAndExit">
                <i class="bi bi-save"></i>
                {{ published ? 'Открыть мероприятие' : 'Сохранить черновик' }}
              </button>
            </div>
          </div>
        </aside>
      </section>

      <footer class="wizard__footer">
        <button v-if="currentStep > 1" type="button" class="wizard-btn wizard-btn--ghost" :disabled="saving" @click="goToStep(currentStep - 1)">
          <i class="bi bi-arrow-left"></i>
          Назад
        </button>
        <span v-else></span>
        <div class="wizard__footer-actions">
          <button v-if="eventId && currentStep < 5" type="button" class="wizard-btn wizard-btn--ghost" :disabled="saving" @click="saveDraftAndExit">
            Сохранить и выйти
          </button>
          <button v-if="currentStep < 5" type="button" class="wizard-btn wizard-btn--primary" :disabled="saving || posterUploading" @click="nextStep">
            <span v-if="saving" class="spinner-border spinner-border-sm"></span>
            {{ currentStep === 1 && !eventId ? 'Сохранить черновик и продолжить' : 'Сохранить и продолжить' }}
            <i class="bi bi-arrow-right"></i>
          </button>
        </div>
      </footer>
    </template>

    <SchemeRequestForm v-if="requestOpen" :concert-id="eventId" @close="requestOpen = false" />
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import ConcertDetailCard from '../components/ConcertDetailCard.vue';
import ConcertSchemePicker from '../components/ConcertSchemePicker.vue';
import EventTicketCategories from '../components/EventTicketCategories.vue';
import SchemeRequestForm from '../components/SchemeRequestForm.vue';
import SchemeSeatPricing from '../components/SchemeSeatPricing.vue';
import VenuePicker from '../components/VenuePicker.vue';
import { applyVenueToPlace } from '../services/venues';
import type { Venue } from '../types';
import {
  assignConcertScheme,
  createConcert,
  fetchAllConcerts,
  fetchSeatCategories,
  fetchSchemeSeatsForPricing,
  updateConcert,
  uploadPoster,
  type HallScheme
} from '../services/api';
import type { Concert, Seat, SeatCategorySummary, UpdateConcertRequest } from '../types';
import { organizerPreview, previewHasEvent, rememberPreviewEvent } from '../utils/organizerPreview';

const route = useRoute();
const router = useRouter();

const steps = [
  { key: 'about', title: 'О мероприятии', hint: 'Описание и афиша' },
  { key: 'mode', title: 'Способ продажи', hint: 'Схема или категории' },
  { key: 'scheme', title: 'Схема', hint: 'Библиотека схем' },
  { key: 'prices', title: 'Цены', hint: 'Зоны и места' },
  { key: 'review', title: 'Публикация', hint: 'Проверка и вид' }
];

const eventId = ref<number | null>(null);
const savedEvent = ref<Concert | null>(null);
const published = ref(false);
const currentStep = ref(1);
const loading = ref(false);
const loadError = ref('');
const saving = ref(false);
const error = ref('');
const notice = ref('');
const posterUploading = ref(false);
const slugEdited = ref(false);
const pendingScheme = ref<HallScheme | null>(null);
const requestOpen = ref(false);
const seats = ref<Seat[]>([]);
const seatsLoading = ref(false);
const categories = ref<SeatCategorySummary[]>([]);
const pricingKey = ref(0);

const form = ref({
  title: '',
  slug: '',
  description: '',
  concertDate: '',
  eventStartTime: '',
  guestStartTime: '',
  venue: '',
  city: '',
  venueId: null as number | null,
  venueLat: null as number | null,
  venueLon: null as number | null,
  currency: 'RUB',
  ageRestriction: '',
  eventType: '',
  posterUrl: '',
  salesSchemeUrl: '',
  simpleMode: false,
  telegramManagerChatIds: ''
});

const transliteration: Record<string, string> = {
  а: 'a', б: 'b', в: 'v', г: 'g', д: 'd', е: 'e', ё: 'e', ж: 'zh', з: 'z', и: 'i', й: 'y',
  к: 'k', л: 'l', м: 'm', н: 'n', о: 'o', п: 'p', р: 'r', с: 's', т: 't', у: 'u', ф: 'f',
  х: 'h', ц: 'ts', ч: 'ch', ш: 'sh', щ: 'sch', ъ: '', ы: 'y', ь: '', э: 'e', ю: 'yu', я: 'ya'
};

const generateSlug = (title: string) =>
  title
    .toLowerCase()
    .split('')
    .map((char) => (char in transliteration ? transliteration[char] : char))
    .join('')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');

const updateSlug = () => {
  if (!slugEdited.value && !eventId.value) form.value.slug = generateSlug(form.value.title);
};

const toLocalInput = (value?: string | null) => {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
};

const toIso = (value: string) => (value ? new Date(value).toISOString() : null);

const fillForm = (event: Concert) => {
  savedEvent.value = event;
  eventId.value = event.id;
  published.value = event.published !== false;
  slugEdited.value = true;
  form.value = {
    title: event.title,
    slug: event.slug,
    description: event.description || '',
    concertDate: toLocalInput(event.concertDate),
    eventStartTime: toLocalInput(event.eventStartTime),
    guestStartTime: toLocalInput(event.guestStartTime),
    venue: event.venue || '',
    city: event.city || '',
    venueId: event.venueId ?? null,
    venueLat: event.venueLat ?? null,
    venueLon: event.venueLon ?? null,
    currency: event.currency || 'RUB',
    ageRestriction: event.ageRestriction || '',
    eventType: event.eventType || '',
    posterUrl: event.posterUrl || '',
    salesSchemeUrl: event.salesSchemeUrl || '',
    simpleMode: !!event.simpleMode,
    telegramManagerChatIds: event.telegramManagerChatIds || ''
  };
};

const applyVenue = (venue: Venue | null) => {
  if (!venue) {
    form.value.venueId = null;
    return;
  }
  Object.assign(form.value, applyVenueToPlace(venue));
};

const payload = (): UpdateConcertRequest => {
  const data: UpdateConcertRequest = {
    title: form.value.title.trim(),
    slug: form.value.slug.trim(),
    description: form.value.description,
    concertDate: toIso(form.value.concertDate),
    eventStartTime: toIso(form.value.eventStartTime),
    guestStartTime: toIso(form.value.guestStartTime),
    venue: form.value.venue,
    city: form.value.city,
    venueId: form.value.venueId && form.value.venueId > 0 ? form.value.venueId : 0,
    venueLat: form.value.venueLat ?? null,
    venueLon: form.value.venueLon ?? null,
    currency: form.value.currency || null,
    ageRestriction: form.value.ageRestriction,
    eventType: form.value.eventType,
    posterUrl: form.value.posterUrl,
    simpleMode: form.value.simpleMode,
    telegramManagerChatIds: form.value.telegramManagerChatIds
  };
  if ((form.value.salesSchemeUrl || '') !== (savedEvent.value?.salesSchemeUrl || '')) {
    data.salesSchemeUrl = form.value.salesSchemeUrl || '';
  }
  return data;
};

const validateStep = (step: number) => {
  if (step === 1) {
    if (!form.value.title.trim()) return 'Укажите название мероприятия';
    if (!form.value.slug.trim()) return 'Укажите адрес страницы';
    if (!/^[a-z0-9-]+$/.test(form.value.slug.trim())) return 'В адресе страницы можно использовать только латинские буквы, цифры и дефисы';
    if (!form.value.concertDate) return 'Укажите дату и время мероприятия';
  }
  return '';
};

const rememberStep = (step: number) => {
  const query: Record<string, string> = { step: String(step) };
  if (eventId.value) query.id = String(eventId.value);
  void router.replace({ path: '/admin/concerts/new', query });
};

const showError = (message: string) => {
  error.value = message;
  window.setTimeout(() => {
    document.querySelector('.wizard-alert--error')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }, 0);
};

const saveCurrent = async () => {
  const message = currentStep.value === 1 ? validateStep(1) : '';
  if (message) {
    showError(message);
    return false;
  }
  saving.value = true;
  error.value = '';
  try {
    const data = payload();
    if (!eventId.value) {
      const created = await createConcert({
        ...data,
        title: data.title || '',
        slug: data.slug || '',
        concertDate: data.concertDate || new Date().toISOString(),
        published: false,
        organizerId: organizerPreview.value?.id || null
      });
      eventId.value = created.id;
      rememberPreviewEvent(created.id);
      try {
        const hidden = created.published === false ? created : await updateConcert(created.id, { published: false });
        fillForm({ ...created, ...hidden, published: false });
      } catch {
        fillForm(created);
        error.value = 'Черновик создан, но скрыть его с сайта не удалось. Проверьте публикацию на последнем шаге.';
      }
    } else {
      if (pendingScheme.value && !form.value.simpleMode) {
        const assignment = await assignConcertScheme(eventId.value, pendingScheme.value.id);
        form.value.salesSchemeUrl = assignment.salesSchemeUrl || form.value.salesSchemeUrl;
        pendingScheme.value = null;
      }
      const updated = await updateConcert(eventId.value, data);
      savedEvent.value = { ...(savedEvent.value || updated), ...updated };
      published.value = updated.published !== false;
      form.value.salesSchemeUrl = updated.salesSchemeUrl || form.value.salesSchemeUrl || '';
    }
    notice.value = published.value ? 'Изменения сохранены' : 'Черновик сохранён';
    window.setTimeout(() => {
      notice.value = '';
    }, 2500);
    return true;
  } catch (err: any) {
    const messageText = err.response?.data?.error || err.response?.data?.message || err.message || '';
    error.value = messageText.includes('already exists')
      ? 'Мероприятие с таким адресом страницы уже есть. Измените адрес страницы.'
      : messageText || 'Не удалось сохранить мероприятие';
    return false;
  } finally {
    saving.value = false;
  }
};

const nextStep = async () => {
  if (!(await saveCurrent())) return;
  const target = Math.min(5, currentStep.value + 1);
  currentStep.value = target;
  rememberStep(target);
  if (target === 4 || target === 5) {
    await loadSeats();
    pricingKey.value += 1;
  }
  window.scrollTo({ top: 0, behavior: 'smooth' });
};

const goToStep = async (step: number) => {
  if (step === currentStep.value) return;
  if (!eventId.value && step > 1) return;
  if (step > currentStep.value && currentStep.value === 1 && !(await saveCurrent())) return;
  if (eventId.value && currentStep.value < 5 && step !== currentStep.value) {
    const saved = await saveCurrent();
    if (!saved && currentStep.value === 1) return;
  }
  currentStep.value = step;
  error.value = '';
  rememberStep(step);
  if (step === 4 || step === 5) {
    await loadSeats();
    pricingKey.value += 1;
  }
  window.scrollTo({ top: 0, behavior: 'smooth' });
};

const loadSeats = async () => {
  if (!eventId.value) return;
  seatsLoading.value = true;
  try {
    seats.value = await fetchSchemeSeatsForPricing(eventId.value);
  } catch {
    seats.value = [];
  } finally {
    seatsLoading.value = false;
  }
};

const loadCategories = async () => {
  try {
    categories.value = await fetchSeatCategories();
  } catch {
    categories.value = [];
  }
};

const uploadPosterFile = async (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  posterUploading.value = true;
  error.value = '';
  try {
    form.value.posterUrl = await uploadPoster(file);
  } catch (err: any) {
    error.value = 'Не удалось загрузить афишу: ' + (err.response?.data?.error || err.message);
  } finally {
    posterUploading.value = false;
    input.value = '';
  }
};

const onSchemeAssigned = async () => {
  if (!eventId.value) return;
  const events = await fetchAllConcerts();
  const event = events.find((item) => item.id === eventId.value);
  if (event) {
    savedEvent.value = event;
    form.value.salesSchemeUrl = event.salesSchemeUrl || form.value.salesSchemeUrl;
  }
  pricingKey.value += 1;
};

const previewConcert = computed<Concert>(() => ({
  ...(savedEvent.value as Concert),
  id: eventId.value || 0,
  title: form.value.title,
  slug: form.value.slug,
  description: form.value.description,
  concertDate: toIso(form.value.concertDate) || '',
  eventStartTime: toIso(form.value.eventStartTime),
  guestStartTime: toIso(form.value.guestStartTime),
  venue: form.value.venue,
  city: form.value.city,
  venueLat: form.value.venueLat,
  venueLon: form.value.venueLon,
  currency: form.value.currency,
  ageRestriction: form.value.ageRestriction,
  eventType: form.value.eventType,
  posterUrl: form.value.posterUrl,
  salesSchemeUrl: form.value.salesSchemeUrl,
  simpleMode: form.value.simpleMode
}));

const plural = (count: number, one: string, few: string, many: string) => {
  const mod10 = count % 10;
  const mod100 = count % 100;
  if (mod10 === 1 && mod100 !== 11) return one;
  if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return few;
  return many;
};

const pricedSeats = computed(() => seats.value.filter((seat) => seat.status !== 'BLOCKED'));
const seatsWithoutPrice = computed(() => pricedSeats.value.filter((seat) => !seat.priceCents || seat.priceCents <= 0).length);

const checks = computed(() => [
  {
    label: 'Название и дата',
    hint: form.value.title && form.value.concertDate ? 'Название и дата указаны' : 'Укажите название и дату',
    done: !!form.value.title.trim() && !!form.value.concertDate,
    required: true,
    step: 1
  },
  {
    label: 'Описание',
    hint: form.value.description.trim() ? 'Описание заполнено' : 'Добавьте описание для покупателей',
    done: !!form.value.description.trim(),
    required: false,
    step: 1
  },
  {
    label: 'Афиша',
    hint: form.value.posterUrl ? 'Афиша загружена' : 'Загрузите афишу',
    done: !!form.value.posterUrl,
    required: false,
    step: 1
  },
  {
    label: 'Площадка',
    hint: form.value.venue ? 'Место проведения указано' : 'Укажите место проведения',
    done: !!form.value.venue.trim(),
    required: false,
    step: 1
  },
  {
    label: 'Схема зала',
    hint: form.value.simpleMode ? 'Продажа по категориям, схема не нужна' : form.value.salesSchemeUrl ? 'Схема выбрана' : 'Выберите схему из библиотеки',
    done: form.value.simpleMode || !!form.value.salesSchemeUrl,
    required: !form.value.simpleMode,
    step: form.value.simpleMode ? 2 : 3
  },
  {
    label: 'Места и цены',
    hint: pricedSeats.value.length
      ? seatsWithoutPrice.value
        ? `Мест без цены: ${seatsWithoutPrice.value}`
        : `${pricedSeats.value.length} ${plural(pricedSeats.value.length, 'место', 'места', 'мест')} с ценами`
      : 'Добавьте места и цены',
    done: pricedSeats.value.length > 0 && seatsWithoutPrice.value === 0,
    required: true,
    step: 4
  }
]);

const completedChecks = computed(() => checks.value.filter((item) => item.done).length);
const blockingChecks = computed(() => checks.value.filter((item) => item.required && !item.done));

const publish = async () => {
  if (!eventId.value || blockingChecks.value.length) return;
  if (!(await saveCurrent())) return;
  saving.value = true;
  try {
    await updateConcert(eventId.value, { published: true });
    published.value = true;
    await router.push(`/admin/concerts/${eventId.value}`);
  } catch (err: any) {
    error.value = err.response?.data?.error || 'Не удалось опубликовать мероприятие';
  } finally {
    saving.value = false;
  }
};

const saveDraftAndExit = async () => {
  if (!(await saveCurrent())) return;
  if (eventId.value) await router.push(`/admin/concerts/${eventId.value}`);
};

watch(
  () => route.query.step,
  (value) => {
    const step = Number(value);
    if (step >= 1 && step <= 5 && eventId.value) currentStep.value = step;
  }
);

onMounted(async () => {
  void loadCategories();
  const id = Number(route.query.id);
  const step = Number(route.query.step);
  if (!id) {
    currentStep.value = 1;
    return;
  }
  if (organizerPreview.value && !previewHasEvent(id)) {
    loadError.value = 'Мероприятие не относится к выбранному организатору.';
    return;
  }
  loading.value = true;
  try {
    const events = await fetchAllConcerts();
    const event = events.find((item) => item.id === id);
    if (!event) {
      loadError.value = 'Мероприятие не найдено или недоступно вашей учётной записи.';
      return;
    }
    fillForm(event);
    currentStep.value = step >= 1 && step <= 5 ? step : 1;
    await loadSeats();
    window.dispatchEvent(new CustomEvent('admin-event-title', { detail: { title: event.title } }));
  } catch {
    loadError.value = 'Не удалось загрузить мероприятие.';
  } finally {
    loading.value = false;
  }
});
</script>

<style scoped>
.wizard {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.wizard-back {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
  color: #5f635c;
  font-size: 0.88rem;
  font-weight: 600;
  text-decoration: none;
}

.wizard__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  margin-bottom: 22px;
  padding: 24px 26px;
  border-radius: 22px;
  background: var(--ink);
  color: #fff;
}

.wizard__header h1 {
  margin: 4px 0 8px;
  color: #fff;
  font-size: clamp(1.45rem, 2.4vw, 2rem);
  font-weight: 700;
}

.wizard__header p {
  margin: 0;
  color: #c7c9c2;
}

.wizard__eyebrow {
  color: var(--lime) !important;
  font-size: 0.76rem;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.wizard__draft {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 7px 12px;
  border-radius: 999px;
  background: #242424;
  color: var(--lime);
  font-size: 0.84rem;
  font-weight: 600;
  white-space: nowrap;
}

.wizard-steps {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 8px;
  margin: 0 0 18px;
  padding: 0;
  list-style: none;
}

.wizard-steps > li {
  display: flex;
}

.wizard-steps__item {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  min-height: 68px;
  padding: 10px 12px;
  border: 1px solid #e3e4de;
  border-radius: 16px;
  background: #fff;
  text-align: left;
}

.wizard-steps__item:disabled {
  opacity: 0.55;
}

.wizard-steps__number {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: #eceee7;
  font-weight: 700;
}

.wizard-steps__text {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.wizard-steps__text strong {
  font-size: 0.9rem;
}

.wizard-steps__text small {
  color: #7a7e76;
  font-size: 0.76rem;
}

.wizard-steps__item.is-active {
  border-color: var(--ink);
  background: var(--ink);
  color: #fff;
}

.wizard-steps__item.is-active .wizard-steps__number {
  background: var(--lime);
  color: #000;
}

.wizard-steps__item.is-active small {
  color: #c7c9c2;
}

.wizard-steps__item.is-done .wizard-steps__number {
  background: var(--lime);
}

.wizard-card {
  padding: 22px 24px;
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  background: #fff;
}

.wizard-card__head {
  margin-bottom: 18px;
}

.wizard-card__head h2,
.wizard-review h2 {
  margin: 0;
  font-size: 1.18rem;
  font-weight: 700;
}

.wizard-card__head p {
  margin: 4px 0 0;
  color: #74786f;
}

.wizard-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.wizard-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 0;
}

.wizard-field--wide {
  grid-column: 1 / -1;
}

.wizard-field > span {
  font-size: 0.88rem;
  font-weight: 600;
}

.wizard-field input,
.wizard-field textarea,
.wizard-field select,
.wizard-coords input {
  width: 100%;
  min-height: 44px;
  padding: 9px 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
  outline: none;
}

.wizard-field input:focus,
.wizard-field textarea:focus,
.wizard-field select:focus,
.wizard-coords input:focus {
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.wizard-field small {
  color: #7a7e76;
}

.wizard-coords {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.wizard-poster {
  display: flex;
  align-items: center;
  gap: 18px;
}

.wizard-poster__preview {
  width: 112px;
  height: 140px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 14px;
  background: #eef0e8 center / cover no-repeat;
  color: #a3a79e;
  font-size: 1.5rem;
}

.wizard-poster__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.wizard-poster__actions input {
  display: none;
}

.wizard-modes {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.wizard-mode {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  padding: 20px;
  border: 1px solid #e1e2dc;
  border-radius: 18px;
  background: #fff;
  text-align: left;
}

.wizard-mode span:not(.wizard-mode__icon) {
  color: #666a62;
}

.wizard-mode.is-selected {
  border-color: #0b0b0b;
  background: #fbfde9;
  box-shadow: 0 0 0 2px var(--lime);
}

.wizard-mode__icon {
  width: 44px;
  height: 44px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 13px;
  background: var(--ink);
  color: var(--lime);
  font-size: 1.2rem;
}

.wizard-mode__check {
  position: absolute;
  top: 18px;
  right: 18px;
  font-size: 1.25rem;
}

.wizard-mode.is-selected .wizard-mode__check {
  color: #0b0b0b;
}

.wizard-telegram {
  margin-top: 20px;
}

.wizard-note,
.wizard-request {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 18px;
  padding: 16px 18px;
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  background: #fafbf6;
}

.wizard-note {
  justify-content: flex-start;
  margin-top: 0;
}

.wizard-note > i {
  font-size: 1.5rem;
}

.wizard-note p,
.wizard-request p {
  margin: 4px 0 0;
  color: #6d716a;
}

.wizard-review {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(300px, 0.85fr);
  gap: 16px;
  align-items: start;
}

.wizard-preview {
  overflow: hidden;
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  background: #fff;
}

.wizard-checks {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}

.wizard-checks li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 11px 0;
  border-bottom: 1px solid #f0f1eb;
}

.wizard-checks li > i {
  color: #b3b6ae;
  font-size: 1.15rem;
}

.wizard-checks li.is-done > i {
  color: #1f7a45;
}

.wizard-checks li.is-required > i {
  color: #a35d00;
}

.wizard-checks span {
  display: flex;
  flex: 1;
  flex-direction: column;
}

.wizard-checks small {
  color: #7a7e76;
}

.wizard-checks button {
  border: 0;
  background: transparent;
  font-size: 0.82rem;
  font-weight: 600;
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
}

.wizard-publish {
  margin-top: 18px;
  padding: 16px;
  border-radius: 16px;
  background: #f6f7f1;
}

.wizard-publish p {
  margin: 0 0 12px;
  color: #555952;
}

.wizard-publish__actions,
.wizard__footer-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.wizard__footer {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 18px;
}

.wizard-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 44px;
  padding: 0 18px;
  border: 1px solid transparent;
  border-radius: 12px;
  font-size: 0.9rem;
  font-weight: 600;
  white-space: nowrap;
  text-decoration: none;
  cursor: pointer;
}

.wizard-btn--primary {
  background: var(--ink);
  color: #fff;
}

.wizard-btn--primary:hover:not(:disabled) {
  background: var(--lime);
  color: #000;
}

.wizard-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
  color: #141414;
}

.wizard-btn--ghost:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.wizard-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.wizard-alert {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
  padding: 12px 16px;
  border-radius: 14px;
}

.wizard-alert--error {
  border: 1px solid #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.wizard-alert--success {
  border: 1px solid #cfe8a1;
  background: #f7fbd9;
  color: #2f3b08;
}

.wizard-loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  min-height: 160px;
}

@media (max-width: 1100px) {
  .wizard-steps {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .wizard-review {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767px) {
  .wizard {
    padding: 18px 14px 36px;
  }

  .wizard__header {
    flex-direction: column;
    align-items: flex-start;
    padding: 18px;
  }

  .wizard-steps {
    grid-template-columns: 1fr 1fr;
  }

  .wizard-steps > li:last-child {
    grid-column: 1 / -1;
  }

  .wizard-steps__text small {
    display: none;
  }

  .wizard-grid,
  .wizard-modes {
    grid-template-columns: 1fr;
  }

  .wizard-card {
    padding: 18px 16px;
  }

  .wizard-request,
  .wizard-poster,
  .wizard__footer {
    flex-direction: column;
    align-items: stretch;
  }

  .wizard__footer-actions,
  .wizard__footer-actions .wizard-btn,
  .wizard-publish__actions .wizard-btn {
    width: 100%;
  }
}
</style>
