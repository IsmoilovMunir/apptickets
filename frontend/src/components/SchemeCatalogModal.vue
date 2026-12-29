<template>
  <div class="catalog-backdrop" @click.self="emit('close')">
    <div class="catalog-dialog" role="dialog" aria-modal="true" aria-label="Выбор схемы из библиотеки">
      <div class="catalog-header">
        <h5 class="mb-0">Выбрать схему из библиотеки</h5>
        <button type="button" class="btn-close" aria-label="Закрыть" @click="emit('close')"></button>
      </div>
      <div class="catalog-body">
        <div class="d-flex gap-2 mb-3">
          <input
            v-model="query"
            type="search"
            class="form-control"
            placeholder="Поиск по названию или площадке"
          />
        </div>
        <p v-if="error" class="text-danger">{{ error }}</p>
        <div v-if="loading" class="text-center py-5">
          <div class="spinner-border text-primary" role="status"></div>
        </div>
        <div v-else-if="filtered.length === 0" class="text-center text-body-secondary py-5">
          Опубликованных схем по этому запросу нет.
        </div>
        <div v-else class="catalog-grid">
          <div v-for="scheme in filtered" :key="scheme.id" class="catalog-card">
            <button type="button" class="catalog-preview" @click="enlarged = scheme" title="Увеличить">
              <img v-if="previews[scheme.id]" :src="previews[scheme.id]" :alt="scheme.name" />
              <span v-else class="text-body-secondary small">Нет изображения</span>
            </button>
            <div class="p-2">
              <div class="fw-semibold">{{ scheme.name }}</div>
              <div class="small text-body-secondary">
                {{ [scheme.venue, scheme.city].filter(Boolean).join(', ') || 'Площадка не указана' }}
              </div>
              <div class="small text-body-secondary">
                Столов: {{ scheme.tablesCount }} · Мест: {{ scheme.seatsCount }}
                <template v-if="scheme.hasDanceFloor">
                  · Танцпол<span v-if="scheme.danceFloorCapacity">: {{ scheme.danceFloorCapacity }}</span>
                </template>
              </div>
              <div class="d-flex gap-2 mt-2">
                <button type="button" class="catalog-btn catalog-btn--primary" @click="emit('select', scheme)">
                  Выбрать
                </button>
                <button type="button" class="catalog-btn" @click="enlarged = scheme">
                  Увеличить
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>
      <div class="catalog-footer">
        <button type="button" class="catalog-btn" @click="emit('request')">
          <i class="bi bi-send me-1"></i>Не нашли нужную схему? Отправить заявку
        </button>
      </div>

      <div v-if="enlarged" class="catalog-backdrop catalog-enlarged" @click.self="enlarged = null">
        <div class="enlarged-dialog">
          <div class="catalog-header">
            <h5 class="mb-0">{{ enlarged.name }}</h5>
            <button type="button" class="btn-close" aria-label="Закрыть" @click="enlarged = null"></button>
          </div>
          <div class="enlarged-preview">
            <img v-if="previews[enlarged.id]" :src="previews[enlarged.id]" :alt="enlarged.name" />
          </div>
          <div class="p-3 d-flex justify-content-end gap-2">
            <button type="button" class="catalog-btn" @click="enlarged = null">Назад</button>
            <button type="button" class="catalog-btn catalog-btn--primary" @click="emit('select', enlarged)">Выбрать эту схему</button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { fetchHallSchemes, fetchHallSchemeSvg, type HallScheme } from '../services/api';

const emit = defineEmits<{
  close: [];
  select: [scheme: HallScheme];
  request: [];
}>();

const schemes = ref<HallScheme[]>([]);
const loading = ref(false);
const error = ref('');
const query = ref('');
const enlarged = ref<HallScheme | null>(null);
const previews = reactive<Record<number, string>>({});

const filtered = computed(() => {
  const text = query.value.trim().toLocaleLowerCase('ru');
  const published = schemes.value.filter((scheme) => scheme.status === 'PUBLISHED');
  if (!text) return published;
  return published.filter((scheme) =>
    [scheme.name, scheme.venue, scheme.city].some((value) => (value || '').toLocaleLowerCase('ru').includes(text))
  );
});

const loadPreview = async (scheme: HallScheme) => {
  if (!scheme.hasSvg) return;
  try {
    const blob = await fetchHallSchemeSvg(scheme.id);
    previews[scheme.id] = URL.createObjectURL(new Blob([blob], { type: 'image/svg+xml' }));
  } catch {
    // Карточка остаётся доступной без изображения.
  }
};

onMounted(async () => {
  loading.value = true;
  try {
    schemes.value = await fetchHallSchemes({ status: 'PUBLISHED' });
    await Promise.all(schemes.value.filter((scheme) => scheme.status === 'PUBLISHED').map(loadPreview));
  } catch (err: any) {
    error.value = err.response?.data?.message || 'Не удалось загрузить библиотеку схем';
  } finally {
    loading.value = false;
  }
});

onBeforeUnmount(() => {
  Object.values(previews).forEach((url) => URL.revokeObjectURL(url));
});
</script>

<style scoped>
.catalog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 1080;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  background: rgba(0, 0, 0, 0.5);
}

.catalog-dialog,
.enlarged-dialog {
  display: flex;
  flex-direction: column;
  width: min(1100px, 100%);
  max-height: calc(100vh - 32px);
  overflow: hidden;
  background: #fff;
  border-radius: 18px;
}

.catalog-btn {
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
}

.catalog-btn:hover {
  border-color: #dbff06;
  background: #dbff06;
  color: #000;
}

.catalog-btn--primary {
  border-color: #0b0b0b;
  background: #0b0b0b;
  color: #fff;
}

.catalog-btn--primary:hover {
  border-color: #dbff06;
  background: #dbff06;
  color: #000;
}

.catalog-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 18px;
  border-bottom: 1px solid var(--bs-border-color, #dee2e6);
}

.catalog-body {
  padding: 18px;
  overflow: auto;
}

.catalog-footer {
  display: flex;
  justify-content: center;
  padding: 12px 18px;
  border-top: 1px solid var(--bs-border-color, #dee2e6);
}

.catalog-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(230px, 1fr));
  gap: 16px;
}

.catalog-card {
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  overflow: hidden;
}

.catalog-preview {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 170px;
  padding: 8px;
  border: 0;
  border-bottom: 1px solid var(--bs-border-color, #dee2e6);
  background: #f5f6f8;
}

.catalog-preview img,
.enlarged-preview img {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
}

.catalog-enlarged {
  z-index: 1090;
}

.enlarged-preview {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 300px;
  padding: 16px;
  overflow: auto;
  background: #f5f6f8;
}

.enlarged-preview img {
  max-height: calc(100vh - 220px);
}
</style>
