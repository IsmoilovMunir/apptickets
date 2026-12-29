<template>
  <div class="concert-page" :class="{ 'concert-page--widget': isWidget }">
    <div v-if="loading" class="concert-page__content container py-5 text-center">
      <div class="spinner-border" role="status">
        <span class="visually-hidden">Загрузка...</span>
      </div>
    </div>

    <div v-else-if="error" class="concert-page__content container py-5">
      <div class="alert alert-danger" role="alert">
        {{ error }}
      </div>
    </div>

    <div v-else-if="concert" class="concert-page__content landing-page">
      <div class="concert-page__card-wrapper">
        <RouterLink v-if="!isWidget" to="/" class="concert-page__close" aria-label="К списку концертов">
          <i class="bi bi-x-lg"></i>
        </RouterLink>
        <ConcertDetailCard
          :concert="concert"
          :sessions="sessions"
          :selected-session-id="selectedSessionId"
          :as-modal="false"
          :hide-map="showModal"
          @buy="openModal"
          @select-session="selectSession"
        />
      </div>

      <!-- Simple mode: категории + количество -->
      <SimpleTicketSelector
        v-if="concert.simpleMode && showModal"
        :open="showModal"
        :concert-id="concert.id"
        :session-id="selectedSessionId"
        :concert-slug="concert.slug"
        @close="closeModal"
      />
      <!-- Seat Map Modal (схема зала) -->
      <SeatMapModal
        v-else-if="showModal"
        :open="showModal"
        :concert-id="concert.id"
        :session-id="selectedSessionId"
        :scheme-url="concert.salesSchemeUrl"
        :concert-title="concert.title"
        :concert-date="selectedSession?.startsAt || concert.concertDate"
        :venue="concert.venue"
        @close="closeModal"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, onMounted, onUnmounted, watch, nextTick } from 'vue';
import { useRoute, RouterLink } from 'vue-router';
import type { Concert, ConcertSession } from '../types';
import { fetchConcertBySlug } from '../services/api';
import { loadPublicSessions } from '../services/sessions';
import ConcertDetailCard from '../components/ConcertDetailCard.vue';
import SeatMapModal from '../components/SeatMapModal.vue';
import SimpleTicketSelector from '../components/SimpleTicketSelector.vue';

const route = useRoute();
const isWidget = computed(() => route.meta.widget === true);
const concert = ref<Concert | null>(null);
let heightObserver: ResizeObserver | null = null;

const notifyWidgetHeight = () => {
  if (!isWidget.value || window.parent === window) return;
  const page = document.querySelector('.concert-page');
  let height = page ? Math.ceil(page.getBoundingClientRect().height) : 720;
  if (showModal.value) {
    const modal = document.querySelector('.modal-backdrop-custom, .modal-panel');
    const modalHeight = modal ? Math.ceil(modal.getBoundingClientRect().height) : window.innerHeight;
    height = Math.max(height, modalHeight, 860);
  }
  window.parent.postMessage({
    type: 'appticket-widget-height',
    height
  }, '*');
};
const sessions = ref<ConcertSession[]>([]);
const selectedSessionId = ref<number | null>(null);
const selectedSession = computed(() =>
  sessions.value.find((session) => session.id === selectedSessionId.value) || sessions.value[0] || null
);

const loading = ref(false);
const error = ref<string | null>(null);
const showModal = ref(false);

const loadConcert = async () => {
  const slug = route.params.slug as string;
  if (!slug) {
    error.value = 'Slug не указан';
    return;
  }

  loading.value = true;
  error.value = null;
  concert.value = null; // Очищаем старый концерт перед загрузкой нового

  try {
    console.log('Loading concert with slug:', slug);
    const loadedConcert = await fetchConcertBySlug(slug);
    console.log('Loaded concert:', loadedConcert);
    concert.value = loadedConcert;
    sessions.value = await loadPublicSessions(loadedConcert);
    selectedSessionId.value = sessions.value[0]?.id || null;
    void nextTick(notifyWidgetHeight);
  } catch (err) {
    error.value = 'Концерт не найден';
    console.error('Failed to load concert:', err);
  } finally {
    loading.value = false;
  }
};

const openModal = () => {
  const selected = sessions.value.find((session) => session.id === selectedSessionId.value) || sessions.value[0];
  if (selected && !selected.salesOpen) return;
  showModal.value = true;
  void nextTick(notifyWidgetHeight);
};

const selectSession = (sessionId: number) => {
  selectedSessionId.value = sessionId;
};

const closeModal = () => {
  showModal.value = false;
  void nextTick(notifyWidgetHeight);
};

onMounted(() => {
  loadConcert();
  if (isWidget.value) {
    heightObserver = new ResizeObserver(() => notifyWidgetHeight());
    const page = document.querySelector('.concert-page');
    if (page) heightObserver.observe(page);
    void nextTick(notifyWidgetHeight);
  }
});

onUnmounted(() => {
  heightObserver?.disconnect();
});

// Перезагружаем концерт при изменении slug или полного пути
watch(
  () => [route.params.slug, route.fullPath],
  () => {
    loadConcert();
  },
  { immediate: false }
);

// Открыть модалку покупки при переходе по ?buy=1
watch(
  () => [route.query.buy, concert.value],
  ([buy, c]) => {
    if (buy === '1' && c) openModal();
  },
  { immediate: true }
);

watch(showModal, () => {
  void nextTick(notifyWidgetHeight);
});
</script>

<style scoped>
.concert-page {
  padding: 28px 16px 56px;
}

.concert-page--widget {
  padding: 12px;
  background: transparent;
}

.concert-page--widget .concert-page__content {
  box-shadow: none;
}

.concert-page__content {
  position: relative;
  background: #fff;
  border-radius: 24px;
  max-width: 760px;
  width: 100%;
  margin: 0 auto;
  overflow: hidden;
  box-shadow: 0 18px 50px rgba(17, 17, 17, 0.12);
}

.concert-page__card-wrapper {
  position: relative;
}

.concert-page__close {
  position: absolute;
  top: 14px;
  right: 14px;
  width: 40px;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #fff;
  color: #111;
  border-radius: 50%;
  text-decoration: none;
  font-size: 1.05rem;
  z-index: 3;
  box-shadow: 0 6px 18px rgba(0, 0, 0, 0.16);
}

.concert-page__close:hover {
  background: #111;
  color: #fff;
}
</style>
