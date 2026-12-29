<template>
  <section class="library">
    <div class="library__inner">
      <header class="library__header">
        <div>
          <h1>Библиотека схем</h1>
          <p v-if="canManage">Схемы залов, которые организаторы выбирают для мероприятий. Создайте схему в редакторе или импортируйте SVG из Figma.</p>
          <p v-else>Опубликованные схемы залов. Выберите подходящую при создании мероприятия или отправьте заявку на новую схему.</p>
        </div>
        <div class="library__actions">
          <button type="button" class="lib-btn lib-btn--ghost" :disabled="loading" @click="load">
            <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
            Обновить
          </button>
          <button v-if="canManage" type="button" class="lib-btn lib-btn--ghost" @click="showImport = !showImport; showCreate = false">
            <i class="bi bi-upload"></i>
            Импортировать SVG
          </button>
          <button v-if="canManage" type="button" class="lib-btn lib-btn--primary" @click="showCreate = !showCreate; showImport = false">
            <i class="bi bi-plus-lg"></i>
            Новая схема
          </button>
          <RouterLink v-if="!canManage && isAuthenticated" class="lib-btn lib-btn--ghost" to="/admin/my-scheme-requests">
            <i class="bi bi-inbox"></i>
            Мои заявки
          </RouterLink>
          <RouterLink v-if="canManage && isAuthenticated" class="lib-btn lib-btn--ghost" to="/admin/scheme-requests">
            <i class="bi bi-inbox"></i>
            Заявки на схемы
          </RouterLink>
          <button v-if="!canManage && isAuthenticated" type="button" class="lib-btn lib-btn--primary" @click="requestOpen = true">
            <i class="bi bi-send"></i>
            Запросить новую схему
          </button>
        </div>
        <SchemeRequestForm v-if="requestOpen" @close="requestOpen = false" />
      </header>

      <div v-if="!isAuthenticated" class="alert alert-warning">Войдите в админку, чтобы открыть библиотеку схем.</div>

      <template v-else>
        <div v-if="canManage && showImport" class="library-form">
          <div>
            <h2>Импорт схемы из SVG</h2>
            <form class="row g-3" @submit.prevent="submitImport">
              <div class="col-md-6">
                <label class="form-label">Файл SVG *</label>
                <input
                  ref="importInput"
                  type="file"
                  class="form-control"
                  accept=".svg,image/svg+xml"
                  required
                  @change="onImportFile"
                />
              </div>
              <div class="col-md-6">
                <label class="form-label">Название *</label>
                <input v-model="importForm.name" class="form-control" required maxlength="255" placeholder="Банкетный зал, 50 столов" />
              </div>
              <div class="col-12">
                <VenuePicker
                  :model-value="importForm.venueId"
                  :match-name="importForm.venue"
                  @update:model-value="importForm.venueId = $event"
                  @apply="(venue) => applySchemeVenue(importForm, venue)"
                />
              </div>
              <div class="col-md-6">
                <label class="form-label">Площадка</label>
                <input v-model="importForm.venue" class="form-control" maxlength="255" />
              </div>
              <div class="col-md-6">
                <label class="form-label">Город</label>
                <input v-model="importForm.city" class="form-control" maxlength="255" />
              </div>
              <div class="col-12">
                <label class="form-label">Описание</label>
                <textarea v-model="importForm.description" class="form-control" rows="2" maxlength="5000"></textarea>
              </div>
              <div class="col-12 d-flex gap-2">
                <button class="lib-btn lib-btn--primary" :disabled="importing || !importFile">
                  <span v-if="importing" class="spinner-border spinner-border-sm me-2"></span>
                  Добавить в библиотеку
                </button>
                <button type="button" class="lib-btn lib-btn--ghost" @click="showImport = false">Отмена</button>
              </div>
              <div v-if="importError" class="col-12 text-danger">{{ importError }}</div>
            </form>
          </div>
        </div>

        <div v-if="canManage && showCreate" class="library-form">
          <div>
            <h2>Новая схема в редакторе</h2>
            <form class="row g-3" @submit.prevent="submitCreate">
              <div class="col-md-6">
                <label class="form-label">Название *</label>
                <input v-model="createForm.name" class="form-control" required maxlength="255" placeholder="Банкетный зал, 50 столов" />
              </div>
              <div class="col-12">
                <VenuePicker
                  :model-value="createForm.venueId"
                  :match-name="createForm.venue"
                  @update:model-value="createForm.venueId = $event"
                  @apply="(venue) => applySchemeVenue(createForm, venue)"
                />
              </div>
              <div class="col-md-3">
                <label class="form-label">Площадка</label>
                <input v-model="createForm.venue" class="form-control" maxlength="255" />
              </div>
              <div class="col-md-3">
                <label class="form-label">Город</label>
                <input v-model="createForm.city" class="form-control" maxlength="255" />
              </div>
              <div class="col-12">
                <label class="form-label">Описание</label>
                <textarea v-model="createForm.description" class="form-control" rows="2" maxlength="5000"></textarea>
              </div>
              <div class="col-12 d-flex gap-2">
                <button class="lib-btn lib-btn--primary" :disabled="creating || !createForm.name.trim()">
                  <span v-if="creating" class="spinner-border spinner-border-sm me-2"></span>
                  Создать и открыть редактор
                </button>
                <button type="button" class="lib-btn lib-btn--ghost" @click="showCreate = false">Отмена</button>
              </div>
              <div v-if="createError" class="col-12 text-danger">{{ createError }}</div>
            </form>
          </div>
        </div>

        <div class="library-toolbar">
          <div v-if="canManage" class="library-tabs" role="tablist" aria-label="Статус схемы">
            <button
              v-for="option in statusOptions"
              :key="option.value"
              type="button"
              role="tab"
              class="library-tabs__item"
              :class="{ 'is-active': statusFilter === option.value }"
              :aria-selected="statusFilter === option.value"
              @click="statusFilter = option.value; load()"
            >
              {{ option.label }}
              <span>{{ statusCounts[option.value] ?? 0 }}</span>
            </button>
          </div>
          <label class="library-search">
            <i class="bi bi-search"></i>
            <input
              v-model="query"
              type="search"
              placeholder="Название, площадка, город или зона"
              aria-label="Поиск схем"
              @keyup.enter="load"
            />
            <button v-if="query" type="button" aria-label="Очистить поиск" @click="query = ''; load()">
              <i class="bi bi-x"></i>
            </button>
          </label>
        </div>

        <div v-if="notice" class="library-alert library-alert--success"><i class="bi bi-check-circle"></i>{{ notice }}</div>
        <div v-if="error" class="library-alert library-alert--error"><i class="bi bi-exclamation-triangle"></i>{{ error }}</div>

        <div v-if="loading && schemes.length === 0" class="library-grid">
          <div v-for="n in 3" :key="n" class="scheme-card scheme-card--skeleton"></div>
        </div>
        <div v-else-if="!error && filteredSchemes.length === 0" class="library-empty">
          <span><i class="bi bi-collection"></i></span>
          <h2>{{ schemes.length ? 'Схемы не найдены' : 'В библиотеке пока нет схем' }}</h2>
          <p v-if="schemes.length">Измените поисковый запрос или фильтр статуса.</p>
          <p v-else-if="canManage">Создайте новую схему в редакторе или импортируйте SVG, подготовленный в Figma.</p>
          <p v-else>Когда администратор опубликует схему, она появится здесь. Если нужной схемы нет, отправьте заявку с образцом.</p>
        </div>

        <div v-else class="library-grid" @click="openMenu = null">
          <article v-for="scheme in filteredSchemes" :key="scheme.id" class="scheme-card">
            <button type="button" class="scheme-preview" :disabled="!scheme.hasSvg" :aria-label="`Открыть схему ${scheme.name}`" @click="openDetails(scheme)">
              <img v-if="previews[scheme.id]" :src="previews[scheme.id]" :alt="`Миниатюра схемы ${scheme.name}`" />
              <span v-else>
                <i class="bi bi-grid-3x3-gap"></i>
                {{ scheme.hasSvg ? 'Загрузка миниатюры…' : 'SVG ещё не добавлен' }}
              </span>
              <span class="scheme-status" :class="`scheme-status--${scheme.status.toLowerCase()}`">
                {{ statusLabel(scheme.status) }}
              </span>
            </button>

            <div class="scheme-card__body">
              <h2>{{ scheme.name }}</h2>
              <p class="scheme-card__venue">
                <i class="bi bi-geo-alt"></i>
                {{ [scheme.venue, scheme.city].filter(Boolean).join(', ') || 'Площадка не указана' }}
              </p>

              <dl class="scheme-card__stats">
                <div>
                  <dt>Мест</dt>
                  <dd>{{ scheme.seatsCount }}</dd>
                </div>
                <div>
                  <dt>Ряды / столы</dt>
                  <dd>{{ scheme.tablesCount }}</dd>
                </div>
                <div>
                  <dt>Танцпол</dt>
                  <dd>{{ scheme.hasDanceFloor ? (scheme.danceFloorCapacity ? scheme.danceFloorCapacity : 'есть') : 'нет' }}</dd>
                </div>
              </dl>

              <div class="scheme-card__zones">
                <span class="scheme-card__zones-label">Зоны</span>
                <div v-if="zones[scheme.id]?.length" class="scheme-card__zone-list">
                  <span v-for="zone in zones[scheme.id]" :key="zone">{{ zone }}</span>
                </div>
                <span v-else class="scheme-card__muted">{{ previews[scheme.id] || !scheme.hasSvg ? 'Зоны не выделены' : 'Загрузка…' }}</span>
              </div>

              <div class="scheme-card__check">
                <span v-if="scheme.errorsCount" class="scheme-check scheme-check--error">
                  <i class="bi bi-exclamation-circle"></i>Ошибок разметки: {{ scheme.errorsCount }}
                </span>
                <span v-else-if="scheme.hasSvg" class="scheme-check scheme-check--ok">
                  <i class="bi bi-check-circle"></i>Разметка без ошибок
                </span>
                <span v-if="scheme.warningsCount" class="scheme-check scheme-check--warning">
                  <i class="bi bi-exclamation-triangle"></i>Предупреждений: {{ scheme.warningsCount }}
                </span>
                <span class="scheme-card__muted">Версия {{ scheme.version }}</span>
              </div>

              <div class="scheme-card__actions">
                <button type="button" class="lib-btn lib-btn--ghost lib-btn--small" @click="openDetails(scheme)">
                  <i class="bi bi-eye"></i>
                  Просмотр
                </button>
                <RouterLink v-if="canManage" class="lib-btn lib-btn--primary lib-btn--small" :to="`/admin/schemes/${scheme.id}/edit`">
                  <i class="bi bi-pencil-square"></i>
                  {{ scheme.sourceType === 'IMPORT' ? 'Разметить' : 'Редактор' }}
                </RouterLink>
                <button
                  v-if="canManage && scheme.status !== 'PUBLISHED' && scheme.status !== 'ARCHIVED'"
                  type="button"
                  class="lib-btn lib-btn--ghost lib-btn--small"
                  :disabled="!scheme.publishable || busyId === scheme.id"
                  :title="scheme.publishable ? 'Опубликовать' : 'Сначала исправьте ошибки разметки'"
                  @click="changeStatus(scheme, 'publish')"
                >
                  Опубликовать
                </button>
                <div v-if="canManage || scheme.hasSvg" class="scheme-menu">
                  <button
                    type="button"
                    class="scheme-menu__toggle"
                    :aria-label="`Другие действия: ${scheme.name}`"
                    :aria-expanded="openMenu === scheme.id"
                    @click.stop="openMenu = openMenu === scheme.id ? null : scheme.id"
                  >
                    <i class="bi bi-three-dots"></i>
                  </button>
                  <div v-if="openMenu === scheme.id" class="scheme-menu__list" @click.stop>
                    <button v-if="scheme.hasSvg" type="button" @click="download(scheme); openMenu = null">
                      <i class="bi bi-download"></i>Скачать SVG
                    </button>
                    <template v-if="canManage">
                      <button v-if="scheme.status === 'PUBLISHED'" type="button" :disabled="busyId === scheme.id" @click="changeStatus(scheme, 'unpublish'); openMenu = null">
                        <i class="bi bi-eye-slash"></i>Снять с публикации
                      </button>
                      <button type="button" :disabled="busyId === scheme.id" @click="duplicate(scheme); openMenu = null">
                        <i class="bi bi-copy"></i>Создать копию
                      </button>
                      <button v-if="scheme.status !== 'ARCHIVED'" type="button" class="is-danger" :disabled="busyId === scheme.id" @click="changeStatus(scheme, 'archive'); openMenu = null">
                        <i class="bi bi-archive"></i>В архив
                      </button>
                      <button v-else type="button" :disabled="busyId === scheme.id" @click="changeStatus(scheme, 'restore'); openMenu = null">
                        <i class="bi bi-arrow-counterclockwise"></i>Вернуть из архива
                      </button>
                    </template>
                  </div>
                </div>
              </div>
            </div>
          </article>
        </div>
      </template>

      <div v-if="details" class="modal-backdrop-custom" @click.self="closeDetails">
        <div class="modal-dialog-custom card border-0 shadow">
          <div class="card-header bg-white d-flex justify-content-between align-items-center">
            <div>
              <h3 class="h5 mb-0">{{ details.name }}</h3>
              <span class="scheme-status scheme-status--inline" :class="`scheme-status--${details.status.toLowerCase()}`">{{ statusLabel(details.status) }}</span>
            </div>
            <button type="button" class="btn-close" aria-label="Закрыть" @click="closeDetails"></button>
          </div>
          <div class="card-body modal-body-custom">
            <div class="row g-4">
              <div class="col-lg-7">
                <div class="scheme-preview scheme-preview-large">
                  <img v-if="previews[details.id]" :src="previews[details.id]" :alt="details.name" />
                  <span v-else class="text-body-secondary">{{ details.hasSvg ? 'Загрузка превью…' : 'SVG ещё не добавлен' }}</span>
                </div>
              </div>
              <div class="col-lg-5">
                <form v-if="canManage" class="row g-2 mb-3" @submit.prevent="saveDetails">
                  <div class="col-12">
                    <label class="form-label small mb-1">Название</label>
                    <input v-model="editForm.name" class="form-control form-control-sm" required maxlength="255" />
                  </div>
                  <div class="col-12">
                    <VenuePicker
                      :model-value="editForm.venueId"
                      :match-name="editForm.venue"
                      @update:model-value="editForm.venueId = $event"
                      @apply="(venue) => applySchemeVenue(editForm, venue)"
                    />
                  </div>
                  <div class="col-6">
                    <label class="form-label small mb-1">Площадка</label>
                    <input v-model="editForm.venue" class="form-control form-control-sm" maxlength="255" />
                  </div>
                  <div class="col-6">
                    <label class="form-label small mb-1">Город</label>
                    <input v-model="editForm.city" class="form-control form-control-sm" maxlength="255" />
                  </div>
                  <div class="col-12">
                    <label class="form-label small mb-1">Описание</label>
                    <textarea v-model="editForm.description" class="form-control form-control-sm" rows="2" maxlength="5000"></textarea>
                  </div>
                  <div class="col-12 d-flex flex-wrap gap-2 align-items-center">
                    <button class="lib-btn lib-btn--primary lib-btn--small" :disabled="savingDetails">Сохранить данные</button>
                    <RouterLink class="lib-btn lib-btn--ghost lib-btn--small" :to="`/admin/schemes/${details.id}/edit`">
                      <i class="bi bi-pencil-square me-1"></i>{{ details.sourceType === 'IMPORT' ? 'Разметить в редакторе' : 'Открыть редактор' }}
                    </RouterLink>
                    <label class="lib-btn lib-btn--ghost lib-btn--small mb-0">
                      Заменить SVG
                      <input type="file" class="d-none" accept=".svg,image/svg+xml" @change="replaceSvg" />
                    </label>
                  </div>
                  <div v-if="detailsMessage" class="col-12 small" :class="detailsError ? 'text-danger' : 'text-success'">
                    {{ detailsMessage }}
                  </div>
                </form>
                <div v-else class="mb-3 small">
                  <div>{{ [details.venue, details.city].filter(Boolean).join(', ') }}</div>
                  <div v-if="details.description" class="text-body-secondary">{{ details.description }}</div>
                </div>

                <div class="scheme-card__zones mb-3">
                  <span class="scheme-card__zones-label">Зоны</span>
                  <div v-if="zones[details.id]?.length" class="scheme-card__zone-list">
                    <span v-for="zone in zones[details.id]" :key="zone">{{ zone }}</span>
                  </div>
                  <span v-else class="scheme-card__muted">Зоны не выделены</span>
                </div>

                <template v-if="details.layout">
                  <h4 class="h6">Проверка разметки</h4>
                  <div class="small mb-2">
                    Столов: {{ details.layout.tablesCount }} · Мест: {{ details.layout.seatsCount }}
                    <span v-if="details.layout.hasDanceFloor">
                      · Танцпол<span v-if="details.layout.danceFloorCapacity">, вместимость {{ details.layout.danceFloorCapacity }}</span>
                    </span>
                  </div>
                  <div v-if="details.layout.errors.length" class="alert alert-danger py-2 small">
                    <div class="fw-semibold mb-1">Ошибки, публикация запрещена</div>
                    <ul class="mb-0 ps-3">
                      <li v-for="(issue, index) in details.layout.errors" :key="'e' + index">{{ issue.message }}</li>
                    </ul>
                  </div>
                  <div v-else-if="details.hasSvg" class="alert alert-success py-2 small">Ошибок разметки нет.</div>
                  <div v-if="details.layout.warnings.length" class="alert alert-warning py-2 small">
                    <div class="fw-semibold mb-1">Предупреждения</div>
                    <ul class="mb-0 ps-3">
                      <li v-for="(issue, index) in details.layout.warnings" :key="'w' + index">{{ issue.message }}</li>
                    </ul>
                  </div>

                  <div v-if="details.layout.tables.length" class="table-responsive tables-list">
                    <table class="table table-sm small mb-0">
                      <thead>
                        <tr>
                          <th>Стол</th>
                          <th>Стульев</th>
                          <th>Номера стульев</th>
                        </tr>
                      </thead>
                      <tbody>
                        <tr v-for="table in details.layout.tables" :key="table.tableNumber">
                          <td>{{ table.tableNumber }}</td>
                          <td>{{ table.chairsCount }}</td>
                          <td>{{ table.chairs.join(', ') }}</td>
                        </tr>
                      </tbody>
                    </table>
                  </div>
                </template>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { RouterLink, useRouter } from 'vue-router';
import {
  changeHallSchemeStatus,
  createHallScheme,
  duplicateHallScheme,
  fetchHallScheme,
  fetchHallSchemeSvg,
  fetchHallSchemes,
  importHallScheme,
  replaceHallSchemeSvg,
  updateHallScheme
} from '../services/api';
import type { HallScheme, HallSchemeStatus } from '../services/api';
import { useAdminStore } from '../stores/adminStore';
import SchemeRequestForm from '../components/SchemeRequestForm.vue';
import VenuePicker from '../components/VenuePicker.vue';
import type { Venue } from '../types';

const requestOpen = ref(false);

const adminStore = useAdminStore();
const isAuthenticated = computed(() => !!adminStore.token);
const canManage = computed(() => adminStore.roles.includes('ROLE_ADMIN') || adminStore.roles.includes('ROLE_MANAGER'));

const schemes = ref<HallScheme[]>([]);
const loading = ref(false);
const error = ref('');
const notice = ref('');
const query = ref('');
const statusFilter = ref('ALL');
const busyId = ref<number | null>(null);
const previews = reactive<Record<number, string>>({});
const zones = reactive<Record<number, string[]>>({});
const openMenu = ref<number | null>(null);
const allSchemes = ref<HallScheme[]>([]);

const statusCounts = computed<Record<string, number>>(() => {
  const counts: Record<string, number> = { ALL: allSchemes.value.length, DRAFT: 0, PUBLISHED: 0, ARCHIVED: 0 };
  allSchemes.value.forEach((scheme) => {
    counts[scheme.status] = (counts[scheme.status] || 0) + 1;
  });
  return counts;
});

const filteredSchemes = computed(() => {
  const value = query.value.trim().toLocaleLowerCase('ru-RU');
  if (!value) return schemes.value;
  return schemes.value.filter((scheme) =>
    [scheme.name, scheme.venue, scheme.city, ...(zones[scheme.id] || [])]
      .filter(Boolean)
      .some((part) => String(part).toLocaleLowerCase('ru-RU').includes(value))
  );
});

const readZones = (svg: string) => {
  const names: string[] = [];
  const document = new DOMParser().parseFromString(svg, 'image/svg+xml');
  document.querySelectorAll('[data-zone-name], [data-zone]').forEach((element) => {
    const name = (element.getAttribute('data-zone-name') || element.getAttribute('data-zone') || '').trim();
    if (name && !names.includes(name)) names.push(name);
  });
  return names;
};

const statusOptions = [
  { value: 'ALL', label: 'Все' },
  { value: 'DRAFT', label: 'Черновики' },
  { value: 'PUBLISHED', label: 'Опубликованные' },
  { value: 'ARCHIVED', label: 'Архив' }
];

const router = useRouter();
const showCreate = ref(false);
const creating = ref(false);
const createError = ref('');
const createForm = reactive({ name: '', venue: '', city: '', description: '', venueId: null as number | null });

const applySchemeVenue = (
  form: { venue: string; city: string; venueId: number | null },
  venue: Venue | null
) => {
  if (!venue) {
    form.venueId = null;
    return;
  }
  form.venueId = venue.id > 0 ? venue.id : null;
  form.venue = venue.name;
  form.city = venue.city || form.city;
};

const submitCreate = async () => {
  if (!createForm.name.trim()) return;
  creating.value = true;
  createError.value = '';
  try {
    const created = await createHallScheme({
      ...createForm,
      name: createForm.name.trim(),
      venueId: createForm.venueId && createForm.venueId > 0 ? createForm.venueId : 0
    });
    showCreate.value = false;
    createForm.name = '';
    createForm.venue = '';
    createForm.city = '';
    createForm.venueId = null;
    createForm.description = '';
    await router.push(`/admin/schemes/${created.id}/edit`);
  } catch (err) {
    createError.value = messageOf(err);
  } finally {
    creating.value = false;
  }
};

const showImport = ref(false);
const importing = ref(false);
const importError = ref('');
const importFile = ref<File | null>(null);
const importInput = ref<HTMLInputElement | null>(null);
const importForm = reactive({ name: '', venue: '', city: '', description: '', venueId: null as number | null });

const details = ref<HallScheme | null>(null);
const savingDetails = ref(false);
const detailsMessage = ref('');
const detailsError = ref(false);
const editForm = reactive({ name: '', venue: '', city: '', description: '', venueId: null as number | null });

const statusLabel = (status: HallSchemeStatus) =>
  ({ DRAFT: 'Черновик', PUBLISHED: 'Опубликована', ARCHIVED: 'В архиве' })[status] || status;

const messageOf = (err: unknown) => {
  const data = (err as { response?: { data?: { message?: string; error?: string } } })?.response?.data;
  return data?.message || data?.error || 'Не удалось выполнить запрос';
};

const loadPreview = async (scheme: HallScheme) => {
  if (!scheme.hasSvg) return;
  if (previews[scheme.id]) {
    URL.revokeObjectURL(previews[scheme.id]);
    delete previews[scheme.id];
  }
  try {
    const blob = await fetchHallSchemeSvg(scheme.id);
    previews[scheme.id] = URL.createObjectURL(new Blob([blob], { type: 'image/svg+xml' }));
    zones[scheme.id] = readZones(await blob.text());
  } catch {
    // Превью необязательно для работы со списком.
  }
};

const load = async () => {
  if (!isAuthenticated.value) return;
  loading.value = true;
  error.value = '';
  try {
    const loaded = await fetchHallSchemes({
      status: canManage.value ? 'ALL' : 'PUBLISHED'
    });
    allSchemes.value = loaded;
    schemes.value = canManage.value && statusFilter.value !== 'ALL'
      ? loaded.filter((scheme) => scheme.status === statusFilter.value)
      : loaded;
    await Promise.all(loaded.map(loadPreview));
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
};

const onImportFile = (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0] || null;
  importFile.value = file;
  if (file && !importForm.name.trim()) {
    importForm.name = file.name.replace(/\.svg$/i, '');
  }
};

const submitImport = async () => {
  if (!importFile.value) return;
  if (!importFile.value.name.toLowerCase().endsWith('.svg')) {
    importError.value = 'Можно импортировать только файл SVG';
    return;
  }
  importing.value = true;
  importError.value = '';
  try {
    const created = await importHallScheme(importFile.value, {
      ...importForm,
      venueId: importForm.venueId && importForm.venueId > 0 ? importForm.venueId : null
    });
    notice.value = created.errorsCount
      ? `Схема «${created.name}» добавлена как черновик. В разметке есть ошибки: ${created.errorsCount}.`
      : `Схема «${created.name}» добавлена в библиотеку.`;
    showImport.value = false;
    importFile.value = null;
    importForm.name = '';
    importForm.venue = '';
    importForm.city = '';
    importForm.venueId = null;
    importForm.description = '';
    if (importInput.value) importInput.value.value = '';
    await load();
    await openDetails(created);
  } catch (err) {
    importError.value = messageOf(err);
  } finally {
    importing.value = false;
  }
};

const replaceInList = (scheme: HallScheme) => {
  const index = schemes.value.findIndex((item) => item.id === scheme.id);
  if (index >= 0) {
    schemes.value.splice(index, 1, { ...schemes.value[index], ...scheme, layout: schemes.value[index].layout });
  }
};

const openDetails = async (scheme: HallScheme) => {
  detailsMessage.value = '';
  detailsError.value = false;
  try {
    details.value = await fetchHallScheme(scheme.id);
    editForm.name = details.value.name;
    editForm.venue = details.value.venue || '';
    editForm.city = details.value.city || '';
    editForm.venueId = details.value.venueId ?? null;
    editForm.description = details.value.description || '';
    await loadPreview(details.value);
  } catch (err) {
    error.value = messageOf(err);
  }
};

const closeDetails = () => {
  details.value = null;
};

const saveDetails = async () => {
  if (!details.value) return;
  savingDetails.value = true;
  detailsMessage.value = '';
  try {
    const saved = await updateHallScheme(details.value.id, {
      ...editForm,
      venueId: editForm.venueId && editForm.venueId > 0 ? editForm.venueId : 0
    });
    details.value = { ...saved, layout: saved.layout || details.value.layout };
    replaceInList(saved);
    detailsError.value = false;
    detailsMessage.value = 'Данные схемы сохранены';
  } catch (err) {
    detailsError.value = true;
    detailsMessage.value = messageOf(err);
  } finally {
    savingDetails.value = false;
  }
};

const replaceSvg = async (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file || !details.value) return;
  detailsMessage.value = '';
  try {
    const saved = await replaceHallSchemeSvg(details.value.id, file);
    details.value = saved;
    replaceInList(saved);
    await loadPreview(saved);
    detailsError.value = false;
    detailsMessage.value = 'SVG заменён, разметка проверена заново';
  } catch (err) {
    detailsError.value = true;
    detailsMessage.value = messageOf(err);
  } finally {
    input.value = '';
  }
};

const changeStatus = async (scheme: HallScheme, action: 'publish' | 'unpublish' | 'archive' | 'restore') => {
  if (action === 'archive' && !window.confirm(`Отправить схему «${scheme.name}» в архив?`)) return;
  busyId.value = scheme.id;
  error.value = '';
  notice.value = '';
  try {
    const saved = await changeHallSchemeStatus(scheme.id, action);
    const labels = {
      publish: 'опубликована',
      unpublish: 'снята с публикации',
      archive: 'отправлена в архив',
      restore: 'возвращена из архива в черновики'
    };
    notice.value = `Схема «${saved.name}» ${labels[action]}.`;
    await load();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    busyId.value = null;
  }
};

const duplicate = async (scheme: HallScheme) => {
  busyId.value = scheme.id;
  error.value = '';
  try {
    const copy = await duplicateHallScheme(scheme.id);
    notice.value = `Создана копия «${copy.name}».`;
    await load();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    busyId.value = null;
  }
};

const download = async (scheme: HallScheme) => {
  try {
    const blob = await fetchHallSchemeSvg(scheme.id, true);
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `${scheme.name}.svg`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    URL.revokeObjectURL(url);
  } catch (err) {
    error.value = messageOf(err);
  }
};

onMounted(load);

onBeforeUnmount(() => {
  Object.values(previews).forEach((url) => URL.revokeObjectURL(url));
});
</script>

<style scoped>
.library {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}

.library__header {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 22px;
}

.library__header h1 {
  margin: 0 0 6px;
  font-size: 1.7rem;
  font-weight: 700;
}

.library__header p {
  max-width: 680px;
  margin: 0;
  color: #6d716a;
}

.library__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.lib-btn {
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

.lib-btn--small {
  min-height: 36px;
  padding: 0 12px;
  font-size: 0.84rem;
}

.lib-btn--primary {
  background: var(--ink);
  color: #fff;
}

.lib-btn--primary:hover:not(:disabled) {
  background: var(--lime);
  color: #000;
}

.lib-btn--ghost {
  border-color: #dedfd9;
  background: #fff;
  color: #141414;
}

.lib-btn--ghost:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
}

.lib-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.library-form {
  margin-bottom: 18px;
  padding: 20px 22px;
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.library-form h2 {
  margin: 0 0 14px;
  font-size: 1.1rem;
}

.library-form :deep(.btn-primary),
.modal-dialog-custom :deep(.btn-primary) {
  border-color: var(--ink);
  background: var(--ink);
  color: #fff;
}

.library-form :deep(.btn-primary:hover),
.modal-dialog-custom :deep(.btn-primary:hover) {
  border-color: var(--lime);
  background: var(--lime);
  color: #000;
}

.library-form :deep(.form-control) {
  border-radius: 12px;
}

.library-toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}

.library-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 4px;
  border: 1px solid #e3e4de;
  border-radius: 14px;
  background: #fff;
}

.library-tabs__item {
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

.library-tabs__item span {
  min-width: 22px;
  padding: 0 6px;
  border-radius: 999px;
  background: #eef0e8;
  font-size: 0.76rem;
}

.library-tabs__item.is-active {
  background: var(--ink);
  color: #fff;
}

.library-tabs__item.is-active span {
  background: var(--lime);
  color: #000;
}

.library-search {
  position: relative;
  display: flex;
  flex: 1 1 260px;
  max-width: 380px;
  align-items: center;
  margin: 0 0 0 auto;
}

.library-search > i {
  position: absolute;
  left: 13px;
  color: #8a8e85;
}

.library-search input {
  width: 100%;
  min-height: 42px;
  padding: 8px 36px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
  outline: none;
}

.library-search input::-webkit-search-cancel-button {
  display: none;
}

.library-search input:focus {
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.library-search button {
  position: absolute;
  right: 8px;
  border: 0;
  background: transparent;
  font-size: 1.1rem;
}

.library-alert {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
  padding: 12px 16px;
  border-radius: 14px;
}

.library-alert--success {
  border: 1px solid #cfe8a1;
  background: #f7fbd9;
  color: #2f3b08;
}

.library-alert--error {
  border: 1px solid #f1c4c0;
  background: #fff4f3;
  color: #9f231b;
}

.library-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 16px;
}

.scheme-card {
  display: flex;
  flex-direction: column;
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  background: #fff;
}

.scheme-card:hover {
  border-color: #c9cbc2;
  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.06);
}

.scheme-card--skeleton {
  min-height: 420px;
  background: linear-gradient(90deg, #f4f5f0 25%, #eceee7 50%, #f4f5f0 75%);
}

.scheme-card__body {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 12px;
  padding: 16px 18px 18px;
}

.scheme-card__body h2 {
  margin: 0;
  font-size: 1.08rem;
  font-weight: 700;
  line-height: 1.35;
}

.scheme-card__venue {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: -6px 0 0;
  color: #6d716a;
  font-size: 0.88rem;
}

.scheme-card__stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin: 0;
}

.scheme-card__stats div {
  padding: 8px 10px;
  border-radius: 12px;
  background: #f6f7f1;
}

.scheme-card__stats dt {
  color: #74786f;
  font-size: 0.72rem;
  font-weight: 600;
}

.scheme-card__stats dd {
  margin: 2px 0 0;
  font-size: 1.05rem;
  font-weight: 700;
}

.scheme-card__zones {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.scheme-card__zones-label {
  color: #74786f;
  font-size: 0.76rem;
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.scheme-card__zone-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.scheme-card__zone-list span {
  padding: 4px 10px;
  border: 1px solid #dfe1d8;
  border-radius: 999px;
  background: #fbfde9;
  font-size: 0.8rem;
  font-weight: 600;
}

.scheme-card__muted {
  color: #8a8e85;
  font-size: 0.82rem;
}

.scheme-card__check {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.scheme-card__check .scheme-card__muted {
  margin-left: auto;
}

.scheme-check {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 0.8rem;
  font-weight: 600;
}

.scheme-check--ok {
  color: #1d6b3c;
}

.scheme-check--error {
  color: #a3261d;
}

.scheme-check--warning {
  color: #8a5a00;
}

.scheme-card__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: auto;
  padding-top: 4px;
}

.scheme-status {
  position: absolute;
  top: 12px;
  left: 12px;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
}

.scheme-status--inline {
  position: static;
  display: inline-block;
  margin-top: 6px;
}

.scheme-status--draft {
  background: #e8e9e4;
  color: #3d403a;
}

.scheme-status--published {
  background: #e3f6e9;
  color: #1d6b3c;
}

.scheme-status--archived {
  background: #242424;
  color: #fff;
}

.scheme-menu {
  position: relative;
  margin-left: auto;
}

.scheme-menu__toggle {
  width: 36px;
  height: 36px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
}

.scheme-menu__toggle:hover {
  border-color: var(--lime);
  background: var(--lime);
}

.scheme-menu__list {
  position: absolute;
  right: 0;
  bottom: calc(100% + 6px);
  z-index: 5;
  display: flex;
  flex-direction: column;
  min-width: 210px;
  padding: 6px;
  border: 1px solid #e5e6e0;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 12px 30px rgba(0, 0, 0, 0.12);
}

.scheme-menu__list button {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 10px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  text-align: left;
}

.scheme-menu__list button:hover {
  background: #f3f4ee;
}

.scheme-menu__list button.is-danger {
  color: #a3261d;
}

.library-empty {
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

.library-empty > span {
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

.library-empty h2 {
  margin: 6px 0 0;
  font-size: 1.15rem;
}

.library-empty p {
  max-width: 460px;
  margin: 0;
  color: #6d716a;
}

.is-spinning {
  animation: library-spin 0.8s linear infinite;
}

@keyframes library-spin {
  to { transform: rotate(360deg); }
}

.scheme-preview {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 210px;
  padding: 14px;
  border: 0;
  border-bottom: 1px solid #eceee7;
  background: #f7f8f3;
  border-radius: 20px 20px 0 0;
  overflow: hidden;
}

.scheme-preview > span:not(.scheme-status) {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  color: #8a8e85;
  font-size: 0.86rem;
}

.scheme-preview img {
  max-width: 100%;
  max-height: 100%;
  object-fit: contain;
}

.scheme-preview-large {
  height: min(70vh, 640px);
  border: 1px solid #e9ecef;
  border-radius: 0.375rem;
}

.modal-backdrop-custom {
  position: fixed;
  inset: 0;
  z-index: 1050;
  background: rgba(0, 0, 0, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
}

.modal-dialog-custom {
  --lime: #dbff06;
  --ink: #0b0b0b;
  width: min(1200px, 100%);
  max-height: calc(100vh - 32px);
  display: flex;
  flex-direction: column;
  border-radius: 20px;
  overflow: hidden;
}

.modal-dialog-custom :deep(.form-control) {
  border-radius: 10px;
}

.modal-dialog-custom :deep(.btn-outline-primary),
.modal-dialog-custom :deep(.btn-outline-secondary) {
  border-color: #dedfd9;
  color: #141414;
  border-radius: 10px;
}

.modal-dialog-custom :deep(.btn-outline-primary:hover),
.modal-dialog-custom :deep(.btn-outline-secondary:hover) {
  border-color: var(--lime);
  background: var(--lime);
  color: #000;
}

.modal-dialog-custom .library-link,
.modal-dialog-custom :deep(.btn) {
  font-weight: 600;
}

@media (max-width: 767px) {
  .library {
    padding: 18px 14px 36px;
  }

  .library__header {
    flex-direction: column;
    align-items: flex-start;
  }

  .library-grid {
    grid-template-columns: 1fr;
  }

  .library-search {
    max-width: none;
  }
}

.modal-body-custom {
  overflow: auto;
}

.tables-list {
  max-height: 260px;
  overflow: auto;
  border: 1px solid #e9ecef;
  border-radius: 0.375rem;
}
</style>
