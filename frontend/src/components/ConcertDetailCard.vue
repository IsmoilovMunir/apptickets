<template>
  <div class="concert-detail-card" :class="{ 'concert-detail-card--modal': asModal }">
    <div v-if="asModal" class="concert-detail-card__overlay" @click.self="$emit('close')"></div>

    <div class="concert-detail-card__content">
      <button
        v-if="asModal"
        class="concert-detail-card__close"
        @click="$emit('close')"
        aria-label="Закрыть"
      >
        <span></span>
      </button>

      <section class="event">
        <div class="event-hero">
          <img :src="posterImage" :alt="concert.title" class="event-hero__img" />
        </div>

        <div class="event-head">
          <div class="event-pills">
            <span v-if="concert.ageRestriction" class="event-pill">{{ concert.ageRestriction }}</span>
            <span v-if="concert.eventType" class="event-pill event-pill--ghost">{{ concert.eventType }}</span>
          </div>
          <h1 class="event-hero__title">{{ concert.title }}</h1>
        </div>

        <div v-if="sessions.length > 1" class="event-sessions">
          <span>Сеанс</span>
          <div class="event-sessions__list">
            <button
              v-for="session in sessions"
              :key="session.id || session.startsAt"
              type="button"
              class="event-sessions__item"
              :class="{ 'is-active': session.id === selectedSessionId }"
              @click="$emit('selectSession', session.id)"
            >
              {{ sessionChip(session) }}
            </button>
          </div>
        </div>

        <div class="event-facts">
          <div class="event-fact">
            <i class="bi bi-calendar3"></i>
            <div>
              <span>Дата</span>
              <strong>{{ dateLabel }}</strong>
              <small v-if="weekdayLabel">{{ weekdayLabel }}</small>
            </div>
          </div>
          <div class="event-fact">
            <i class="bi bi-clock"></i>
            <div>
              <span>Время</span>
              <strong>{{ timeLabel }}</strong>
              <small v-if="guestLabel">Гости с {{ guestLabel }}</small>
            </div>
          </div>
          <div class="event-fact">
            <i class="bi bi-geo-alt"></i>
            <div>
              <span>Площадка</span>
              <strong>{{ venueLabel }}</strong>
              <small v-if="cityLabel">{{ cityLabel }}</small>
            </div>
          </div>
        </div>

        <div v-if="formattedPrice" class="event-buy">
          <div>
            <span>Стоимость</span>
            <strong>от {{ formattedPrice }}</strong>
          </div>
          <button class="event-buy__btn" type="button" :disabled="selectedSession && !selectedSession.salesOpen" @click="$emit('buy')">
            {{ selectedSession && !selectedSession.salesOpen ? 'Продажа закрыта' : concert.simpleMode ? 'Купить билеты' : 'Выбрать места' }}
          </button>
        </div>

        <div v-if="concert.description" class="event-block">
          <h2>О событии</h2>
          <div class="event-text" v-html="formattedDescription"></div>
        </div>

        <div v-if="addressForMaps || hasCoordinates" class="event-block event-block--place">
          <h2>Как добраться</h2>
          <a
            v-if="addressForMaps"
            :href="yandexMapsUrl"
            target="_blank"
            rel="noopener noreferrer"
            class="event-address"
          >
            <i class="bi bi-geo-alt"></i>
            <span>{{ addressForMaps }}</span>
          </a>
          <div v-if="hasCoordinates && !hideMap" class="event-map">
            <YandexMap
              :lat="concert.venueLat!"
              :lon="concert.venueLon!"
              :address="addressForMaps || undefined"
            />
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { Concert, ConcertSession } from '../types';
import fallbackPoster from '@/assets/post.png';
import YandexMap from './YandexMap.vue';

const props = withDefaults(
  defineProps<{
    concert: Concert;
    sessions?: ConcertSession[];
    selectedSessionId?: number | null;
    asModal?: boolean;
    hideMap?: boolean;
  }>(),
  { sessions: () => [], selectedSessionId: null, asModal: false, hideMap: false }
);

defineEmits<{
  close: [];
  buy: [];
  selectSession: [sessionId: number];
}>();

const posterImage = computed(() => props.concert.posterUrl || fallbackPoster);

const selectedSession = computed(() =>
  props.sessions.find((session) => session.id === props.selectedSessionId) || props.sessions[0] || null
);

const moscowDate = computed(() => {
  const value = selectedSession.value?.startsAt || props.concert.concertDate;
  if (!value) return null;
  const date = new Date(value);
  return isNaN(date.getTime()) ? null : date;
});

const dateLabel = computed(() => {
  const date = moscowDate.value;
  if (!date) return props.concert.concertDate || 'Дата уточняется';
  return date.toLocaleDateString('ru-RU', {
    timeZone: 'Europe/Moscow',
    day: 'numeric',
    month: 'long',
    year: 'numeric'
  });
});

const weekdayLabel = computed(() => {
  const date = moscowDate.value;
  if (!date) return '';
  return date.toLocaleDateString('ru-RU', {
    timeZone: 'Europe/Moscow',
    weekday: 'long'
  });
});

const timeLabel = computed(() => formatClock(selectedSession.value?.startsAt || props.concert.concertDate));

const guestLabel = computed(() => {
  const guest = formatClock(selectedSession.value?.guestStartTime || props.concert.guestStartTime);
  if (!guest || guest === timeLabel.value) return '';
  return guest;
});

const sessionChip = (session: ConcertSession) => {
  const date = new Date(session.startsAt);
  if (Number.isNaN(date.getTime())) return 'Сеанс';
  return date.toLocaleString('ru-RU', {
    timeZone: 'Europe/Moscow',
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit'
  });
};

function formatClock(value?: string | null) {
  if (!value) return '';
  const date = new Date(value);
  if (isNaN(date.getTime())) return '';
  return date.toLocaleTimeString('ru-RU', {
    timeZone: 'Europe/Moscow',
    hour: '2-digit',
    minute: '2-digit'
  });
}

const formattedPrice = computed(() => {
  const cents = props.concert.minTicketPriceCents;
  if (cents == null || cents < 0) return null;
  return `${Math.floor(cents / 100).toLocaleString('ru-RU')} ₽`;
});

const formattedDescription = computed(() => {
  const desc = props.concert.description || '';
  return desc.replace(/\n/g, '<br>');
});

const venueLabel = computed(() => (props.concert.venue || '').trim() || 'Уточняется');

const cityLabel = computed(() => {
  const city = (props.concert.city || '').trim();
  const venue = (props.concert.venue || '').trim();
  if (!city || city.toLowerCase() === venue.toLowerCase()) return '';
  return city;
});

const addressForMaps = computed(() => {
  return (props.concert.city || props.concert.venue || '').trim();
});

const yandexMapsUrl = computed(() => {
  if (!addressForMaps.value) return '#';
  return `https://yandex.ru/maps/?text=${encodeURIComponent(addressForMaps.value)}`;
});

const hasCoordinates = computed(() => {
  const lat = props.concert.venueLat;
  const lon = props.concert.venueLon;
  return lat != null && lon != null && !isNaN(lat) && !isNaN(lon);
});
</script>

<style scoped>
.concert-detail-card {
  position: relative;
  width: 100%;
}

.concert-detail-card--modal {
  position: fixed;
  inset: 0;
  z-index: 9999;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
  overflow-y: auto;
}

.concert-detail-card__overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.6);
  cursor: pointer;
}

.concert-detail-card__content {
  position: relative;
  width: 100%;
  background: transparent;
}

.concert-detail-card--modal .concert-detail-card__content {
  margin: auto;
  max-width: 640px;
  max-height: calc(100vh - 40px);
  overflow-y: auto;
  background: #fff;
  border-radius: 16px;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.25);
}

.concert-detail-card__close {
  position: absolute;
  top: 16px;
  right: 16px;
  width: 44px;
  height: 44px;
  border: none;
  background: rgba(0, 0, 0, 0.5);
  border-radius: 50%;
  cursor: pointer;
  z-index: 10;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: background 0.2s;
}

.concert-detail-card__close:hover {
  background: rgba(0, 0, 0, 0.7);
}

.concert-detail-card__close span {
  position: relative;
  display: block;
  width: 22px;
  height: 2px;
  background: #fff;
  transform: rotate(45deg);
}

.concert-detail-card__close span::after {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  width: 22px;
  height: 2px;
  background: #fff;
  transform: rotate(90deg);
}

.event-hero {
  height: 320px;
  background: #f4f5f2;
  display: flex;
  align-items: center;
  justify-content: center;
}

.event-hero__img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.event-head {
  padding: 20px 24px 0;
}

.event-pills {
  display: flex;
  gap: 8px;
  margin-bottom: 10px;
}

.event-hero__title {
  margin: 0;
  color: #111;
  font-size: clamp(1.8rem, 4vw, 2.4rem);
  line-height: 1.1;
  font-weight: 750;
}

.event-pill {
  display: inline-flex;
  align-items: center;
  padding: 6px 10px;
  border-radius: 999px;
  background: #dbff06;
  color: #111;
  font-size: 0.78rem;
  font-weight: 700;
}

.event-pill--ghost {
  background: #fff;
  color: #111;
  border: 1px solid #e4e4e4;
}

.event-sessions {
  padding: 18px 20px 0;
}

.event-sessions span {
  display: block;
  margin-bottom: 8px;
  color: #6d716a;
  font-size: 0.82rem;
  font-weight: 600;
}

.event-sessions__list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.event-sessions__item {
  min-height: 40px;
  padding: 0 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
  font-weight: 600;
  cursor: pointer;
}

.event-sessions__item.is-active {
  border-color: #141414;
  background: #141414;
  color: #dbff06;
}

.event-facts {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  padding: 18px 20px 0;
}

.event-fact {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 14px;
  border-radius: 14px;
  background: #f6f7f4;
}

.event-fact i {
  color: #111;
  font-size: 1.05rem;
  margin-top: 2px;
}

.event-fact span,
.event-buy span,
.event-block h2 {
  display: block;
  font-size: 0.72rem;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: #777;
  font-weight: 700;
}

.event-fact strong,
.event-buy strong {
  display: block;
  margin-top: 2px;
  color: #161616;
  font-size: 0.98rem;
  line-height: 1.3;
}

.event-fact small {
  display: block;
  margin-top: 2px;
  color: #666;
  font-size: 0.78rem;
}

.event-buy {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin: 16px 20px 0;
  padding: 16px;
  border-radius: 16px;
  background: #111;
  color: #fff;
}

.event-buy span {
  color: rgba(255, 255, 255, 0.62);
}

.event-buy strong {
  color: #fff;
  font-size: 1.35rem;
}

.event-buy__btn {
  border: none;
  border-radius: 12px;
  background: #dbff06;
  color: #111;
  font-weight: 750;
  font-size: 1rem;
  padding: 14px 22px;
  cursor: pointer;
  white-space: nowrap;
}

.event-buy__btn:hover {
  background: #e8ff4d;
}

.event-block {
  padding: 22px 24px 0;
}

.event-block h2 {
  margin: 0 0 10px;
  letter-spacing: 0.04em;
}

.event-text {
  color: #333;
  font-size: 1rem;
  line-height: 1.65;
}

.event-block--place {
  padding-bottom: 24px;
}

.event-address {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: #111;
  font-weight: 650;
  text-decoration: none;
}

.event-address:hover {
  color: #18723f;
}

.event-map {
  margin-top: 14px;
  border-radius: 14px;
  overflow: hidden;
  border: 1px solid #eee;
}

@media (max-width: 700px) {
  .event-hero {
    height: 260px;
  }

  .event-facts {
    grid-template-columns: 1fr;
  }

  .event-buy {
    flex-direction: column;
    align-items: stretch;
  }

  .event-buy__btn {
    width: 100%;
  }
}
</style>
