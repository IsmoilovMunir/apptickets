<template>
  <section class="checkin">
    <header class="checkin__header">
      <div>
        <RouterLink to="/checkin" class="checkin__back">← К сводке</RouterLink>
        <h1>Сканирование билетов</h1>
        <p>Сначала выберите мероприятие и дату, затем наведите камеру на QR-код или введите код билета.</p>
      </div>
    </header>

    <section class="checkin-card checkin-event">
      <label>
        Мероприятие
        <select v-model="selectedConcertId" :disabled="eventsLoading || events.length === 0" @change="onConcertChange">
          <option value="">Выберите мероприятие</option>
          <option v-for="event in events" :key="event.concertId" :value="String(event.concertId)">
            {{ eventLabel(event) }}
          </option>
        </select>
      </label>
      <label v-if="selectedEvent">
        Дата
        <select v-model="selectedSessionKey" :disabled="sessionOptions.length === 0" @change="persistSelection">
          <option value="">Выберите дату</option>
          <option v-for="session in sessionOptions" :key="session.key" :value="session.key">
            {{ formatDate(session.startsAt) }}
          </option>
        </select>
      </label>
      <p v-if="selectedEvent && selectedSession" class="checkin-event__current">
        Сейчас проверяем: {{ selectedEvent.title }} · {{ formatDate(selectedSession.startsAt) }}
      </p>
      <p v-if="eventsError" class="checkin-alert">{{ eventsError }}</p>
      <p v-else-if="!eventsLoading && events.length === 0" class="checkin-alert">Нет мероприятий для проверки билетов.</p>
    </section>

    <div class="checkin-layout">
      <section class="checkin-card">
        <button
          v-if="!isScanning"
          type="button"
          class="checkin-btn checkin-btn--primary checkin-btn--scan"
          :disabled="loading || !canScan"
          @click="startScanning"
        >
          <i class="bi bi-camera"></i>
          Сканировать QR-код
        </button>
        <button
          v-else
          type="button"
          class="checkin-btn checkin-btn--ghost checkin-btn--scan"
          @click="stopScanning"
        >
          <i class="bi bi-camera-video-off"></i>
          Остановить камеру
        </button>

        <div v-if="isScanning" class="camera-preview-container">
          <div class="camera-preview-wrapper">
            <video
              ref="videoElement"
              class="camera-preview-video"
              autoplay
              playsinline
              muted
            ></video>
            <div v-if="!videoReady" class="camera-loading-overlay">
              <div class="spinner-border text-light" role="status">
                <span class="visually-hidden">Загрузка камеры...</span>
              </div>
              <p>Включаем камеру…</p>
            </div>
            <div v-if="videoReady" class="qr-scanner-overlay">
              <div class="qr-scanner-frame"></div>
              <p class="qr-scanner-hint">Наведите камеру на QR-код билета</p>
            </div>
          </div>
          <canvas ref="canvasElement" class="checkin-canvas"></canvas>
          <p v-if="scanningError" class="checkin-alert">{{ scanningError }}</p>
        </div>

        <form class="checkin-form" @submit.prevent="previewTicket">
          <label>
            Код билета
            <textarea v-model="token" rows="3" placeholder="Вставьте код, если камера недоступна" required />
          </label>
          <button class="checkin-btn checkin-btn--primary" :disabled="loading || !canScan">
            {{ loading ? 'Проверяем…' : 'Проверить' }}
          </button>
        </form>
        <p v-if="error" class="checkin-alert">{{ error }}</p>
      </section>

      <section class="checkin-result" :class="resultTone">
        <p class="checkin-result__label">Результат</p>
        <template v-if="result">
          <strong>{{ resultText }}</strong>
          <span v-if="result.buyerName">{{ result.buyerName }}</span>
          <span v-if="result.concertTitle">{{ result.concertTitle }}<template v-if="result.sessionStartsAt"> · {{ formatDate(result.sessionStartsAt) }}</template></span>
          <span v-if="result.seat">Место: {{ seatLabel }}</span>
          <span v-if="result.checkedInAt">Время отметки: {{ formatDate(result.checkedInAt) }}</span>
          <span v-if="result.message">{{ result.message }}</span>
        </template>
        <template v-else>
          <strong>Ожидает проверки</strong>
          <span>После сканирования здесь будет крупный статус билета.</span>
        </template>
      </section>
    </div>

    <div v-if="showConfirmationModal" class="checkin-modal" @click.self="cancelCheckIn">
      <div class="checkin-modal__card" :class="previewResult?.result === 'DUPLICATE' ? 'is-used' : 'is-valid'">
        <p class="checkin-result__label">{{ previewResult?.result === 'DUPLICATE' ? 'Билет уже использован' : 'Билет действителен' }}</p>
        <strong>{{ previewResult?.buyerName || 'Гость' }}</strong>
        <span v-if="previewResult?.concertTitle">{{ previewResult.concertTitle }}<template v-if="previewResult.sessionStartsAt"> · {{ formatDate(previewResult.sessionStartsAt) }}</template></span>
        <span v-if="previewResult?.seat">{{ formatSeatPlace(previewResult.seat) }}</span>
        <span v-if="previewResult?.result === 'DUPLICATE' && previewResult.checkedInAt">
          Уже отмечен {{ formatDate(previewResult.checkedInAt) }}
        </span>
        <div class="checkin-modal__actions">
          <button type="button" class="checkin-btn checkin-btn--ghost" :disabled="loading" @click="cancelCheckIn">
            Не пропускать
          </button>
          <button type="button" class="checkin-btn checkin-btn--primary" :disabled="loading" @click="confirmCheckIn">
            {{ previewResult?.result === 'DUPLICATE' ? 'Понятно' : 'Пропустить' }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="showSuccessModal" class="checkin-modal" @click.self="closeSuccessModal">
      <div class="checkin-modal__card is-valid">
        <p class="checkin-result__label">Билет действителен</p>
        <strong>{{ result?.buyerName || previewResult?.buyerName || 'Гость пропущен' }}</strong>
        <span>Гость отмечен на входе.</span>
        <button type="button" class="checkin-btn checkin-btn--primary" @click="closeSuccessModal">
          Следующий билет
        </button>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { ref, computed, onUnmounted, onMounted, nextTick } from 'vue';
import { RouterLink } from 'vue-router';
import { apiClient } from '../services/api';
import jsQR from 'jsqr';
import { formatSeatPlace } from '../utils/seatLabel';

interface CheckinResponse {
  result: 'APPROVED' | 'DUPLICATE' | 'INVALID';
  buyerName: string;
  seat: { tableNumber: number; chairNumber: number; categoryName: string } | null;
  checkedInAt: string | null;
  concertTitle?: string | null;
  sessionStartsAt?: string | null;
  message?: string | null;
}

interface CheckinSession {
  sessionId: number | null;
  startsAt: string | null;
  guestStartTime: string | null;
}

interface CheckinEvent {
  concertId: number;
  title: string;
  organizerName?: string | null;
  sessions: CheckinSession[];
}

const token = ref('');
const loading = ref(false);
const error = ref('');
const events = ref<CheckinEvent[]>([]);
const eventsLoading = ref(false);
const eventsError = ref('');
const selectedConcertId = ref('');
const selectedSessionKey = ref('');
const result = ref<CheckinResponse | null>(null);
const isScanning = ref(false);
const scanningError = ref('');
const videoReady = ref(false);
const videoElement = ref<HTMLVideoElement | null>(null);
const canvasElement = ref<HTMLCanvasElement | null>(null);
const showConfirmationModal = ref(false);
const showSuccessModal = ref(false);
const previewResult = ref<CheckinResponse | null>(null);

let stream: MediaStream | null = null;
let scanInterval: number | null = null;

onMounted(() => {
  loadEvents();
});

onUnmounted(() => {
  stopScanning();
});

const startScanning = async () => {
  try {
    scanningError.value = '';
    
    // Проверяем поддержку getUserMedia
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
      scanningError.value = 'Ваш браузер не поддерживает доступ к камере';
      return;
    }

    // Сначала показываем элемент в DOM
    isScanning.value = true;
    
    // Ждем, пока DOM обновится и элемент появится
    await nextTick();
    
    // Проверяем, что элемент существует
    if (!videoElement.value) {
      scanningError.value = 'Ошибка инициализации видео элемента';
      isScanning.value = false;
      return;
    }

    // Запрашиваем доступ к камере
    // Сначала пробуем заднюю камеру (для мобильных)
    let videoConstraints: MediaTrackConstraints = {
      facingMode: 'environment',
      width: { ideal: 1280 },
      height: { ideal: 720 }
    };

    try {
      stream = await navigator.mediaDevices.getUserMedia({
        video: videoConstraints
      });
    } catch (err) {
      // Если не получилось с задней камерой, пробуем любую доступную
      console.log('Не удалось получить доступ к задней камере, пробуем любую доступную');
      videoConstraints = {
        width: { ideal: 1280 },
        height: { ideal: 720 }
      };
      stream = await navigator.mediaDevices.getUserMedia({
        video: videoConstraints
      });
    }

    // Устанавливаем поток в видео элемент
    const video = videoElement.value;
    if (!video) {
      scanningError.value = 'Видео элемент не найден';
      isScanning.value = false;
      return;
    }

    console.log('Устанавливаем поток в видео элемент');
    console.log('Поток активен:', stream.active);
    console.log('Треки:', stream.getTracks().map(t => ({ 
      kind: t.kind, 
      enabled: t.enabled, 
      readyState: t.readyState,
      muted: t.muted,
      settings: t.getSettings()
    })));
    
    // Убеждаемся, что треки активны
    stream.getTracks().forEach(track => {
      if (!track.enabled) {
        console.log('Включаем трек:', track.kind);
        track.enabled = true;
      }
      if (track.muted) {
        console.log('Трек приглушен:', track.kind);
      }
    });
    
    // Проверяем, что поток действительно активен
    if (!stream.active) {
      scanningError.value = 'Поток камеры не активен';
      isScanning.value = false;
      return;
    }
    
    video.srcObject = stream;
    console.log('Поток установлен в видео элемент, srcObject:', video.srcObject);
    
    // Убеждаемся, что видео элемент настроен правильно
    video.setAttribute('playsinline', '');
    video.setAttribute('webkit-playsinline', '');
    video.muted = true; // Явно устанавливаем muted для autoplay
    
    // Настраиваем обработчики событий
    const handleLoadedMetadata = () => {
      console.log('Метаданные видео загружены');
      if (video) {
        video.play()
          .then(() => {
            console.log('Видео начало воспроизводиться');
            videoReady.value = true;
            startQRScanning();
          })
          .catch((err) => {
            console.error('Ошибка воспроизведения видео:', err);
            scanningError.value = 'Не удалось запустить камеру';
            stopScanning();
          });
      }
    };

    const handlePlay = () => {
      console.log('Видео воспроизводится');
      console.log('Размеры видео:', video.videoWidth, 'x', video.videoHeight);
      videoReady.value = true;
    };

    const handlePlaying = () => {
      console.log('Видео играет');
      videoReady.value = true;
    };

    const handleError = (e: Event) => {
      console.error('Ошибка видео элемента:', e);
      const videoError = video.error;
      if (videoError) {
        console.error('Код ошибки видео:', videoError.code, 'Сообщение:', videoError.message);
      }
      scanningError.value = 'Ошибка при загрузке видео потока';
      stopScanning();
    };

    video.addEventListener('loadedmetadata', handleLoadedMetadata, { once: true });
    video.addEventListener('play', handlePlay, { once: true });
    video.addEventListener('playing', handlePlaying, { once: true });
    video.addEventListener('error', handleError);
    
    // Пытаемся запустить воспроизведение сразу
    let tryCount = 0;
    const maxTries = 50; // Максимум 5 секунд ожидания
    
    const tryPlay = () => {
      tryCount++;
      if (video.readyState >= 1) {
        console.log('Пытаемся запустить видео программно, readyState:', video.readyState);
        video.play()
          .then(() => {
            console.log('Видео запущено программно');
            videoReady.value = true;
            if (!scanInterval) {
              startQRScanning();
            }
          })
          .catch((err) => {
            console.error('Ошибка программного запуска видео:', err);
            // Пробуем еще раз через небольшую задержку
            if (tryCount < maxTries) {
              setTimeout(() => {
                if (video.paused && isScanning.value) {
                  video.play().catch(console.error);
                }
              }, 200);
            } else {
              scanningError.value = 'Не удалось запустить видео поток. Проверьте, что камера доступна.';
            }
          });
      } else if (tryCount < maxTries) {
        // Если видео еще не готово, ждем еще
        setTimeout(tryPlay, 100);
      } else {
        scanningError.value = 'Видео поток не загружается. Проверьте подключение камеры.';
        console.error('Видео не загрузилось после', maxTries * 100, 'мс');
      }
    };
    
    setTimeout(tryPlay, 100);
  } catch (err: unknown) {
    console.error('Ошибка доступа к камере:', err);
    if (err instanceof Error) {
      if (err.name === 'NotAllowedError' || err.name === 'PermissionDeniedError') {
        scanningError.value = 'Доступ к камере запрещен. Разрешите доступ к камере в настройках браузера.';
      } else if (err.name === 'NotFoundError' || err.name === 'DevicesNotFoundError') {
        scanningError.value = 'Камера не найдена. Убедитесь, что камера подключена и доступна.';
      } else if (err.name === 'NotReadableError' || err.name === 'TrackStartError') {
        scanningError.value = 'Камера уже используется другим приложением.';
      } else {
        scanningError.value = `Ошибка доступа к камере: ${err.message}`;
      }
    } else {
      scanningError.value = 'Не удалось получить доступ к камере. Проверьте разрешения браузера.';
    }
    isScanning.value = false;
  }
};

const stopScanning = () => {
  if (scanInterval !== null) {
    cancelAnimationFrame(scanInterval);
    scanInterval = null;
  }
  
  if (stream) {
    stream.getTracks().forEach(track => track.stop());
    stream = null;
  }
  
  if (videoElement.value) {
    // Останавливаем видео
    videoElement.value.pause();
    videoElement.value.srcObject = null;
    videoElement.value.load(); // Сбрасываем видео элемент
  }
  
  isScanning.value = false;
  videoReady.value = false;
  scanningError.value = '';
};

const startQRScanning = () => {
  if (!videoElement.value || !canvasElement.value) return;

  const video = videoElement.value;
  const canvas = canvasElement.value;
  const context = canvas.getContext('2d');

  if (!context) return;

  const scan = () => {
    if (!video || !canvas || !context || !isScanning.value) return;

    if (video.readyState === video.HAVE_ENOUGH_DATA) {
      canvas.width = video.videoWidth;
      canvas.height = video.videoHeight;
      context.drawImage(video, 0, 0, canvas.width, canvas.height);

      const imageData = context.getImageData(0, 0, canvas.width, canvas.height);
      const code = jsQR(imageData.data, imageData.width, imageData.height);

      if (code) {
        // QR-код найден!
        token.value = code.data;
        stopScanning();
        // Предварительно проверяем билет
        previewTicket();
      }
    }

    if (isScanning.value) {
      scanInterval = requestAnimationFrame(scan);
    }
  };

  scan();
};

const checkinError = (err: unknown, fallback: string) => {
  const response = (err as { response?: { status?: number; data?: { message?: string } } })?.response;
  if (response?.status === 401 || response?.status === 403) {
    return 'Нет доступа к проверке билета';
  }
  if (response?.data?.message === 'Ticket not found') {
    return 'Билет не найден';
  }
  return response?.data?.message || fallback;
};

const moscowDay = (value: string | null) => {
  if (!value) return '';
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Europe/Moscow',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit'
  }).format(new Date(value));
};

const sessionKey = (concertId: number, session: CheckinSession) =>
  `${concertId}:${session.sessionId ?? 'none'}:${session.startsAt ?? ''}`;

const eventLabel = (event: CheckinEvent) =>
  event.organizerName ? `${event.title} · ${event.organizerName}` : event.title;

const selectedEvent = computed(() => events.value.find((event) => String(event.concertId) === selectedConcertId.value) || null);

const sessionOptions = computed(() => {
  if (!selectedEvent.value) return [];
  return selectedEvent.value.sessions.map((session) => ({
    ...session,
    key: sessionKey(selectedEvent.value!.concertId, session)
  }));
});

const selectedSession = computed(() => sessionOptions.value.find((session) => session.key === selectedSessionKey.value) || null);

const canScan = computed(() => !!selectedEvent.value && !!selectedSession.value);

const persistSelection = () => {
  if (!selectedConcertId.value || !selectedSessionKey.value) return;
  sessionStorage.setItem('checkin-concert', selectedConcertId.value);
  sessionStorage.setItem('checkin-session', selectedSessionKey.value);
};

const onConcertChange = () => {
  selectedSessionKey.value = sessionOptions.value.length === 1 ? sessionOptions.value[0].key : '';
  persistSelection();
};

const applyDefaultSelection = () => {
  const savedConcert = sessionStorage.getItem('checkin-concert') || '';
  const savedSession = sessionStorage.getItem('checkin-session') || '';
  if (savedConcert && events.value.some((event) => String(event.concertId) === savedConcert)) {
    selectedConcertId.value = savedConcert;
    const keys = sessionOptions.value.map((session) => session.key);
    if (savedSession && keys.includes(savedSession)) {
      selectedSessionKey.value = savedSession;
      return;
    }
  }

  const today = moscowDay(new Date().toISOString());
  const todays = events.value.flatMap((event) =>
    event.sessions
      .filter((session) => moscowDay(session.startsAt) === today)
      .map((session) => ({ concertId: String(event.concertId), key: sessionKey(event.concertId, session) }))
  );
  if (todays.length === 1) {
    selectedConcertId.value = todays[0].concertId;
    selectedSessionKey.value = todays[0].key;
    persistSelection();
    return;
  }
  if (events.value.length === 1 && events.value[0].sessions.length === 1) {
    selectedConcertId.value = String(events.value[0].concertId);
    selectedSessionKey.value = sessionKey(events.value[0].concertId, events.value[0].sessions[0]);
    persistSelection();
  }
};

const loadEvents = async () => {
  eventsLoading.value = true;
  eventsError.value = '';
  try {
    const { data } = await apiClient.get<CheckinEvent[]>('/checkin/events');
    events.value = Array.isArray(data) ? data : [];
    applyDefaultSelection();
  } catch (err: unknown) {
    eventsError.value = checkinError(err, 'Не удалось загрузить мероприятия');
  } finally {
    eventsLoading.value = false;
  }
};

const previewTicket = async () => {
  if (!canScan.value || !selectedEvent.value || !selectedSession.value) {
    error.value = 'Сначала выберите мероприятие и дату';
    return;
  }
  persistSelection();
  if (!token.value || !token.value.trim()) {
    error.value = 'Введите токен билета';
    return;
  }

  loading.value = true;
  error.value = '';
  previewResult.value = null;
  result.value = null;
  
  try {
    const { data } = await apiClient.post<CheckinResponse>('/checkin/preview', {
      ticketToken: token.value.trim(),
      concertId: selectedEvent.value.concertId,
      sessionId: selectedSession.value.sessionId
    });
    previewResult.value = data;
    
    // Всегда показываем модальное окно для APPROVED и DUPLICATE
    if (data.result === 'APPROVED' || data.result === 'DUPLICATE') {
      await nextTick();
      showConfirmationModal.value = true;
    } else {
      error.value = data.message || 'Билет недействителен';
      result.value = data;
    }
  } catch (err: unknown) {
    error.value = checkinError(err, 'Не удалось проверить билет');
    console.error('Ошибка предварительной проверки:', err);
    if (err instanceof Error) {
      console.error('Детали ошибки:', err.message);
    }
  } finally {
    loading.value = false;
  }
};

const confirmCheckIn = async () => {
  // Если билет уже использован (DUPLICATE), просто закрываем модальное окно и показываем информацию
  if (previewResult.value?.result === 'DUPLICATE') {
    showConfirmationModal.value = false;
    result.value = previewResult.value;
    // Очищаем токен для возможности нового сканирования
    token.value = '';
    previewResult.value = null;
    return;
  }

  // Для новых билетов (APPROVED) - регистрируем
  loading.value = true;
  error.value = '';
  try {
    const { data } = await apiClient.post<CheckinResponse>('/checkin', {
      ticketToken: token.value,
      concertId: selectedEvent.value?.concertId,
      sessionId: selectedSession.value?.sessionId ?? null
    });
    result.value = data;
    showConfirmationModal.value = false;
    
    // Показываем модальное окно успеха только если регистрация прошла успешно
    if (data.result === 'APPROVED') {
      showSuccessModal.value = true;
    } else {
      // Если что-то пошло не так, показываем результат
      result.value = data;
    }
  } catch (err: unknown) {
    error.value = checkinError(err, 'Не удалось зарегистрировать билет');
    console.error('Ошибка регистрации:', err);
  } finally {
    loading.value = false;
  }
};

const cancelCheckIn = () => {
  showConfirmationModal.value = false;
  previewResult.value = null;
  token.value = '';
  result.value = null;
  error.value = '';
  // Можно заново сканировать
};

const closeSuccessModal = () => {
  showSuccessModal.value = false;
  token.value = '';
  result.value = null;
  previewResult.value = null;
  error.value = '';
};

// Старая функция checkTicket - теперь не используется, заменена на previewTicket
// Оставлена для обратной совместимости, если где-то еще используется
const checkTicket = async () => {
  // Используем previewTicket для показа модального окна
  await previewTicket();
};

const resultTone = computed(() => {
  if (!result.value) return '';
  if (result.value.result === 'APPROVED') return 'is-valid';
  if (result.value.result === 'DUPLICATE') return 'is-used';
  return 'is-invalid';
});

const resultText = computed(() => {
  if (!result.value) return '';
  if (result.value.result === 'APPROVED') return 'Билет действителен';
  if (result.value.result === 'DUPLICATE') return 'Билет уже использован';
  return result.value.message || 'Билет недействителен';
});

const seatLabel = computed(() => {
  if (!result.value?.seat) return '-';
  return formatSeatPlace(result.value.seat);
});

const formatDate = (value: string | null | undefined) => {
  if (!value) return 'дата не указана';
  return new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value));
};
</script>

<style scoped>
.checkin {
  --lime: #dbff06;
  max-width: 1120px;
  margin: 0 auto;
  padding: 8px 0 24px;
  color: #f4f5ef;
}

.checkin__back {
  display: inline-block;
  margin-bottom: 8px;
  color: #dbff06;
  text-decoration: none;
  font-weight: 700;
}

.checkin__header h1 {
  margin: 0 0 6px;
  font-size: 1.7rem;
  color: #f4f5ef;
}

.checkin__header p {
  max-width: 680px;
  margin: 0;
  color: #b7baaf;
}

.checkin__header {
  margin-bottom: 22px;
}

.checkin-event {
  display: grid;
  gap: 12px;
  margin-bottom: 16px;
}

.checkin-event label {
  display: grid;
  gap: 6px;
  font-weight: 600;
}

.checkin-event select {
  min-height: 46px;
  padding: 0 12px;
  border: 1px solid #2c2f28;
  border-radius: 12px;
  background: #10110f;
  color: #fff;
}

.checkin-event__current {
  margin: 0;
  color: #dbff06;
  font-weight: 600;
}

.checkin-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(280px, 0.9fr);
  gap: 16px;
}

.checkin-card,
.checkin-result,
.checkin-modal__card {
  border: 1px solid #2c2f28;
  border-radius: 22px;
  background: #181a16;
}

.checkin-card {
  display: grid;
  gap: 16px;
  padding: 18px;
}

.checkin-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 48px;
  padding: 0 18px;
  border: 1px solid transparent;
  border-radius: 14px;
  color: #111;
  font-weight: 800;
  cursor: pointer;
}

.checkin-btn--scan {
  width: 100%;
  min-height: 56px;
  font-size: 1.05rem;
}

.checkin-btn--primary {
  background: var(--lime);
  color: #111;
}

.checkin-btn--primary:hover:not(:disabled) {
  filter: brightness(1.05);
}

.checkin-btn--primary:disabled {
  opacity: 0.45;
}

.checkin-btn--ghost {
  border-color: #34382f;
  background: transparent;
  color: #f4f5ef;
}

.checkin-form {
  display: grid;
  gap: 12px;
}

.checkin-form label {
  display: grid;
  gap: 6px;
  font-weight: 600;
}

.checkin-form textarea {
  width: 100%;
  padding: 12px;
  border: 1px solid #2c2f28;
  border-radius: 12px;
  background: #10110f;
  color: #fff;
  resize: vertical;
}

.checkin-result {
  display: grid;
  align-content: center;
  gap: 8px;
  min-height: 280px;
  padding: 28px 24px;
}

.checkin-result strong,
.checkin-modal__card strong {
  font-size: clamp(1.8rem, 5vw, 2.6rem);
  line-height: 1.1;
}

.checkin-result span,
.checkin-modal__card span,
.checkin-result__label {
  color: #b7baaf;
}

.checkin-result__label {
  margin: 0;
  font-size: 0.82rem;
  font-weight: 700;
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.checkin-result.is-valid,
.checkin-modal__card.is-valid {
  background: #1d2414;
  border-color: #6b7a22;
}

.checkin-result.is-used,
.checkin-modal__card.is-used {
  background: #2a2414;
  border-color: #8a7430;
}

.checkin-result.is-invalid {
  background: #2a1816;
  border-color: #8a3d38;
}

.checkin-alert {
  margin: 0;
  padding: 12px 14px;
  border-radius: 12px;
  background: #2a1816;
  color: #ffb4b4;
}

.checkin-canvas {
  display: none;
}

.qr-scanner-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  pointer-events: none;
  padding: 1rem;
}

.qr-scanner-frame {
  width: min(250px, 70vw);
  height: min(250px, 70vw);
  border: 3px solid #dbff06;
  border-radius: 12px;
  box-shadow: 0 0 0 9999px rgba(0, 0, 0, 0.5);
}

.qr-scanner-hint {
  margin: 1rem 0 0;
  padding: 0.5rem 1rem;
  border-radius: 8px;
  background: rgba(0, 0, 0, 0.7);
  color: #fff;
  font-size: 0.86rem;
}

.camera-preview-container {
  display: flex;
  flex-direction: column;
  align-items: center;
}

.camera-preview-wrapper {
  position: relative;
  width: 100%;
  max-width: 420px;
  aspect-ratio: 1;
  overflow: hidden;
  border-radius: 16px;
  background: #000;
}

.camera-preview-video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  background: #000;
}

.camera-loading-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  background: rgba(0, 0, 0, 0.7);
  color: #fff;
}

.checkin-modal {
  position: fixed;
  inset: 0;
  z-index: 9999;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  background: rgba(0, 0, 0, 0.55);
}

.checkin-modal__card {
  display: grid;
  gap: 10px;
  width: min(520px, 100%);
  padding: 28px 22px;
  text-align: center;
}

.checkin-modal__actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin-top: 8px;
}

@media (max-width: 900px) {
  .checkin-layout {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767px) {
  .checkin {
    padding: 4px 0 20px;
  }

  .checkin__header {
    margin-bottom: 14px;
  }

  .checkin__header h1 {
    font-size: 1.4rem;
  }

  .checkin-card,
  .checkin-result,
  .checkin-modal__card {
    border-radius: 18px;
  }

  .checkin-event select,
  .checkin-form textarea {
    font-size: 16px;
  }

  .checkin-result {
    min-height: 180px;
    padding: 20px 16px;
  }

  .camera-preview-wrapper {
    max-width: none;
  }

  .checkin-modal {
    align-items: flex-end;
    padding: 12px;
    padding-bottom: calc(12px + env(safe-area-inset-bottom));
  }

  .checkin-modal__actions {
    grid-template-columns: 1fr;
  }
}
</style>
