<template>
  <section class="requests">
    <header class="requests__header">
      <div>
        <h1>{{ canManage ? 'Заявки на схемы' : 'Мои заявки на схемы' }}</h1>
        <p v-if="canManage">Заявки организаторов на новые схемы залов. Создайте схему по образцу в редакторе, опубликуйте её и отметьте заявку готовой. Организатор получит письмо о готовой схеме.</p>
        <p v-else>Здесь видны отправленные заявки, образцы, ответы администратора и статусы. Когда заявка готова, схема появляется в библиотеке.</p>
      </div>
      <div v-if="isAuthenticated" class="requests__actions">
        <button type="button" class="req-btn req-btn--ghost" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
        <RouterLink class="req-btn req-btn--ghost" to="/admin/schemes">
          <i class="bi bi-collection"></i>
          Библиотека схем
        </RouterLink>
        <button v-if="!canManage" type="button" class="req-btn req-btn--primary" @click="formOpen = true">
          <i class="bi bi-send"></i>
          Отправить заявку
        </button>
      </div>
    </header>

    <div v-if="!isAuthenticated" class="req-alert req-alert--warning">Войдите в админку, чтобы открыть заявки.</div>

    <template v-else>
      <div class="requests-tabs" role="tablist" aria-label="Статус заявки">
        <button
          v-for="option in statusFilters"
          :key="option.value"
          type="button"
          role="tab"
          class="requests-tabs__item"
          :class="{ 'is-active': statusFilter === option.value }"
          :aria-selected="statusFilter === option.value"
          @click="statusFilter = option.value"
        >
          {{ option.label }}
          <span>{{ counts[option.value] || 0 }}</span>
        </button>
      </div>

      <div v-if="error" class="req-alert req-alert--error">{{ error }}</div>

      <div v-if="loading && requests.length === 0" class="requests-empty">
        <span class="spinner-border spinner-border-sm"></span>
        Загружаем заявки…
      </div>

      <div v-else-if="visibleRequests.length === 0" class="requests-empty">
        <span class="requests-empty__icon"><i class="bi bi-inbox"></i></span>
        <h2>{{ requests.length ? 'Заявок с этим статусом нет' : 'Заявок пока нет' }}</h2>
        <p v-if="requests.length">Выберите другой статус.</p>
        <p v-else-if="canManage">Здесь появятся заявки организаторов на новые схемы вместе с образцами.</p>
        <p v-else>Если в библиотеке нет подходящей схемы, отправьте заявку и приложите образец зала.</p>
        <button v-if="!canManage && !requests.length" type="button" class="req-btn req-btn--primary" @click="formOpen = true">
          <i class="bi bi-send"></i>
          Отправить заявку
        </button>
      </div>

      <div v-else class="requests-layout">
        <div class="requests-list">
          <button
            v-for="request in visibleRequests"
            :key="request.id"
            type="button"
            class="requests-list__item"
            :class="{ 'is-active': selected?.id === request.id }"
            @click="select(request)"
          >
            <span class="requests-list__top">
              <strong>№{{ request.id }} · {{ request.title }}</strong>
              <span class="req-status" :class="`req-status--${request.status.toLowerCase()}`">{{ statusLabel(request.status) }}</span>
            </span>
            <span class="requests-list__meta">
              <template v-if="canManage && request.organizerName">{{ request.organizerName }} · </template>
              {{ formatDate(request.createdAt) }}
              <template v-if="request.files.length"> · образцов: {{ request.files.length }}</template>
            </span>
          </button>
        </div>

        <article v-if="selected" class="request-card">
          <header class="request-card__head">
            <div>
              <p>Заявка №{{ selected.id }}</p>
              <h2>{{ selected.title }}</h2>
              <span>
                Отправлена {{ formatDate(selected.createdAt) }}
                <template v-if="selected.updatedAt !== selected.createdAt"> · изменена {{ formatDate(selected.updatedAt) }}</template>
              </span>
            </div>
            <span class="req-status req-status--large" :class="`req-status--${selected.status.toLowerCase()}`">{{ statusLabel(selected.status) }}</span>
          </header>

          <ol v-if="selected.status !== 'REJECTED'" class="request-progress" aria-label="Ход обработки заявки">
            <li v-for="(step, index) in progressSteps" :key="step.label" :class="{ 'is-done': index < progressIndex, 'is-current': index === progressIndex }">
              <span><i v-if="index < progressIndex" class="bi bi-check-lg"></i><template v-else>{{ index + 1 }}</template></span>
              <small>{{ step.label }}</small>
            </li>
          </ol>
          <div v-else class="req-alert req-alert--error">Заявка отклонена. Причина указана в переписке.</div>

          <dl class="request-facts">
            <div v-if="canManage">
              <dt>Организатор</dt>
              <dd>
                {{ selected.organizerName || selected.createdBy || '—' }}
                <span v-if="selected.organizerPhone"> · {{ selected.organizerPhone }}</span>
              </dd>
            </div>
            <div>
              <dt>Контактная почта</dt>
              <dd>{{ selected.contactEmail || '—' }}</dd>
            </div>
            <div>
              <dt>Мероприятие</dt>
              <dd>
                <RouterLink v-if="selected.concertId" :to="`/admin/concerts/${selected.concertId}`">{{ selected.concertTitle || `Мероприятие ${selected.concertId}` }}</RouterLink>
                <template v-else>{{ selected.concertTitle || '—' }}</template>
              </dd>
            </div>
          </dl>

          <section class="request-section">
            <div class="request-section__head">
              <h3>Образец схемы</h3>
              <span v-if="selected.files.length">Файлов: {{ selected.files.length }}</span>
            </div>
            <p v-if="selected.files.length === 0" class="request-muted">Организатор не приложил образец.</p>
            <div v-else class="request-files">
              <div v-for="file in selected.files" :key="file.id" class="request-file">
                <button
                  v-if="previews[file.id]"
                  type="button"
                  class="request-file__preview"
                  title="Открыть образец"
                  @click="openFile(file, false)"
                >
                  <img :src="previews[file.id]" :alt="file.originalName" />
                </button>
                <div v-else class="request-file__preview request-file__preview--icon">
                  <i :class="file.contentType === 'application/pdf' ? 'bi bi-file-earmark-pdf' : file.contentType === 'image/svg+xml' ? 'bi bi-filetype-svg' : 'bi bi-file-earmark'"></i>
                </div>
                <div class="request-file__name" :title="file.originalName">
                  <strong>{{ file.originalName }}</strong>
                  <span>{{ formatSize(file.sizeBytes) }}</span>
                </div>
                <div class="request-file__actions">
                  <button type="button" class="req-btn req-btn--ghost req-btn--small" @click="openFile(file, false)">Открыть</button>
                  <button type="button" class="req-btn req-btn--ghost req-btn--small" @click="openFile(file, true)">Скачать</button>
                  <button
                    v-if="canManage && canBeBackground(file)"
                    type="button"
                    class="req-btn req-btn--ghost req-btn--small"
                    :disabled="busy"
                    title="Создать схему в редакторе с этим образцом на фоне"
                    @click="createScheme(file.id)"
                  >
                    Поставить фоном
                  </button>
                </div>
              </div>
            </div>
          </section>

          <section class="request-section">
            <div class="request-section__head">
              <h3>Переписка</h3>
            </div>
            <div class="request-thread">
              <div class="request-message request-message--organizer">
                <div class="request-message__meta">
                  <strong>{{ canManage ? (selected.organizerName || selected.createdBy || 'Организатор') : 'Вы' }}</strong>
                  <span>{{ formatDate(selected.createdAt) }}</span>
                </div>
                <p v-if="selected.comment">{{ selected.comment }}</p>
                <p v-else class="request-muted">Заявка отправлена без комментария.</p>
              </div>
              <div v-if="selected.adminComment" class="request-message request-message--admin">
                <div class="request-message__meta">
                  <strong>Администратор</strong>
                  <span>{{ formatDate(selected.updatedAt) }}</span>
                </div>
                <p>{{ selected.adminComment }}</p>
              </div>
              <div v-if="selected.status === 'DONE'" class="request-message request-message--done">
                <div class="request-message__meta">
                  <strong>Схема готова</strong>
                </div>
                <p>
                  Схема{{ selected.schemeName ? ` «${selected.schemeName}»` : '' }} опубликована в библиотеке.
                  <RouterLink to="/admin/schemes">Открыть библиотеку схем</RouterLink>, чтобы выбрать её для мероприятия.
                </p>
              </div>
              <p v-if="!selected.adminComment && selected.status !== 'DONE'" class="request-muted">
                {{ canManage ? 'Ответа организатору пока нет.' : 'Администратор пока не ответил.' }}
              </p>
            </div>

            <form v-if="canManage && !rejectOpen" class="request-reply" @submit.prevent="sendReply">
              <label for="request-reply">Ответ организатору</label>
              <textarea
                id="request-reply"
                v-model="replyText"
                rows="3"
                maxlength="5000"
                placeholder="Например: уточните количество столов или сообщите, что схема готовится"
              ></textarea>
              <div>
                <button type="submit" class="req-btn req-btn--primary req-btn--small" :disabled="busy || !replyText.trim() || replyText.trim() === (selected.adminComment || '')">
                  <i class="bi bi-reply"></i>
                  Сохранить ответ
                </button>
                <span>Организатор увидит ответ в этой заявке.</span>
              </div>
            </form>
          </section>

          <section class="request-section">
            <div class="request-section__head">
              <h3>Схема по заявке</h3>
            </div>
            <div v-if="selected.schemeId" class="request-scheme">
              <div>
                <strong>{{ selected.schemeName }}</strong>
                <span class="scheme-state" :class="`scheme-state--${(selected.schemeStatus || '').toLowerCase()}`">
                  {{ schemeStatusLabel(selected.schemeStatus) }}
                </span>
              </div>
              <RouterLink v-if="canManage" class="req-btn req-btn--primary req-btn--small" :to="`/admin/schemes/${selected.schemeId}/edit`">
                <i class="bi bi-pencil-square"></i>
                Открыть в редакторе
              </RouterLink>
              <RouterLink v-else-if="selected.schemeStatus === 'PUBLISHED'" class="req-btn req-btn--ghost req-btn--small" to="/admin/schemes">
                <i class="bi bi-collection"></i>
                Открыть в библиотеке
              </RouterLink>
            </div>
            <p v-else class="request-muted">
              {{ canManage ? 'Схема ещё не привязана. Создайте её в редакторе или привяжите готовую схему из библиотеки.' : 'Схема ещё не подготовлена.' }}
            </p>

            <p v-if="canManage && selected.schemeId && selected.schemeStatus === 'PUBLISHED' && selected.status !== 'DONE'" class="request-hint">
              Схема опубликована. Отметьте заявку готовой, и организатор получит письмо о том, что схема готова.
            </p>
          </section>

          <section v-if="canManage" class="request-section request-processing">
            <div class="request-section__head">
              <h3>Обработка заявки</h3>
            </div>
            <div class="request-processing__actions">
              <button v-if="selected.status === 'NEW'" type="button" class="req-btn req-btn--primary req-btn--small" :disabled="busy" @click="changeStatus('IN_PROGRESS')">
                <i class="bi bi-play"></i>
                Взять в работу
              </button>
              <button type="button" class="req-btn req-btn--ghost req-btn--small" :disabled="busy" @click="createScheme(null)">
                <i class="bi bi-pencil-square"></i>
                Создать схему в редакторе
              </button>
              <button
                type="button"
                class="req-btn req-btn--primary req-btn--small"
                :disabled="busy || !canMarkDone || selected.status === 'DONE'"
                :title="canMarkDone ? '' : 'Доступно, когда привязанная схема опубликована'"
                @click="changeStatus('DONE')"
              >
                <i class="bi bi-check-lg"></i>
                Отметить готовой и сообщить организатору
              </button>
              <button v-if="selected.status !== 'REJECTED'" type="button" class="req-btn req-btn--danger req-btn--small" :disabled="busy" @click="rejectOpen = !rejectOpen">
                Отклонить
              </button>
            </div>
            <p v-if="selected.schemeId && selected.schemeStatus !== 'PUBLISHED'" class="request-muted">
              Отметить заявку готовой можно после публикации привязанной схемы.
            </p>

            <div v-if="rejectOpen" class="request-reject">
              <label for="reject-comment">Причина отказа для организатора *</label>
              <textarea id="reject-comment" v-model="rejectComment" rows="3" maxlength="5000"></textarea>
              <div class="request-processing__actions">
                <button type="button" class="req-btn req-btn--danger req-btn--small" :disabled="busy || !rejectComment.trim()" @click="changeStatus('REJECTED', rejectComment.trim())">
                  Отклонить заявку
                </button>
                <button type="button" class="req-btn req-btn--ghost req-btn--small" @click="rejectOpen = false">Отмена</button>
              </div>
            </div>

            <div class="request-link">
              <label for="link-scheme">Привязать готовую схему из библиотеки</label>
              <div>
                <select id="link-scheme" v-model="linkSchemeId">
                  <option :value="null">Выберите схему</option>
                  <option v-for="scheme in schemes" :key="scheme.id" :value="scheme.id">
                    {{ scheme.name }} — {{ schemeStatusLabel(scheme.status) }}
                  </option>
                </select>
                <button type="button" class="req-btn req-btn--ghost req-btn--small" :disabled="busy || !linkSchemeId" @click="linkScheme(linkSchemeId)">Привязать</button>
                <button v-if="selected.schemeId" type="button" class="req-btn req-btn--ghost req-btn--small" :disabled="busy" @click="linkScheme(null)">Отвязать</button>
              </div>
            </div>
          </section>

          <div v-if="actionMessage" class="req-alert req-alert--success">{{ actionMessage }}</div>
          <div v-if="actionError" class="req-alert req-alert--error">{{ actionError }}</div>
        </article>
        <div v-else class="request-card request-muted">Выберите заявку в списке.</div>
      </div>
    </template>

    <SchemeRequestForm v-if="formOpen" @close="formOpen = false" @sent="load" />
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import SchemeRequestForm from '../components/SchemeRequestForm.vue';
import {
  createSchemeFromRequest,
  fetchHallSchemes,
  fetchSchemeRequestFile,
  fetchSchemeRequests,
  linkSchemeRequestScheme,
  updateSchemeRequestStatus,
  type HallScheme,
  type SchemeRequest,
  type SchemeRequestFile,
  type SchemeRequestStatus
} from '../services/api';
import { useAdminStore } from '../stores/adminStore';

const adminStore = useAdminStore();
const route = useRoute();
const router = useRouter();

const isAuthenticated = computed(() => !!adminStore.token);
const canManage = computed(() =>
  adminStore.roles.includes('ROLE_ADMIN') || adminStore.roles.includes('ROLE_MANAGER')
);

const requests = ref<SchemeRequest[]>([]);
const selected = ref<SchemeRequest | null>(null);
const schemes = ref<HallScheme[]>([]);
const loading = ref(false);
const busy = ref(false);
const error = ref('');
const actionError = ref('');
const actionMessage = ref('');
const statusFilter = ref('ALL');
const formOpen = ref(false);
const rejectOpen = ref(false);
const rejectComment = ref('');
const replyText = ref('');
const linkSchemeId = ref<number | null>(null);
const previews = reactive<Record<number, string>>({});

const statusFilters = [
  { value: 'ALL', label: 'Все' },
  { value: 'NEW', label: 'Новые' },
  { value: 'IN_PROGRESS', label: 'В работе' },
  { value: 'DONE', label: 'Готовые' },
  { value: 'REJECTED', label: 'Отклонённые' }
];

const counts = computed<Record<string, number>>(() => {
  const result: Record<string, number> = { ALL: requests.value.length };
  requests.value.forEach((request) => {
    result[request.status] = (result[request.status] || 0) + 1;
  });
  return result;
});

const visibleRequests = computed(() =>
  statusFilter.value === 'ALL'
    ? requests.value
    : requests.value.filter((request) => request.status === statusFilter.value)
);

const canMarkDone = computed(() => !!selected.value?.schemeId && selected.value?.schemeStatus === 'PUBLISHED');

const progressSteps = [
  { label: 'Заявка отправлена' },
  { label: 'В работе' },
  { label: 'Схема подготовлена' },
  { label: 'Схема опубликована' },
  { label: 'Организатор уведомлён' }
];

const progressIndex = computed(() => {
  const request = selected.value;
  if (!request) return 0;
  if (request.status === 'DONE') return 5;
  if (request.schemeId && request.schemeStatus === 'PUBLISHED') return 4;
  if (request.schemeId) return 3;
  if (request.status === 'IN_PROGRESS') return 2;
  return 1;
});

const statusLabel = (status: string) =>
  ({ NEW: 'Новая', IN_PROGRESS: 'В работе', DONE: 'Готова', REJECTED: 'Отклонена' } as Record<string, string>)[status] || status;

const schemeStatusLabel = (status?: string | null) =>
  ({ DRAFT: 'Черновик', PUBLISHED: 'Опубликована', ARCHIVED: 'В архиве' } as Record<string, string>)[status || ''] || status || '';

const formatDate = (value: string) =>
  new Date(value).toLocaleString('ru-RU', { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' });

const formatSize = (size: number) => {
  if (size >= 1024 * 1024) return `${(size / 1024 / 1024).toFixed(1)} МБ`;
  return `${Math.max(1, Math.round(size / 1024))} КБ`;
};

const canBeBackground = (file: SchemeRequestFile) =>
  (file.contentType.startsWith('image/') && file.contentType !== 'image/svg+xml') || file.contentType === 'application/pdf';

const clearPreviews = () => {
  Object.keys(previews).forEach((key) => {
    URL.revokeObjectURL(previews[Number(key)]);
    delete previews[Number(key)];
  });
};

const loadPreviews = async (request: SchemeRequest) => {
  clearPreviews();
  await Promise.all(
    request.files
      .filter((file) => file.contentType.startsWith('image/') && file.contentType !== 'image/svg+xml')
      .map(async (file) => {
        try {
          const blob = await fetchSchemeRequestFile(request.id, file.id);
          if (selected.value?.id === request.id) {
            previews[file.id] = URL.createObjectURL(new Blob([blob], { type: file.contentType }));
          }
        } catch {
          // Вложение остаётся доступным по кнопке.
        }
      })
  );
};

const select = (request: SchemeRequest) => {
  selected.value = request;
  actionError.value = '';
  actionMessage.value = '';
  rejectOpen.value = false;
  rejectComment.value = request.adminComment || '';
  replyText.value = request.adminComment || '';
  linkSchemeId.value = request.schemeId || null;
  if (route.query.request !== String(request.id)) {
    void router.replace({ query: { ...route.query, request: String(request.id) } });
  }
  void loadPreviews(request);
};

const load = async () => {
  if (!isAuthenticated.value) return;
  loading.value = true;
  error.value = '';
  try {
    requests.value = await fetchSchemeRequests();
    const requestedId = Number(route.query.request);
    const currentId = requestedId || selected.value?.id || null;
    const next = currentId ? requests.value.find((request) => request.id === currentId) : undefined;
    if (next) {
      select(next);
    } else if (requests.value.length) {
      select(requests.value[0]);
    } else {
      selected.value = null;
    }
    if (canManage.value) {
      schemes.value = await fetchHallSchemes();
    }
    window.dispatchEvent(new Event('scheme-requests-changed'));
  } catch (err: any) {
    error.value = err.response?.data?.message || 'Не удалось загрузить заявки';
  } finally {
    loading.value = false;
  }
};

const replaceSelected = (updated: SchemeRequest) => {
  requests.value = requests.value.map((request) => (request.id === updated.id ? updated : request));
  selected.value = updated;
  linkSchemeId.value = updated.schemeId || null;
  replyText.value = updated.adminComment || '';
  window.dispatchEvent(new Event('scheme-requests-changed'));
};

const messageOf = (err: any, fallback: string) => err.response?.data?.message || fallback;

const sendReply = async () => {
  if (!selected.value || !replyText.value.trim()) return;
  busy.value = true;
  actionError.value = '';
  actionMessage.value = '';
  try {
    const updated = await updateSchemeRequestStatus(selected.value.id, selected.value.status, replyText.value.trim());
    replaceSelected(updated);
    actionMessage.value = 'Ответ сохранён. Организатор увидит его в заявке.';
  } catch (err: any) {
    actionError.value = messageOf(err, 'Не удалось сохранить ответ');
  } finally {
    busy.value = false;
  }
};

const changeStatus = async (status: SchemeRequestStatus, adminComment?: string) => {
  if (!selected.value) return;
  if (status === 'DONE' && !confirm('Отметить заявку готовой? Организатор получит письмо о готовой схеме.')) return;
  busy.value = true;
  actionError.value = '';
  actionMessage.value = '';
  try {
    const updated = await updateSchemeRequestStatus(selected.value.id, status, adminComment);
    replaceSelected(updated);
    rejectOpen.value = false;
    actionMessage.value = status === 'DONE'
      ? 'Заявка отмечена готовой. Организатору отправлено письмо о готовой схеме.'
      : `Статус заявки: ${statusLabel(updated.status).toLowerCase()}`;
  } catch (err: any) {
    actionError.value = messageOf(err, 'Не удалось изменить статус заявки');
  } finally {
    busy.value = false;
  }
};

const linkScheme = async (schemeId: number | null) => {
  if (!selected.value) return;
  busy.value = true;
  actionError.value = '';
  actionMessage.value = '';
  try {
    const updated = await linkSchemeRequestScheme(selected.value.id, schemeId);
    replaceSelected(updated);
    actionMessage.value = schemeId ? 'Схема привязана к заявке' : 'Схема отвязана от заявки';
  } catch (err: any) {
    actionError.value = messageOf(err, 'Не удалось привязать схему');
  } finally {
    busy.value = false;
  }
};

const createScheme = async (fileId: number | null) => {
  if (!selected.value) return;
  if (selected.value.schemeId && !confirm('К заявке уже привязана схема. Создать новую схему и привязать её вместо текущей?')) {
    return;
  }
  busy.value = true;
  actionError.value = '';
  try {
    const scheme = await createSchemeFromRequest(selected.value.id, fileId);
    window.dispatchEvent(new Event('scheme-requests-changed'));
    await router.push(`/admin/schemes/${scheme.id}/edit`);
  } catch (err: any) {
    actionError.value = messageOf(err, 'Не удалось создать схему по заявке');
  } finally {
    busy.value = false;
  }
};

const openFile = async (file: SchemeRequestFile, download: boolean) => {
  if (!selected.value) return;
  actionError.value = '';
  const popup = download ? null : window.open('', '_blank');
  try {
    const blob = await fetchSchemeRequestFile(selected.value.id, file.id, download || file.contentType === 'image/svg+xml');
    const type = file.contentType === 'image/svg+xml' ? 'image/svg+xml' : file.contentType;
    const url = URL.createObjectURL(new Blob([blob], { type }));
    if (download || file.contentType === 'image/svg+xml') {
      const link = document.createElement('a');
      link.href = url;
      link.download = file.originalName;
      link.click();
      if (popup) popup.close();
    } else if (popup) {
      popup.location.href = url;
    } else {
      window.open(url, '_blank');
    }
    setTimeout(() => URL.revokeObjectURL(url), 60000);
  } catch (err: any) {
    if (popup) popup.close();
    actionError.value = messageOf(err, 'Не удалось открыть вложение');
  }
};

watch(() => route.query.request, (value) => {
  if (value && selected.value && String(selected.value.id) === String(value)) return;
  void load();
});

onMounted(load);
onBeforeUnmount(clearPreviews);
</script>

<style scoped>
.requests {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.requests__header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}

.requests__header h1 {
  margin: 0 0 6px;
  font-size: 1.7rem;
  font-weight: 700;
}

.requests__header p {
  max-width: 720px;
  margin: 0;
  color: #6d716a;
}

.requests__actions,
.request-processing__actions,
.request-file__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.req-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 42px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 12px;
  font-size: 0.88rem;
  font-weight: 600;
  white-space: nowrap;
  text-decoration: none;
  cursor: pointer;
}

.req-btn--small {
  min-height: 36px;
  padding: 0 12px;
  font-size: 0.84rem;
}

.req-btn--primary {
  background: var(--ink);
  color: #fff;
}

.req-btn--primary:hover:not(:disabled) {
  background: var(--lime);
  color: #000;
}

.req-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
  color: #141414;
}

.req-btn--ghost:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.req-btn--danger {
  border-color: #efc8c4;
  background: #fff;
  color: #a3261d;
}

.req-btn--danger:hover:not(:disabled) {
  background: #a3261d;
  color: #fff;
}

.req-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.requests-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  width: fit-content;
  max-width: 100%;
  margin-bottom: 18px;
  padding: 4px;
  border: 1px solid #e3e4de;
  border-radius: 14px;
  background: #fff;
}

.requests-tabs__item {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  min-height: 36px;
  padding: 0 13px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: #555952;
  font-weight: 600;
}

.requests-tabs__item span {
  min-width: 22px;
  padding: 0 6px;
  border-radius: 999px;
  background: #eef0e8;
  font-size: 0.76rem;
}

.requests-tabs__item.is-active {
  background: var(--ink);
  color: #fff;
}

.requests-tabs__item.is-active span {
  background: var(--lime);
  color: #000;
}

.requests-layout {
  display: grid;
  grid-template-columns: minmax(260px, 0.8fr) minmax(0, 1.5fr);
  gap: 16px;
  align-items: start;
}

.requests-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.requests-list__item {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 14px 16px;
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  background: #fff;
  text-align: left;
}

.requests-list__item:hover {
  border-color: #c9cbc2;
}

.requests-list__item.is-active {
  border-color: var(--ink);
  box-shadow: 0 0 0 2px var(--lime);
}

.requests-list__top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.requests-list__meta {
  color: #74786f;
  font-size: 0.82rem;
}

.req-status {
  display: inline-flex;
  align-items: center;
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
  white-space: nowrap;
}

.req-status--large {
  padding: 6px 12px;
  font-size: 0.84rem;
}

.req-status--new {
  background: #fde7e5;
  color: #a3261d;
}

.req-status--in_progress {
  background: #fff4d6;
  color: #8a5a00;
}

.req-status--done {
  background: #e3f6e9;
  color: #1d6b3c;
}

.req-status--rejected {
  background: #e8e9e4;
  color: #3d403a;
}

.request-card {
  padding: 22px 24px;
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  background: #fff;
}

.request-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin: -22px -24px 20px;
  padding: 22px 24px;
  border-radius: 20px 20px 0 0;
  background: var(--ink);
  color: #fff;
}

.request-card__head p {
  margin: 0 0 4px;
  color: var(--lime);
  font-size: 0.76rem;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
}

.request-card__head h2 {
  margin: 0 0 6px;
  color: #fff;
  font-size: 1.35rem;
}

.request-card__head span:not(.req-status) {
  color: #c7c9c2;
  font-size: 0.84rem;
}

.request-progress {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 6px;
  margin: 0 0 20px;
  padding: 0;
  list-style: none;
}

.request-progress li {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  text-align: center;
}

.request-progress li::before {
  content: '';
  position: absolute;
  top: 14px;
  left: calc(-50% + 14px);
  right: calc(50% + 14px);
  height: 2px;
  background: #e3e4de;
}

.request-progress li:first-child::before {
  display: none;
}

.request-progress li.is-done::before,
.request-progress li.is-current::before {
  background: var(--lime);
}

.request-progress li > span {
  position: relative;
  width: 30px;
  height: 30px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: #eceee7;
  font-size: 0.82rem;
  font-weight: 700;
}

.request-progress li.is-done > span {
  background: var(--lime);
}

.request-progress li.is-current > span {
  background: var(--ink);
  color: var(--lime);
}

.request-progress small {
  color: #74786f;
  font-size: 0.74rem;
  line-height: 1.25;
}

.request-progress li.is-current small,
.request-progress li.is-done small {
  color: #141414;
  font-weight: 600;
}

.request-facts {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  margin: 0 0 18px;
}

.request-facts div {
  padding: 10px 12px;
  border-radius: 12px;
  background: #f6f7f1;
}

.request-facts dt {
  color: #74786f;
  font-size: 0.76rem;
}

.request-facts dd {
  margin: 3px 0 0;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.request-facts a {
  color: #141414;
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
}

.request-section {
  margin-top: 18px;
  padding-top: 18px;
  border-top: 1px solid #eceee7;
}

.request-section__head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.request-section__head h3 {
  margin: 0;
  font-size: 1rem;
  font-weight: 700;
}

.request-section__head span,
.request-muted {
  color: #74786f;
  font-size: 0.86rem;
}

.request-muted {
  margin: 0;
}

.request-files {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 12px;
}

.request-file {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 10px;
  border: 1px solid #e5e6e0;
  border-radius: 14px;
}

.request-file__preview {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 170px;
  padding: 6px;
  border: 0;
  border-radius: 10px;
  background: #f7f8f3;
  overflow: hidden;
}

.request-file__preview img {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
}

.request-file__preview--icon {
  color: #8a8e85;
  font-size: 2.2rem;
}

.request-file__name {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.request-file__name strong {
  overflow: hidden;
  font-size: 0.88rem;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.request-file__name span {
  color: #74786f;
  font-size: 0.8rem;
}

.request-thread {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.request-message {
  max-width: 88%;
  padding: 12px 14px;
  border-radius: 14px;
}

.request-message--organizer {
  align-self: flex-start;
  background: #f4f5f0;
}

.request-message--admin {
  align-self: flex-end;
  background: #f7fbd9;
}

.request-message--done {
  align-self: flex-end;
  background: #e3f6e9;
}

.request-message__meta {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 4px;
  font-size: 0.8rem;
}

.request-message__meta span {
  color: #74786f;
}

.request-message p {
  margin: 0;
  white-space: pre-wrap;
}

.request-message a {
  color: #141414;
  font-weight: 600;
}

.request-reply {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 14px;
}

.request-reply label,
.request-reject label,
.request-link label {
  font-size: 0.86rem;
  font-weight: 600;
}

.request-reply textarea,
.request-reject textarea,
.request-link select {
  width: 100%;
  padding: 10px 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
  outline: none;
}

.request-reply textarea:focus,
.request-reject textarea:focus,
.request-link select:focus {
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.request-reply > div {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.request-reply > div span {
  color: #74786f;
  font-size: 0.82rem;
}

.request-scheme {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid #e5e6e0;
  border-radius: 14px;
}

.request-scheme > div {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.scheme-state {
  padding: 3px 9px;
  border-radius: 999px;
  background: #e8e9e4;
  font-size: 0.76rem;
  font-weight: 700;
}

.scheme-state--published {
  background: #e3f6e9;
  color: #1d6b3c;
}

.request-hint {
  margin: 10px 0 0;
  padding: 10px 12px;
  border-radius: 12px;
  background: #f7fbd9;
  font-size: 0.86rem;
}

.request-reject,
.request-link {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 14px;
}

.request-link > div {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.request-link select {
  flex: 1 1 240px;
  min-height: 38px;
}

.req-alert {
  margin: 12px 0;
  padding: 12px 16px;
  border-radius: 14px;
}

.req-alert--success {
  border: 1px solid #cfe8a1;
  background: #f7fbd9;
  color: #2f3b08;
}

.req-alert--error {
  border: 1px solid #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.req-alert--warning {
  border: 1px solid #f1dfa8;
  background: #fff8e5;
}

.requests-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 48px 20px;
  border: 1px dashed #d8dad2;
  border-radius: 18px;
  background: #fff;
  text-align: center;
}

.requests-empty__icon {
  width: 56px;
  height: 56px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: var(--ink);
  color: var(--lime);
  font-size: 1.4rem;
}

.requests-empty h2 {
  margin: 6px 0 0;
  font-size: 1.15rem;
}

.requests-empty p {
  max-width: 460px;
  margin: 0;
  color: #6d716a;
}

.is-spinning {
  animation: request-spin 0.8s linear infinite;
}

@keyframes request-spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 1000px) {
  .requests-layout {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767px) {
  .requests {
    padding: 18px 14px 36px;
  }

  .requests__header {
    flex-direction: column;
    align-items: flex-start;
  }

  .request-card {
    padding: 16px;
  }

  .request-card__head {
    margin: -16px -16px 18px;
    padding: 18px 16px;
  }

  .request-facts {
    grid-template-columns: 1fr;
  }

  .request-progress small {
    font-size: 0.66rem;
  }

  .request-message {
    max-width: 100%;
  }
}
</style>
