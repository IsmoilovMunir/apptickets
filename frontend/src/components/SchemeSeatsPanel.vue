<template>
  <div class="card border-primary mb-4">
    <div class="card-header bg-primary-subtle d-flex flex-wrap justify-content-between align-items-center gap-2">
      <strong><i class="bi bi-diagram-3 me-1"></i> {{ comparisonOnly ? 'Сверка мест схемы и базы' : 'Места по схеме зала' }}</strong>
      <button type="button" class="btn btn-sm btn-outline-primary" :disabled="loading" @click="load">
        <i class="bi bi-arrow-clockwise me-1"></i> Обновить
      </button>
    </div>
    <div class="card-body">
      <div v-if="loading" class="text-center py-3">
        <span class="spinner-border spinner-border-sm"></span>
      </div>
      <template v-else>
        <p v-if="loadError" class="text-danger mb-0">{{ loadError }}</p>

        <div v-else-if="layout && !layout.hasScheme" class="text-body-secondary">
          У мероприятия нет схемы зала. Выберите схему из библиотеки в форме мероприятия.
        </div>

        <template v-else-if="layout?.layout">
          <p class="mb-2">
            <template v-if="layout.schemeName">Схема «{{ layout.schemeName }}». </template>
            На схеме столов и рядов: <strong>{{ layout.layout.tablesCount }}</strong>,
            мест: <strong>{{ layout.layout.seatsCount }}</strong>
            <template v-if="layout.layout.hasDanceFloor">
              , танцпол
              <template v-if="layout.layout.danceFloorCapacity">на {{ layout.layout.danceFloorCapacity }} мест</template>
            </template>.
          </p>

          <div v-if="layout.layout.errors.length" class="alert alert-danger py-2">
            В разметке схемы есть ошибки, создать места по ней нельзя:
            <ul class="mb-0">
              <li v-for="issue in uniqueErrors" :key="issue.message">
                {{ issue.message }}<template v-if="issue.count > 1"> ({{ issue.count }})</template>
              </li>
            </ul>
          </div>

          <div v-if="!comparisonOnly" class="table-responsive mb-3">
            <table class="table table-sm align-middle mb-0">
              <thead>
                <tr>
                  <th>Стол или ряд</th>
                  <th>Стульев</th>
                  <th>Номера стульев</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="table in layout.layout.tables" :key="table.tableNumber">
                  <td>{{ table.tableNumber }}</td>
                  <td>{{ table.chairsCount }}</td>
                  <td class="small text-body-secondary">{{ formatChairs(table.chairs) }}</td>
                </tr>
                <tr v-if="layout.layout.hasDanceFloor">
                  <td>Танцпол</td>
                  <td>
                    <input
                      v-model.number="danceFloorCapacity"
                      type="number"
                      min="1"
                      class="form-control form-control-sm"
                      style="width: 110px"
                    />
                  </td>
                  <td class="small text-body-secondary">места танцпола</td>
                </tr>
              </tbody>
            </table>
          </div>

          <div v-if="!comparisonOnly" class="row g-2 align-items-end mb-3">
            <div class="col-md-6">
              <label class="form-label small mb-1">Категория и цена</label>
              <select v-model.number="categoryId" class="form-select form-select-sm">
                <option :value="0">Выберите категорию</option>
                <option v-for="category in categories" :key="category.id" :value="category.id">
                  {{ category.name }} — {{ formatPrice(category.priceCents) }}
                </option>
              </select>
            </div>
            <div class="col-md-6 d-flex flex-wrap gap-2">
              <button type="button" class="btn btn-sm btn-outline-primary" @click="emitFill">
                Заполнить конфигурацию по схеме
              </button>
              <button
                type="button"
                class="btn btn-sm btn-success"
                :disabled="creating || !categoryId || layout.layout.errors.length > 0 || layout.hasSoldSeats && layout.existingSeats > 0"
                @click="createSeats(false)"
              >
                <span v-if="creating" class="spinner-border spinner-border-sm me-1"></span>
                Создать места по схеме
              </button>
            </div>
          </div>

          <div v-if="layout.existingSeats > 0 && layout.hasSoldSeats" class="alert alert-warning py-2">
            По местам мероприятия есть проданные билеты. Заменить существующие места нельзя.
          </div>

          <div v-if="confirmReplace" class="alert alert-warning">
            <strong>У мероприятия уже есть {{ layout.existingSeats }} мест.</strong>
            Создание мест по схеме удалит существующие места и связанные с ними бронирования.
            <div v-if="layout.differences.length" class="mt-2">
              Отличия от схемы:
              <ul class="mb-0">
                <li v-for="difference in layout.differences" :key="difference.tableNumber">{{ difference.message }}</li>
              </ul>
            </div>
            <div v-else class="mt-2">Текущие места совпадают со схемой.</div>
            <div class="d-flex gap-2 mt-3">
              <button type="button" class="btn btn-sm btn-danger" :disabled="creating" @click="createSeats(true)">
                Заменить места по схеме
              </button>
              <button type="button" class="btn btn-sm btn-outline-secondary" @click="confirmReplace = false">
                Отмена
              </button>
            </div>
          </div>
        </template>

        <p v-if="actionError" class="text-danger small">{{ actionError }}</p>
        <p v-if="success" class="text-success small">{{ success }}</p>

        <div v-if="check?.hasScheme" class="border rounded p-3">
          <strong v-if="!comparisonOnly" class="d-block mb-2">Сверка мест схемы и базы</strong>
          <div class="d-flex flex-wrap gap-2 mb-2">
            <span class="badge bg-success">На схеме и в базе: {{ check.matchedCount }}</span>
            <span class="badge" :class="check.missingInDatabaseCount ? 'bg-warning text-dark' : 'bg-secondary'">
              На схеме, нет в базе: {{ check.missingInDatabaseCount }}
            </span>
            <span class="badge" :class="check.missingOnSchemeCount ? 'bg-warning text-dark' : 'bg-secondary'">
              В базе, нет на схеме: {{ check.missingOnSchemeCount }}
            </span>
          </div>
          <div v-if="check.missingInDatabase.length" class="small mb-1">
            <span class="text-body-secondary">Нет в базе:</span> {{ formatPositions(check.missingInDatabase) }}
          </div>
          <div v-if="check.missingOnScheme.length" class="small mb-1">
            <span class="text-body-secondary">Нет на схеме:</span> {{ formatPositions(check.missingOnScheme) }}
          </div>
          <div v-if="check.schemeDanceFloorCapacity != null || check.databaseDanceFloorSeats > 0" class="small">
            Танцпол: на схеме
            {{ check.schemeDanceFloorCapacity == null ? 'отсутствует' : check.schemeDanceFloorCapacity ? check.schemeDanceFloorCapacity + ' мест' : 'есть, вместимость не указана' }},
            в базе {{ check.databaseDanceFloorSeats }}.
            <span :class="check.danceFloorMatches ? 'text-success' : 'text-warning'">
              {{ check.danceFloorMatches ? 'Совпадает' : 'Отличается' }}
            </span>
          </div>
          <div
            v-if="!check.missingInDatabaseCount && !check.missingOnSchemeCount && check.danceFloorMatches"
            class="small text-success mt-1"
          >
            Места мероприятия совпадают со схемой.
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import {
  createSeatsFromScheme,
  fetchConcertSchemeCheck,
  fetchConcertSchemeLayout,
  type ConcertSchemeCheck,
  type ConcertSchemeLayout,
  type SchemeSeatPosition
} from '../services/api';

const props = defineProps<{
  concertId: number;
  sessionId?: number | null;
  categories: { id: number; name: string; priceCents: number }[];
  comparisonOnly?: boolean;
}>();

const emit = defineEmits<{
  fill: [payload: { tables: { tableNumber: number; chairsCount: number }[]; danceFloorCapacity: number | null }];
  created: [];
}>();

const layout = ref<ConcertSchemeLayout | null>(null);
const check = ref<ConcertSchemeCheck | null>(null);
const loading = ref(false);
const loadError = ref('');
const actionError = ref('');
const success = ref('');
const categoryId = ref(0);
const danceFloorCapacity = ref<number | null>(null);
const creating = ref(false);
const confirmReplace = ref(false);

const formatPrice = (cents: number) => `${(Number(cents || 0) / 100).toLocaleString('ru-RU')} ₽`;

const uniqueErrors = computed(() => {
  const grouped = new Map<string, number>();
  layout.value?.layout?.errors.forEach((issue) => grouped.set(issue.message, (grouped.get(issue.message) || 0) + 1));
  return [...grouped.entries()].map(([message, count]) => ({ message, count }));
});

const formatChairs = (chairs: number[]) => {
  if (!chairs.length) return '—';
  return chairs.join(', ');
};

const formatPositions = (positions: SchemeSeatPosition[]) => {
  const grouped = new Map<number, number[]>();
  positions.forEach((position) => {
    const list = grouped.get(position.tableNumber) || [];
    list.push(position.chairNumber);
    grouped.set(position.tableNumber, list);
  });
  return [...grouped.entries()]
    .map(([table, chairs]) => `${table === 0 ? 'Танцпол' : `стол ${table}`}: ${chairs.join(', ')}`)
    .join('; ');
};

const load = async () => {
  loading.value = true;
  loadError.value = '';
  try {
    const [layoutData, checkData] = await Promise.all([
      fetchConcertSchemeLayout(props.concertId, props.sessionId),
      fetchConcertSchemeCheck(props.concertId, props.sessionId)
    ]);
    layout.value = layoutData;
    check.value = checkData;
    if (layoutData.layout?.hasDanceFloor) {
      const capacity = layoutData.layout.danceFloorCapacity;
      danceFloorCapacity.value = capacity && capacity > 0 ? capacity : danceFloorCapacity.value || null;
    }
  } catch (err: any) {
    loadError.value = err.response?.data?.message || 'Не удалось загрузить схему мероприятия';
  } finally {
    loading.value = false;
  }
};

const emitFill = () => {
  if (!layout.value?.layout) return;
  emit('fill', {
    tables: layout.value.layout.tables
      .filter((table) => table.tableNumber > 0 && table.chairsCount > 0)
      .map((table) => ({ tableNumber: table.tableNumber, chairsCount: table.chairsCount })),
    danceFloorCapacity: layout.value.layout.hasDanceFloor ? danceFloorCapacity.value : null
  });
  success.value = 'Конфигурация столов заполнена по схеме';
};

const createSeats = async (replace: boolean) => {
  if (!categoryId.value) {
    actionError.value = 'Выберите категорию мест';
    return;
  }
  if (layout.value?.layout?.hasDanceFloor && (!danceFloorCapacity.value || danceFloorCapacity.value < 1)) {
    actionError.value = 'Укажите вместимость танцпола';
    return;
  }
  if (!replace && layout.value && layout.value.existingSeats > 0) {
    confirmReplace.value = true;
    return;
  }
  creating.value = true;
  actionError.value = '';
  success.value = '';
  try {
    const result = await createSeatsFromScheme(props.concertId, {
      categoryId: categoryId.value,
      danceFloorCapacity: layout.value?.layout?.hasDanceFloor ? danceFloorCapacity.value : null,
      replaceExisting: replace,
      sessionId: props.sessionId
    });
    check.value = result.check;
    confirmReplace.value = false;
    success.value = `Создано мест по схеме: ${result.created}`;
    emit('created');
    const layoutData = await fetchConcertSchemeLayout(props.concertId, props.sessionId);
    layout.value = layoutData;
  } catch (err: any) {
    actionError.value = err.response?.data?.message || 'Не удалось создать места по схеме';
    if (err.response?.status === 409 && !layout.value?.hasSoldSeats) {
      confirmReplace.value = true;
    }
  } finally {
    creating.value = false;
  }
};

watch(() => [props.concertId, props.sessionId], () => {
  confirmReplace.value = false;
  success.value = '';
  actionError.value = '';
  load();
});

onMounted(load);

defineExpose({ load });
</script>
