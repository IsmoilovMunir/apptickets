<template>
  <div class="request-backdrop" @click.self="emit('close')">
    <div class="request-dialog" role="dialog" aria-modal="true" aria-label="Заявка на новую схему">
      <div class="request-header">
        <h5 class="mb-0">Заявка на новую схему</h5>
        <button type="button" class="btn-close" aria-label="Закрыть" @click="emit('close')"></button>
      </div>
      <div class="request-body">
        <div v-if="sent" class="text-center py-4">
          <i class="bi bi-check-circle text-success" style="font-size: 2.5rem"></i>
          <p class="mt-3 mb-1">Заявка №{{ sent.id }} отправлена.</p>
          <p class="text-body-secondary small">Статус заявки можно посмотреть в разделе «Мои заявки на схемы».</p>
          <div class="d-flex justify-content-center gap-2 mt-3">
            <RouterLink class="btn btn-outline-primary" to="/admin/my-scheme-requests" @click="emit('close')">
              Мои заявки
            </RouterLink>
            <button type="button" class="btn btn-primary" @click="emit('close')">Закрыть</button>
          </div>
        </div>

        <form v-else class="row g-3" @submit.prevent="submit">
          <div class="col-12">
            <p class="text-body-secondary small mb-0">
              Опишите зал и приложите образец схемы. Администратор подготовит схему и добавит её в библиотеку.
            </p>
          </div>
          <div class="col-12">
            <label class="form-label" for="request-title">Название площадки или схемы *</label>
            <input
              id="request-title"
              v-model="title"
              class="form-control"
              maxlength="255"
              required
              placeholder="Например, банкетный зал ресторана"
            />
          </div>
          <div class="col-12">
            <label class="form-label" for="request-comment">Комментарий</label>
            <textarea
              id="request-comment"
              v-model="comment"
              class="form-control"
              rows="4"
              maxlength="5000"
              placeholder="Количество столов и стульев, особенности зала"
            ></textarea>
          </div>
          <div class="col-12">
            <label class="form-label" for="request-files">Файлы образца</label>
            <input
              id="request-files"
              ref="fileInput"
              type="file"
              class="form-control"
              multiple
              accept=".png,.jpg,.jpeg,.webp,.pdf,.svg,image/png,image/jpeg,image/webp,application/pdf,image/svg+xml"
              @change="onFiles"
            />
            <small class="text-body-secondary">PNG, JPEG, WebP, PDF или SVG. До 5 файлов, каждый до 10 МБ.</small>
            <ul v-if="files.length" class="list-group list-group-flush mt-2">
              <li
                v-for="(file, index) in files"
                :key="file.name + index"
                class="list-group-item d-flex justify-content-between align-items-center px-0 py-1"
              >
                <span class="small text-truncate">
                  <i class="bi bi-paperclip me-1"></i>{{ file.name }}
                  <span class="text-body-secondary">({{ formatSize(file.size) }})</span>
                </span>
                <button type="button" class="btn btn-sm btn-outline-danger" @click="removeFile(index)" title="Убрать файл">
                  <i class="bi bi-x-lg"></i>
                </button>
              </li>
            </ul>
          </div>
          <div class="col-12">
            <label class="form-label" for="request-email">Контактная почта</label>
            <input id="request-email" v-model="contactEmail" type="email" class="form-control" maxlength="255" />
            <small class="text-body-secondary">На эту почту придёт сообщение, когда схема будет готова.</small>
          </div>
          <div v-if="concerts.length" class="col-12">
            <label class="form-label" for="request-concert">Мероприятие</label>
            <select id="request-concert" v-model="selectedConcert" class="form-select">
              <option :value="null">Не связано с мероприятием</option>
              <option v-for="concert in concerts" :key="concert.id" :value="concert.id">{{ concert.title }}</option>
            </select>
          </div>
          <div v-if="error" class="col-12 text-danger">{{ error }}</div>
          <div class="col-12 d-flex justify-content-end gap-2">
            <button type="button" class="btn btn-outline-secondary" @click="emit('close')">Отмена</button>
            <button type="submit" class="btn btn-primary" :disabled="sending || !title.trim()">
              <span v-if="sending" class="spinner-border spinner-border-sm me-2"></span>
              Отправить заявку
            </button>
          </div>
        </form>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { RouterLink } from 'vue-router';
import {
  createSchemeRequest,
  fetchAllConcerts,
  fetchSchemeRequestContactEmail,
  type SchemeRequest
} from '../services/api';
import type { Concert } from '../types';

const props = defineProps<{
  concertId?: number | null;
}>();

const emit = defineEmits<{
  close: [];
  sent: [request: SchemeRequest];
}>();

const title = ref('');
const comment = ref('');
const contactEmail = ref('');
const files = ref<File[]>([]);
const fileInput = ref<HTMLInputElement | null>(null);
const concerts = ref<Concert[]>([]);
const selectedConcert = ref<number | null>(props.concertId ?? null);
const sending = ref(false);
const error = ref('');
const sent = ref<SchemeRequest | null>(null);

const allowedExtensions = ['png', 'jpg', 'jpeg', 'webp', 'pdf', 'svg'];
const maxSize = 10 * 1024 * 1024;

const formatSize = (size: number) => {
  if (size >= 1024 * 1024) return `${(size / 1024 / 1024).toFixed(1)} МБ`;
  return `${Math.max(1, Math.round(size / 1024))} КБ`;
};

const onFiles = (event: Event) => {
  const input = event.target as HTMLInputElement;
  const selected = Array.from(input.files || []);
  error.value = '';
  const next = [...files.value];
  for (const file of selected) {
    const extension = file.name.split('.').pop()?.toLowerCase() || '';
    if (!allowedExtensions.includes(extension)) {
      error.value = `Файл «${file.name}» не подходит. Можно приложить PNG, JPEG, WebP, PDF или SVG.`;
      continue;
    }
    if (file.size > maxSize) {
      error.value = `Файл «${file.name}» больше 10 МБ.`;
      continue;
    }
    if (next.length >= 5) {
      error.value = 'Можно приложить не больше 5 файлов.';
      break;
    }
    next.push(file);
  }
  files.value = next;
  input.value = '';
};

const removeFile = (index: number) => {
  files.value = files.value.filter((_, itemIndex) => itemIndex !== index);
};

const submit = async () => {
  if (!title.value.trim()) {
    error.value = 'Укажите название площадки или схемы';
    return;
  }
  sending.value = true;
  error.value = '';
  try {
    const request = await createSchemeRequest({
      title: title.value.trim(),
      comment: comment.value.trim(),
      contactEmail: contactEmail.value.trim(),
      concertId: selectedConcert.value,
      files: files.value
    });
    sent.value = request;
    emit('sent', request);
  } catch (err: any) {
    error.value = err.response?.data?.message || 'Не удалось отправить заявку';
  } finally {
    sending.value = false;
  }
};

onMounted(async () => {
  try {
    contactEmail.value = await fetchSchemeRequestContactEmail();
  } catch {
    contactEmail.value = '';
  }
  try {
    concerts.value = await fetchAllConcerts();
  } catch {
    concerts.value = [];
  }
});
</script>

<style scoped>
.request-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1100;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  background: rgba(0, 0, 0, 0.5);
}

.request-dialog {
  display: flex;
  flex-direction: column;
  width: min(640px, 100%);
  max-height: calc(100vh - 32px);
  overflow: hidden;
  background: var(--bs-body-bg, #fff);
  border-radius: 10px;
}

.request-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 18px;
  border-bottom: 1px solid var(--bs-border-color, #dee2e6);
}

.request-body {
  padding: 18px;
  overflow: auto;
}
</style>
