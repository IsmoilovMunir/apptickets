<template>
  <div class="markup-layout">
    <div class="markup-canvas-column">
      <div class="markup-toolbar">
        <button class="btn btn-sm btn-outline-secondary" title="Уменьшить" @click="zoomBy(1 / 1.2)"><i class="bi bi-zoom-out"></i></button>
        <span class="zoom-label">{{ Math.round(zoom * 100) }}%</span>
        <button class="btn btn-sm btn-outline-secondary" title="Увеличить" @click="zoomBy(1.2)"><i class="bi bi-zoom-in"></i></button>
        <button class="btn btn-sm btn-outline-secondary" @click="fitToScreen">Вписать</button>
        <div class="form-check form-switch mb-0 ms-2">
          <input id="markup-labels" v-model="showLabels" class="form-check-input" type="checkbox" />
          <label class="form-check-label small" for="markup-labels">Показывать номера</label>
        </div>
        <button class="btn btn-sm btn-outline-secondary ms-auto" :disabled="!undoStack.length" title="Отменить (Ctrl+Z)" @click="undo">
          <i class="bi bi-arrow-counterclockwise"></i>
        </button>
        <button class="btn btn-sm btn-outline-secondary" :disabled="!redoStack.length" title="Повторить (Ctrl+Shift+Z)" @click="redo">
          <i class="bi bi-arrow-clockwise"></i>
        </button>
        <div class="markup-legend small">
          <span><i class="legend-swatch" style="background:#E14C4C"></i>Стол</span>
          <span><i class="legend-swatch" style="background:#0d6efd"></i>Стул или место</span>
          <span><i class="legend-swatch" style="background:#E46904"></i>Танцпол</span>
          <span><i class="legend-swatch" style="background:#6c757d"></i>Оформление</span>
          <span
            class="toolbar-help"
            title="Shift + клик добавляет элемент к выделению. Чтобы выделить рамкой, протяните мышью с зажатым Shift по пустому месту. Колесо с Ctrl меняет масштаб."
            aria-label="Подсказки по выделению"
          ><i class="bi bi-question-circle"></i></span>
        </div>
      </div>
      <div ref="viewport" class="markup-viewport" @wheel="onWheel">
        <div
          ref="host"
          class="markup-host"
          :style="{ width: svgWidth * zoom + 'px', height: svgHeight * zoom + 'px' }"
          @click="onClick"
        ></div>
        <svg
          v-if="svgWidth"
          class="markup-overlay"
          :width="svgWidth * zoom"
          :height="svgHeight * zoom"
          :viewBox="viewBox"
          xmlns="http://www.w3.org/2000/svg"
        >
          <g v-for="item in overlays" :key="item.index">
            <rect
              :x="item.box.x - 2 / zoom"
              :y="item.box.y - 2 / zoom"
              :width="item.box.width + 4 / zoom"
              :height="item.box.height + 4 / zoom"
              fill="none"
              :stroke="item.color"
              :stroke-width="(item.selected ? 3 : 1.5) / zoom"
              :stroke-dasharray="item.kind === 'decoration' ? `${6 / zoom} ${4 / zoom}` : undefined"
              :rx="3 / zoom"
            />
            <text
              v-if="showLabels && item.label && item.showLabel"
              :x="item.labelX"
              :y="item.labelY"
              :font-size="item.fontSize"
              text-anchor="middle"
              dominant-baseline="central"
              :fill="item.kind === 'seat' || item.kind === 'table' ? '#ffffff' : item.color"
              font-family="Arial, sans-serif"
              font-weight="bold"
              :stroke="item.kind === 'seat' || item.kind === 'table' ? item.color : '#ffffff'"
              :stroke-width="item.fontSize * (item.kind === 'table' ? 0.35 : 0.22)"
              paint-order="stroke"
            >{{ item.label }}</text>
          </g>
        </svg>
      </div>
    </div>

    <aside class="markup-panel">
      <ul class="nav nav-tabs">
        <li class="nav-item">
          <button class="nav-link" :class="{ active: tab === 'assign' }" @click="tab = 'assign'">Разметка</button>
        </li>
        <li class="nav-item">
          <button class="nav-link" :class="{ active: tab === 'issues' }" @click="tab = 'issues'">
            Проверка
            <span v-if="layout?.errors.length" class="badge text-bg-danger ms-1">{{ layout.errors.length }}</span>
          </button>
        </li>
      </ul>

      <div v-if="tab === 'assign'" class="markup-panel-content">
        <p class="small text-body-secondary markup-hint">
          Нажмите на элемент схемы и назначьте ему тип. Графика файла из Figma сохраняется.
        </p>

        <div v-if="!selected.length" class="alert alert-light border small">Элемент не выбран.</div>
        <div v-else class="small mb-2">
          Выбрано элементов: <strong>{{ selected.length }}</strong>
          <span v-if="selected.length === 1"> · {{ describe(selected[0]) }}</span>
        </div>

        <div class="border rounded p-2 mb-3">
          <div class="fw-semibold small mb-2">Стол</div>
          <label class="form-label small mb-1">Номер стола</label>
          <input v-model.number="tableNumber" type="number" min="1" class="form-control form-control-sm mb-2" />
          <button class="btn btn-sm btn-outline-danger w-100" :disabled="selected.length !== 1" @click="assignTable">
            Назначить столом
          </button>
        </div>

        <div class="border rounded p-2 mb-3">
          <div class="fw-semibold small mb-2">Стул или место</div>
          <div class="row g-2 mb-2">
            <div class="col-6">
              <label class="form-label small mb-1">Стол или ряд</label>
              <input v-model.number="seatTable" type="number" min="1" class="form-control form-control-sm" />
            </div>
            <div class="col-6">
              <label class="form-label small mb-1">Первый номер</label>
              <input v-model.number="seatStart" type="number" min="1" max="99" class="form-control form-control-sm" />
            </div>
          </div>
          <button class="btn btn-sm btn-outline-primary w-100 mb-2" :disabled="!selected.length" @click="assignSeatsInOrder">
            {{ selected.length > 1 ? 'Назначить стульями по порядку выбора' : 'Назначить стулом' }}
          </button>
          <button
            class="btn btn-sm btn-primary w-100"
            :disabled="selected.length < 2"
            title="Стулья нумеруются по кругу вокруг их общего центра, начиная с первого выбранного стула"
            @click="assignSeatsAround"
          >
            Пронумеровать по кругу
          </button>
          <button
            class="btn btn-sm btn-link px-0 py-0 mt-1"
            :disabled="!selectedTableNumber"
            title="Выберите стол и возьмите его номер, затем выделите стулья вокруг него"
            @click="seatTable = selectedTableNumber || 1"
          >
            Использовать номер выбранного стола
          </button>
        </div>

        <div class="border rounded p-2 mb-3">
          <div class="fw-semibold small mb-2">Танцпол</div>
          <label class="form-label small mb-1">Вместимость</label>
          <input v-model.number="capacity" type="number" min="1" class="form-control form-control-sm mb-2" />
          <button class="btn btn-sm btn-outline-warning w-100" :disabled="selected.length !== 1" @click="assignDanceFloor">
            Назначить танцполом
          </button>
        </div>

        <div class="d-grid gap-2">
          <button class="btn btn-sm btn-outline-secondary" :disabled="!selected.length" @click="assignDecoration">
            Оформление, без связи с продажей
          </button>
          <button class="btn btn-sm btn-link" :disabled="!selectedHasAssignment" @click="clearAssignment">
            Вернуть исходную разметку
          </button>
          <button class="btn btn-sm btn-link" :disabled="!selected.length" @click="selected = []">Снять выделение</button>
        </div>

        <div v-if="assignmentList.length" class="mt-3">
          <div class="fw-semibold small mb-1">Назначено в редакторе: {{ assignmentList.length }}</div>
          <div class="assignment-list">
            <button
              v-for="item in assignmentList"
              :key="item.index"
              type="button"
              class="assignment-item"
              @click="selected = [item.index]"
            >
              {{ item.label }}
            </button>
          </div>
        </div>
      </div>

      <div v-else class="markup-panel-content">
        <template v-if="layout">
          <div class="small mb-2">
            Столов и рядов: {{ layout.tablesCount }} · Мест: {{ layout.seatsCount }}
            <span v-if="layout.hasDanceFloor"> · Танцпол</span>
          </div>
          <div v-if="!layout.errors.length" class="alert alert-success py-2 small">Ошибок нет, схему можно публиковать.</div>
          <button
            v-for="(issue, index) in layout.errors"
            :key="'e' + index"
            type="button"
            class="issue issue-error"
            @click="selectIssue(issue)"
          >
            {{ issue.message }}
          </button>
          <button
            v-for="(issue, index) in layout.warnings"
            :key="'w' + index"
            type="button"
            class="issue issue-warning"
            @click="selectIssue(issue)"
          >
            {{ issue.message }}
          </button>
        </template>
      </div>
    </aside>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { clone, type ImportSource, type MarkupAssignment, type SchemeIssue, type SchemeLayoutReport } from '../../utils/schemeEditor';

interface Box {
  x: number;
  y: number;
  width: number;
  height: number;
}

const props = defineProps<{
  source: ImportSource;
  layout?: SchemeLayoutReport | null;
}>();

const emit = defineEmits<{
  change: [source: ImportSource];
}>();

const local = ref<ImportSource>(clone(props.source));
const host = ref<HTMLElement | null>(null);
const viewport = ref<HTMLElement | null>(null);
const elements = ref<Element[]>([]);
const selected = ref<number[]>([]);
const zoom = ref(0.2);
const svgWidth = ref(0);
const svgHeight = ref(0);
const viewBox = ref('0 0 1 1');
const showLabels = ref(true);
const tab = ref<'assign' | 'issues'>('assign');
const renderTick = ref(0);

const tableNumber = ref(1);
const seatTable = ref(1);
const seatStart = ref(1);
const capacity = ref(250);

const undoStack = ref<string[]>([]);
const redoStack = ref<string[]>([]);

const MARKUP_ATTRIBUTES = ['data-table', 'data-chair', 'data-seat-id', 'data-dance-floor-capacity'];

const collect = (node: Element, result: Element[]) => {
  result.push(node);
  for (const child of Array.from(node.children)) collect(child, result);
};

const renderSvg = async () => {
  await nextTick();
  if (!host.value) return;
  const doc = new DOMParser().parseFromString(local.value.svg, 'image/svg+xml');
  const root = doc.documentElement;
  if (root.querySelector('parsererror') || root.localName !== 'svg') {
    host.value.textContent = 'Не удалось показать SVG';
    return;
  }
  const imported = document.importNode(root, true) as unknown as SVGSVGElement;
  host.value.replaceChildren(imported);

  const list: Element[] = [];
  collect(imported, list);
  elements.value = list;
  list.forEach((element, index) => element.setAttribute('data-markup-index', String(index)));

  const box = imported.viewBox?.baseVal;
  if (box && box.width > 0 && box.height > 0) {
    svgWidth.value = box.width;
    svgHeight.value = box.height;
    viewBox.value = `${box.x} ${box.y} ${box.width} ${box.height}`;
  } else {
    svgWidth.value = Number(imported.getAttribute('width')) || 1000;
    svgHeight.value = Number(imported.getAttribute('height')) || 1000;
    viewBox.value = `0 0 ${svgWidth.value} ${svgHeight.value}`;
  }
  imported.setAttribute('width', '100%');
  imported.setAttribute('height', '100%');
  if (!imported.getAttribute('viewBox')) imported.setAttribute('viewBox', viewBox.value);

  applyAssignments();
  await nextTick();
  fitToScreen();
};

const applyAssignments = () => {
  Object.entries(local.value.assignments || {}).forEach(([key, assignment]) => {
    const element = elements.value[Number(key)];
    if (!element) return;
    MARKUP_ATTRIBUTES.forEach((attribute) => element.removeAttribute(attribute));
    if (assignment.kind === 'table') {
      element.setAttribute('data-table', String(assignment.table ?? 0));
    } else if (assignment.kind === 'seat') {
      const table = assignment.table ?? 0;
      const chair = assignment.chair ?? 0;
      element.setAttribute('data-table', String(table));
      element.setAttribute('data-chair', String(chair));
      element.setAttribute('data-seat-id', String(table * 100 + chair));
    } else if (assignment.kind === 'dancefloor') {
      element.setAttribute('data-table', '0');
      if (assignment.capacity && assignment.capacity > 0) {
        element.setAttribute('data-dance-floor-capacity', String(assignment.capacity));
      }
      if (element.localName === 'circle') element.setAttribute('fill', '#E46904');
    }
  });
  renderTick.value += 1;
};

const numberOf = (value: string | null) => {
  if (value === null || value.trim() === '') return undefined;
  const parsed = Number(value);
  return Number.isFinite(parsed) ? Math.trunc(parsed) : undefined;
};

const effectiveAssignment = (index: number): (MarkupAssignment & { original?: boolean }) | null => {
  const assigned = local.value.assignments?.[String(index)];
  if (assigned) return assigned;
  const element = elements.value[index];
  if (!element) return null;
  const table = numberOf(element.getAttribute('data-table'));
  const chair = numberOf(element.getAttribute('data-chair'));
  const seatId = numberOf(element.getAttribute('data-seat-id'));
  const fill = (element.getAttribute('fill') || '').trim().toLowerCase();

  if (table === 0 || (seatId === 7 && chair === undefined) || (element.localName === 'circle' && fill === '#e46904' && table === undefined && seatId === undefined)) {
    return { kind: 'dancefloor', capacity: numberOf(element.getAttribute('data-dance-floor-capacity')), original: true };
  }
  if (seatId !== undefined || chair !== undefined || (table !== undefined && table >= 100)) {
    let resolvedTable = table;
    let resolvedChair = chair;
    if (table !== undefined && table >= 100 && chair === undefined) {
      resolvedTable = Math.floor(table / 100);
      resolvedChair = table % 100;
    }
    if ((resolvedTable === undefined || resolvedChair === undefined) && seatId !== undefined && seatId >= 100) {
      resolvedTable = resolvedTable ?? Math.floor(seatId / 100);
      resolvedChair = resolvedChair ?? seatId % 100;
    }
    return { kind: 'seat', table: resolvedTable, chair: resolvedChair, original: true };
  }
  if (table !== undefined) return { kind: 'table', table, original: true };
  return null;
};

const elementBox = (element: Element): Box | null => {
  const graphics = element as SVGGraphicsElement;
  const svg = host.value?.querySelector('svg') as SVGSVGElement | null;
  if (!svg || typeof graphics.getBBox !== 'function' || typeof graphics.getCTM !== 'function') return null;
  try {
    const bbox = graphics.getBBox();
    const ctm = graphics.getCTM();
    const rootCtm = svg.getCTM();
    if (!ctm || !rootCtm) return null;
    const matrix = rootCtm.inverse().multiply(ctm);
    const points = [
      [bbox.x, bbox.y],
      [bbox.x + bbox.width, bbox.y],
      [bbox.x, bbox.y + bbox.height],
      [bbox.x + bbox.width, bbox.y + bbox.height]
    ].map(([x, y]) => {
      const point = svg.createSVGPoint();
      point.x = x;
      point.y = y;
      return point.matrixTransform(matrix);
    });
    const xs = points.map((point) => point.x);
    const ys = points.map((point) => point.y);
    const x = Math.min(...xs);
    const y = Math.min(...ys);
    return { x, y, width: Math.max(...xs) - x, height: Math.max(...ys) - y };
  } catch {
    return null;
  }
};

const labelOf = (assignment: MarkupAssignment) => {
  if (assignment.kind === 'table') return `${assignment.table ?? ''}`;
  if (assignment.kind === 'seat') return `${assignment.table ?? '?'}-${assignment.chair ?? '?'}`;
  if (assignment.kind === 'dancefloor') return assignment.capacity ? `Танцпол · ${assignment.capacity}` : 'Танцпол';
  return '';
};

const colorOf = (kind: string) => ({
  table: '#E14C4C',
  seat: '#0d6efd',
  dancefloor: '#E46904',
  decoration: '#6c757d'
}[kind] || '#6c757d');

const overlays = computed(() => {
  void renderTick.value;
  const indexes = new Set<number>(selected.value);
  elements.value.forEach((_, index) => {
    if (effectiveAssignment(index)) indexes.add(index);
  });
  const result: Array<{
    index: number;
    box: Box;
    color: string;
    label: string;
    kind: string;
    selected: boolean;
    showLabel: boolean;
    labelX: number;
    labelY: number;
    fontSize: number;
  }> = [];
  indexes.forEach((index) => {
    const element = elements.value[index];
    if (!element || index === 0) return;
    const box = elementBox(element);
    if (!box) return;
    const assignment = effectiveAssignment(index);
    const isSelected = selected.value.includes(index);
    const kind = assignment?.kind || 'selection';
    const label = assignment ? labelOf(assignment) : '';
    const centerX = box.x + box.width / 2;
    const centerY = box.y + box.height / 2;
    const shortest = Math.min(box.width, box.height);
    const screenSize = shortest * zoom.value;

    // Подпись помещается внутрь элемента и скрывается, когда элемент на экране слишком мелкий.
    let fontSize = Math.min(shortest * 0.42, 11 / zoom.value);
    if (label.length > 3) {
      fontSize = Math.min(fontSize, (box.width * 0.85) / (label.length * 0.62));
    }
    const fitsInside = fontSize * zoom.value >= 7 && fontSize <= shortest * 0.8;
    const showLabel = Boolean(label) && (isSelected || (kind !== 'table' && screenSize >= (kind === 'seat' ? 14 : 18) && (fitsInside || kind !== 'seat')));
    let labelX = centerX;
    let labelY = centerY;
    if (kind === 'table' || !fitsInside) {
      // Номер стола уже нарисован в самом файле, поэтому подпись ставится над столом.
      fontSize = 11 / zoom.value;
      labelY = box.y - 3 / zoom.value - fontSize * 0.55;
    }

    result.push({
      index,
      box,
      color: assignment ? colorOf(assignment.kind) : '#198754',
      label,
      kind,
      selected: isSelected,
      showLabel,
      labelX,
      labelY,
      fontSize
    });
  });
  return result;
});

const assignmentList = computed(() =>
  Object.entries(local.value.assignments || {})
    .map(([key, assignment]) => ({
      index: Number(key),
      label: assignment.kind === 'decoration' ? `Элемент ${key}: оформление` : labelOf(assignment)
    }))
    .sort((a, b) => a.index - b.index)
);

const selectedHasAssignment = computed(() =>
  selected.value.some((index) => Boolean(local.value.assignments?.[String(index)]))
);

const selectedTableNumber = computed(() => {
  for (const index of selected.value) {
    const assignment = effectiveAssignment(index);
    if (assignment?.kind === 'table' && assignment.table) return assignment.table;
  }
  return null;
});

const describe = (index: number) => {
  const element = elements.value[index];
  const assignment = effectiveAssignment(index);
  const tag = element ? `<${element.localName}>` : '';
  if (!assignment) return `${tag}, без разметки`;
  if (assignment.kind === 'decoration') return `${tag}, оформление`;
  return `${tag}, ${labelOf(assignment)}${assignment.original ? ' (из файла)' : ''}`;
};

const clickableElement = (target: EventTarget | null) => {
  if (!(target instanceof Element)) return null;
  const element = target.closest('[data-markup-index]');
  if (!element) return null;
  const index = Number(element.getAttribute('data-markup-index'));
  if (index === 0) return null;
  const tag = element.localName.toLowerCase();
  if (['svg', 'g', 'defs', 'clippath', 'mask', 'style', 'title', 'desc', 'lineargradient', 'radialgradient', 'pattern'].includes(tag)) {
    return null;
  }
  return index;
};

let marqueeStart: { x: number; y: number } | null = null;

const onClick = (event: MouseEvent) => {
  const index = clickableElement(event.target);
  if (index === null) {
    if (!event.shiftKey) selected.value = [];
    return;
  }
  if (event.shiftKey) {
    selected.value = selected.value.includes(index)
      ? selected.value.filter((item) => item !== index)
      : [...selected.value, index];
  } else {
    selected.value = [index];
  }
  const assignment = effectiveAssignment(index);
  if (assignment?.kind === 'table' && assignment.table) {
    tableNumber.value = assignment.table;
    seatTable.value = assignment.table;
  }
  if (assignment?.kind === 'seat') {
    if (assignment.table) seatTable.value = assignment.table;
    if (assignment.chair) seatStart.value = assignment.chair;
  }
  tab.value = 'assign';
};

const commit = (before: string) => {
  if (before === JSON.stringify(local.value.assignments || {})) return;
  undoStack.value.push(before);
  if (undoStack.value.length > 100) undoStack.value.shift();
  redoStack.value = [];
  applyAssignments();
  emit('change', clone(local.value));
};

const setAssignments = (entries: Array<[number, MarkupAssignment]>) => {
  const before = JSON.stringify(local.value.assignments || {});
  if (!local.value.assignments) local.value.assignments = {};
  entries.forEach(([index, assignment]) => {
    local.value.assignments[String(index)] = assignment;
  });
  local.value.assignments = { ...local.value.assignments };
  commit(before);
};

const assignTable = () => {
  if (selected.value.length !== 1) return;
  const number = Math.trunc(Number(tableNumber.value));
  if (!number || number < 1) return;
  setAssignments([[selected.value[0], { kind: 'table', table: number }]]);
  seatTable.value = number;
  tableNumber.value = number + 1;
};

const assignSeatsInOrder = () => {
  const table = Math.trunc(Number(seatTable.value));
  if (!table || table < 1 || !selected.value.length) return;
  const start = Math.max(1, Math.trunc(Number(seatStart.value)) || 1);
  setAssignments(selected.value.map((index, offset) => [index, { kind: 'seat', table, chair: start + offset }]));
  seatStart.value = start + selected.value.length;
};

const centerOf = (index: number) => {
  const element = elements.value[index];
  const box = element ? elementBox(element) : null;
  if (!box) return { x: 0, y: 0 };
  return { x: box.x + box.width / 2, y: box.y + box.height / 2 };
};

const assignSeatsAround = () => {
  const table = Math.trunc(Number(seatTable.value));
  if (!table || table < 1 || selected.value.length < 2) return;
  const start = Math.max(1, Math.trunc(Number(seatStart.value)) || 1);
  const centers = selected.value.map((index) => ({ index, ...centerOf(index) }));
  const cx = centers.reduce((sum, item) => sum + item.x, 0) / centers.length;
  const cy = centers.reduce((sum, item) => sum + item.y, 0) / centers.length;
  const first = centers[0];
  const startAngle = Math.atan2(first.y - cy, first.x - cx);
  const ordered = centers
    .map((item) => {
      let angle = Math.atan2(item.y - cy, item.x - cx) - startAngle;
      while (angle < -1e-6) angle += Math.PI * 2;
      return { ...item, angle };
    })
    .sort((a, b) => a.angle - b.angle);
  setAssignments(ordered.map((item, offset) => [item.index, { kind: 'seat', table, chair: start + offset }]));
  seatStart.value = start + ordered.length;
};

const assignDanceFloor = () => {
  if (selected.value.length !== 1) return;
  const value = Math.trunc(Number(capacity.value));
  setAssignments([[selected.value[0], { kind: 'dancefloor', capacity: value > 0 ? value : undefined }]]);
};

const assignDecoration = () => {
  setAssignments(selected.value.map((index) => [index, { kind: 'decoration' }]));
};

const clearAssignment = () => {
  const before = JSON.stringify(local.value.assignments || {});
  selected.value.forEach((index) => {
    delete local.value.assignments[String(index)];
  });
  local.value.assignments = { ...local.value.assignments };
  // Исходные атрибуты возвращаются повторной отрисовкой файла.
  const svg = local.value.svg;
  commit(before);
  const doc = new DOMParser().parseFromString(svg, 'image/svg+xml');
  const list: Element[] = [];
  collect(doc.documentElement, list);
  const current = elements.value;
  const restoreIndexes = new Set(selected.value);
  current.forEach((element, index) => {
    if (!restoreIndexes.has(index) || local.value.assignments[String(index)]) return;
    const original = list[index];
    if (!original) return;
    MARKUP_ATTRIBUTES.forEach((attribute) => {
      const value = original.getAttribute(attribute);
      if (value === null) element.removeAttribute(attribute);
      else element.setAttribute(attribute, value);
    });
    const fill = original.getAttribute('fill');
    if (fill === null) element.removeAttribute('fill');
    else element.setAttribute('fill', fill);
  });
  applyAssignments();
};

const undo = () => {
  const previous = undoStack.value.pop();
  if (previous === undefined) return;
  redoStack.value.push(JSON.stringify(local.value.assignments || {}));
  local.value.assignments = JSON.parse(previous);
  redrawOriginal();
  emit('change', clone(local.value));
};

const redo = () => {
  const next = redoStack.value.pop();
  if (next === undefined) return;
  undoStack.value.push(JSON.stringify(local.value.assignments || {}));
  local.value.assignments = JSON.parse(next);
  redrawOriginal();
  emit('change', clone(local.value));
};

const redrawOriginal = () => {
  const doc = new DOMParser().parseFromString(local.value.svg, 'image/svg+xml');
  const list: Element[] = [];
  collect(doc.documentElement, list);
  elements.value.forEach((element, index) => {
    const original = list[index];
    if (!original) return;
    [...MARKUP_ATTRIBUTES, 'fill'].forEach((attribute) => {
      const value = original.getAttribute(attribute);
      if (value === null) element.removeAttribute(attribute);
      else element.setAttribute(attribute, value);
    });
  });
  applyAssignments();
};

const selectIssue = (issue: SchemeIssue) => {
  const indexes = (issue.targets || [])
    .filter((target) => target.startsWith('element:'))
    .map((target) => Number(target.slice('element:'.length)))
    .filter((index) => index > 0 && index < elements.value.length);
  if (indexes.length) {
    selected.value = indexes;
    tab.value = 'assign';
    const box = elementBox(elements.value[indexes[0]]);
    if (box && viewport.value) {
      viewport.value.scrollTo({
        left: Math.max(0, (box.x + box.width / 2) * zoom.value - viewport.value.clientWidth / 2),
        top: Math.max(0, (box.y + box.height / 2) * zoom.value - viewport.value.clientHeight / 2),
        behavior: 'smooth'
      });
    }
  }
};

const setZoom = (value: number) => {
  zoom.value = Math.min(4, Math.max(0.02, value));
};
const zoomBy = (factor: number) => setZoom(zoom.value * factor);

const fitToScreen = () => {
  if (!viewport.value || !svgWidth.value || !svgHeight.value) return;
  setZoom(Math.min((viewport.value.clientWidth - 40) / svgWidth.value, (viewport.value.clientHeight - 40) / svgHeight.value));
};

const onWheel = (event: WheelEvent) => {
  if (!(event.ctrlKey || event.metaKey)) return;
  event.preventDefault();
  zoomBy(event.deltaY < 0 ? 1.1 : 1 / 1.1);
};

const onKeyDown = (event: KeyboardEvent) => {
  const target = event.target as HTMLElement | null;
  if (target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) return;
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'z') {
    event.preventDefault();
    if (event.shiftKey) redo();
    else undo();
  }
  if (event.key === 'Escape') selected.value = [];
};

const onMarqueeDown = (event: PointerEvent) => {
  if (!event.shiftKey || event.button !== 0) return;
  if (clickableElement(event.target) !== null) return;
  marqueeStart = { x: event.clientX, y: event.clientY };
};

const onMarqueeUp = (event: PointerEvent) => {
  if (!marqueeStart || !viewport.value) return;
  const start = marqueeStart;
  marqueeStart = null;
  if (Math.abs(event.clientX - start.x) < 5 && Math.abs(event.clientY - start.y) < 5) return;
  const left = Math.min(start.x, event.clientX);
  const right = Math.max(start.x, event.clientX);
  const top = Math.min(start.y, event.clientY);
  const bottom = Math.max(start.y, event.clientY);
  const picked: number[] = [];
  elements.value.forEach((element, index) => {
    if (index === 0) return;
    const tag = element.localName.toLowerCase();
    if (!['circle', 'ellipse', 'rect', 'path', 'polygon'].includes(tag)) return;
    const rect = element.getBoundingClientRect();
    const cx = rect.left + rect.width / 2;
    const cy = rect.top + rect.height / 2;
    if (cx >= left && cx <= right && cy >= top && cy <= bottom) picked.push(index);
  });
  selected.value = [...new Set([...selected.value, ...picked])];
};

const getSource = () => clone(local.value);

defineExpose({ getSource, selectIssue });

watch(() => props.source.svg, (svg) => {
  if (svg !== local.value.svg) {
    local.value = clone(props.source);
    void renderSvg();
  }
});

onMounted(() => {
  void renderSvg();
  window.addEventListener('keydown', onKeyDown);
  viewport.value?.addEventListener('pointerdown', onMarqueeDown);
  window.addEventListener('pointerup', onMarqueeUp);
});

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeyDown);
  viewport.value?.removeEventListener('pointerdown', onMarqueeDown);
  window.removeEventListener('pointerup', onMarqueeUp);
});
</script>

<style scoped>
.markup-layout {
  display: flex;
  flex: 1;
  min-height: 0;
  min-width: 0;
}

.markup-canvas-column {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.markup-toolbar {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 38px;
  padding: 3px 10px;
  background: #fff;
  border-bottom: 1px solid #dee2e6;
}

.zoom-label {
  min-width: 48px;
  text-align: center;
  font-size: 0.85rem;
}

.markup-viewport {
  position: relative;
  flex: 1;
  overflow: auto;
  padding: 16px;
  background: #f8f9fa;
}

.markup-host {
  position: relative;
  background: #fff;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.12);
}

.markup-host :deep(svg) {
  display: block;
}

.markup-host :deep([data-markup-index]) {
  cursor: pointer;
}

.markup-overlay {
  position: absolute;
  left: 16px;
  top: 16px;
  pointer-events: none;
}

.markup-legend {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-left: auto;
  color: #495057;
  white-space: nowrap;
}

.toolbar-help {
  color: #6c757d;
  font-size: 1rem;
  cursor: help;
}

.legend-swatch {
  display: inline-block;
  width: 10px;
  height: 10px;
  border-radius: 2px;
  margin-right: 4px;
}

.markup-panel {
  width: 280px;
  flex-shrink: 0;
  background: #fff;
  border-left: 1px solid #dee2e6;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.markup-panel-content {
  padding: 10px;
  overflow-y: auto;
}

.markup-panel-content .mb-3 {
  margin-bottom: 0.5rem !important;
}

.markup-panel-content .border.rounded {
  padding: 8px !important;
}

.markup-panel-content .form-label {
  margin-bottom: 2px;
  font-size: 0.78rem;
  color: #495057;
}

.markup-hint {
  margin-bottom: 0.5rem;
}

.markup-panel .nav-tabs .nav-link {
  padding: 6px 10px;
  font-size: 0.85rem;
}

.assignment-list {
  max-height: 220px;
  overflow-y: auto;
  border: 1px solid #e9ecef;
  border-radius: 4px;
}

.assignment-item {
  display: block;
  width: 100%;
  border: 0;
  background: transparent;
  text-align: left;
  padding: 4px 8px;
  font-size: 0.8rem;
}

.assignment-item:hover {
  background: #f1f3f5;
}

.issue {
  display: block;
  width: 100%;
  text-align: left;
  border: 1px solid;
  border-radius: 6px;
  padding: 6px 8px;
  margin-bottom: 6px;
  font-size: 0.82rem;
}

.issue-error {
  border-color: #f1aeb5;
  background: #f8d7da;
  color: #58151c;
}

.issue-warning {
  border-color: #ffe69c;
  background: #fff3cd;
  color: #664d03;
}
</style>
