<template>
  <div class="concert-scheme-picker">
    <label class="form-label">Схема продаж</label>

    <div v-if="assignment?.schemeId && assignment.schemeName" class="mb-2">
      <span class="fw-semibold">{{ assignment.schemeName }}</span>
      <span v-if="assignment.schemeVersion" class="text-body-secondary small ms-2">
        версия {{ assignment.schemeVersion }}
      </span>
    </div>
    <div v-else-if="pendingScheme" class="mb-2">
      <span class="fw-semibold">{{ pendingScheme.name }}</span>{{ ' ' }}
      <span class="text-body-secondary small ms-2">будет назначена после сохранения мероприятия</span>
    </div>

    <div v-if="previewUrl" class="scheme-preview mb-2">
      <img :src="previewUrl" alt="Схема мероприятия" />
    </div>

    <div
      v-if="assignment?.updateAvailable && !pendingScheme"
      class="picker-alert"
    >
      <span>
        В библиотеке есть новая версия схемы
        <template v-if="assignment.libraryVersion">(версия {{ assignment.libraryVersion }})</template>.
        Схема мероприятия остаётся прежней, пока вы её не обновите.
      </span>
      <button type="button" class="picker-btn picker-btn--primary" :disabled="busy" @click="updateToLibraryVersion">
        Обновить схему мероприятия
      </button>
    </div>

    <div class="d-flex flex-wrap gap-2 mb-2">
      <button type="button" class="picker-btn picker-btn--primary" :disabled="busy" @click="catalogOpen = true">
        <i class="bi bi-collection me-1"></i>
        {{ previewUrl || pendingScheme ? 'Заменить схемой из библиотеки' : 'Выбрать из библиотеки' }}
      </button>
      <a
        v-if="modelValue && !pendingScheme"
        :href="modelValue"
        target="_blank"
        class="picker-btn"
      >
        <i class="bi bi-eye me-1"></i>
        Просмотреть схему
      </a>
      <button
        v-if="modelValue || pendingScheme"
        type="button"
        class="picker-btn picker-btn--danger"
        :disabled="busy"
        @click="removeScheme"
      >
        <i class="bi bi-trash"></i> Удалить
      </button>
    </div>

    <div v-if="canUpload" class="mt-2">
      <label class="form-label small mb-1">Загрузка SVG вручную</label>
      <input
        type="file"
        accept=".svg,image/svg+xml"
        class="form-control"
        :disabled="uploading || busy"
        @change="uploadFile"
      />
      <small v-if="uploading" class="text-body-secondary">Загрузка...</small>
      <small class="text-body-secondary d-block">
        Ручная загрузка доступна администратору и менеджеру для совместимости со старыми схемами.
      </small>
    </div>

    <p v-if="message" class="text-success small mt-2 mb-0">{{ message }}</p>
    <p v-if="error" class="text-danger small mt-2 mb-0">{{ error }}</p>

    <SchemeCatalogModal
      v-if="catalogOpen"
      @close="catalogOpen = false"
      @select="chooseScheme"
      @request="openRequest"
    />
    <SchemeRequestForm
      v-if="requestOpen"
      :concert-id="concertId"
      @close="requestOpen = false"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue';
import SchemeCatalogModal from './SchemeCatalogModal.vue';
import SchemeRequestForm from './SchemeRequestForm.vue';
import {
  assignConcertScheme,
  fetchConcertSchemeAssignment,
  fetchHallSchemeSvg,
  uploadScheme,
  type ConcertSchemeAssignment,
  type HallScheme
} from '../services/api';
import { useAdminStore } from '../stores/adminStore';

const props = defineProps<{
  modelValue: string;
  concertId?: number | null;
  pendingScheme?: HallScheme | null;
}>();

const emit = defineEmits<{
  'update:modelValue': [value: string];
  'update:pendingScheme': [scheme: HallScheme | null];
  assigned: [assignment: ConcertSchemeAssignment];
}>();

const adminStore = useAdminStore();
const canUpload = computed(() =>
  adminStore.roles.includes('ROLE_ADMIN') || adminStore.roles.includes('ROLE_MANAGER')
);

const catalogOpen = ref(false);
const requestOpen = ref(false);

const openRequest = () => {
  catalogOpen.value = false;
  requestOpen.value = true;
};
const assignment = ref<ConcertSchemeAssignment | null>(null);
const busy = ref(false);
const uploading = ref(false);
const error = ref('');
const message = ref('');
const pendingPreview = ref('');

const previewUrl = computed(() => {
  if (props.pendingScheme && pendingPreview.value) return pendingPreview.value;
  return props.modelValue || '';
});

const loadAssignment = async () => {
  assignment.value = null;
  if (!props.concertId) return;
  try {
    assignment.value = await fetchConcertSchemeAssignment(props.concertId);
  } catch {
    assignment.value = null;
  }
};

watch(() => props.concertId, loadAssignment, { immediate: true });

watch(
  () => props.pendingScheme,
  async (scheme) => {
    if (pendingPreview.value) {
      URL.revokeObjectURL(pendingPreview.value);
      pendingPreview.value = '';
    }
    if (!scheme) return;
    try {
      const blob = await fetchHallSchemeSvg(scheme.id);
      pendingPreview.value = URL.createObjectURL(new Blob([blob], { type: 'image/svg+xml' }));
    } catch {
      pendingPreview.value = '';
    }
  },
  { immediate: true }
);

const chooseScheme = async (scheme: HallScheme) => {
  catalogOpen.value = false;
  error.value = '';
  message.value = '';
  if (!props.concertId) {
    emit('update:pendingScheme', scheme);
    return;
  }
  busy.value = true;
  try {
    const result = await assignConcertScheme(props.concertId, scheme.id);
    assignment.value = result;
    emit('update:pendingScheme', null);
    emit('update:modelValue', result.salesSchemeUrl || '');
    emit('assigned', result);
    message.value = `Схема «${scheme.name}» назначена мероприятию`;
  } catch (err: any) {
    error.value = err.response?.data?.message || 'Не удалось назначить схему';
  } finally {
    busy.value = false;
  }
};

const updateToLibraryVersion = async () => {
  if (!props.concertId || !assignment.value?.schemeId) return;
  if (!confirm('Заменить схему мероприятия новой версией из библиотеки?')) return;
  busy.value = true;
  error.value = '';
  try {
    const result = await assignConcertScheme(props.concertId, assignment.value.schemeId);
    assignment.value = result;
    emit('update:modelValue', result.salesSchemeUrl || '');
    emit('assigned', result);
    message.value = 'Схема мероприятия обновлена до версии из библиотеки';
  } catch (err: any) {
    error.value = err.response?.data?.message || 'Не удалось обновить схему';
  } finally {
    busy.value = false;
  }
};

const uploadFile = async (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  if (!file.name.toLowerCase().endsWith('.svg')) {
    error.value = 'Можно загрузить только файл SVG';
    input.value = '';
    return;
  }
  uploading.value = true;
  error.value = '';
  try {
    const url = await uploadScheme(file);
    emit('update:pendingScheme', null);
    emit('update:modelValue', url);
    assignment.value = assignment.value ? { ...assignment.value, schemeId: null, schemeName: null, updateAvailable: false } : null;
    message.value = 'SVG загружен. Он будет сохранён вместе с мероприятием';
  } catch (err: any) {
    error.value = 'Не удалось загрузить схему: ' + (err.response?.data?.message || err.message);
  } finally {
    uploading.value = false;
    input.value = '';
  }
};

const removeScheme = () => {
  emit('update:pendingScheme', null);
  emit('update:modelValue', '');
  assignment.value = assignment.value ? { ...assignment.value, schemeId: null, schemeName: null, updateAvailable: false } : null;
};

onBeforeUnmount(() => {
  if (pendingPreview.value) URL.revokeObjectURL(pendingPreview.value);
});

defineExpose({ loadAssignment });
</script>

<style scoped>
.picker-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-height: 36px;
  padding: 0 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
  color: #141414;
  font-weight: 600;
  text-decoration: none;
}

.picker-btn:hover:not(:disabled) {
  border-color: #dbff06;
  background: #dbff06;
  color: #000;
}

.picker-btn--primary {
  border-color: #0b0b0b;
  background: #0b0b0b;
  color: #fff;
}

.picker-btn--primary:hover:not(:disabled) {
  border-color: #dbff06;
  background: #dbff06;
  color: #000;
}

.picker-btn--danger {
  border-color: #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.picker-alert {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  padding: 10px 12px;
  border-radius: 14px;
  background: #fff8e6;
  color: #7a5410;
}

.scheme-preview {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  max-width: 420px;
  height: 240px;
  padding: 8px;
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  background: #f7f8f3;
}

.scheme-preview img {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
}
</style>
