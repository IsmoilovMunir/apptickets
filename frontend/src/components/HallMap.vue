<template>
  <div class="hall-map-container">
    <button
      v-if="focusedSection"
      type="button"
      class="hall-map-back"
      @click="resetZoom"
    >
      Вся схема
    </button>
    <div class="hall-map-toolbar">
      <button type="button" class="zoom-btn" :disabled="!canZoomOut" @click="zoomOut">−</button>
      <span class="zoom-value">
        <span v-if="zoomPercent > 0">+{{ zoomPercent }}%</span>
        <span v-else>{{ zoomPercent }}%</span>
      </span>
      <button type="button" class="zoom-btn" :disabled="!canZoomIn" @click="zoomIn">+</button>
      <button type="button" class="zoom-btn reset" :disabled="zoom === baseZoom && !focusedSection" @click="resetZoom">100%</button>
    </div>
    <div class="hall-map-viewport" ref="viewport">
      <div v-if="schemeError" class="hall-map-error">{{ schemeError }}</div>
      <div v-else class="hall-map" ref="svgHost" :style="mapStyle" v-html="svgMarkup"></div>
    </div>

    <div
      v-if="seatInfo"
      ref="seatInfoEl"
      class="seat-info-popup"
      :class="{ 'seat-info-popup--below': seatInfo.below }"
      :style="{ left: `${seatInfo.left}px`, top: `${seatInfo.top}px`, '--arrow-left': `${seatInfo.arrowLeft}px` }"
      role="status"
    >
      <div class="seat-info-price">{{ seatInfo.price }}</div>
      <div v-if="seatInfo.section" class="seat-info-section">{{ seatInfo.section }}</div>
      <div class="seat-info-place">{{ seatInfo.place }}</div>
    </div>

    <div v-if="blockedMessage" class="seat-toast">
      {{ blockedMessage }}
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onBeforeUnmount, ref, watch, nextTick, computed } from 'vue';
import type { Seat } from '../types';
import hallSvg from '../assets/hall.svg?raw';
import { useSeatStore } from '../stores/seatStore';
import { resolveAvailableSeatColor } from '../utils/seatColors';
import { normalizeUnnumberedRowSeatsMarkup } from '../utils/unnumberedRowSeats';
import { useSelectionHoldStore } from '../stores/selectionHoldStore';
import { fitSvgViewBoxToContent, readSvgViewBoxSize } from '../utils/svgContentBounds';
import { formatSeatPlace } from '../utils/seatLabel';

const props = defineProps<{
  schemeUrl?: string | null;
}>();

const emit = defineEmits<{
  danceFloorClicked: [data: { availableSeats: number; price: number }];
}>();

const svgHost = ref<HTMLElement | null>(null);
const viewport = ref<HTMLElement | null>(null);
const svgMarkup = ref<string>(props.schemeUrl ? '' : hallSvg);
const loadingScheme = ref(false);
const schemeError = ref<string | null>(null);
const seatStore = useSeatStore();
const selectionHoldStore = useSelectionHoldStore();
const seatElementsById = ref<Map<number, SVGElement>>(new Map());
const seatElementsByLayout = ref<Map<number, SVGElement>>(new Map());
const seatElementsByPosition = ref<Map<string, SVGElement>>(new Map());
const tableElementsByNumber = ref<Map<number, SVGElement>>(new Map());
const MIN_ZOOM = 0.01;
const ZOOM_STEP = 0.2;
const SVG_FALLBACK_WIDTH = 2200;
const SVG_FALLBACK_HEIGHT = 3569;
const zoom = ref(1);
const baseZoom = ref(1);
const mapPan = ref({ x: 0, y: 0 });
const contentSize = ref({ width: SVG_FALLBACK_WIDTH, height: SVG_FALLBACK_HEIGHT });
const maxZoom = computed(() => Math.max(8, baseZoom.value * 16));
type FocusedSection =
  | { kind: 'zone'; name: string; number: string | null }
  | { kind: 'tables' }
  | { kind: 'dance' };
const focusedSection = ref<FocusedSection | null>(null);
let viewportObserver: ResizeObserver | null = null;

const blockedMessage = ref<string | null>(null);
let blockedTimer: number | null = null;

type SeatMeta = {
  seatId?: number;
  tableNumber?: number;
  chairNumber?: number;
};

const parseNumber = (value?: string | null) => {
  if (value == null || value === '') return undefined;
  const numeric = Number(value);
  return Number.isNaN(numeric) ? undefined : numeric;
};

const clampZoom = (value: number) => Math.min(maxZoom.value, Math.max(MIN_ZOOM, value));
const setZoom = (value: number) => {
  const next = Number(clampZoom(value).toFixed(4));
  if (next === zoom.value) return;
  zoom.value = next;
};
const zoomIn = () => {
  mapPan.value = { x: 0, y: 0 };
  setZoom(zoom.value + ZOOM_STEP);
};
const zoomOut = () => {
  mapPan.value = { x: 0, y: 0 };
  setZoom(zoom.value - ZOOM_STEP);
};
const resetZoom = () => {
  focusedSection.value = null;
  mapPan.value = { x: 0, y: 0 };
  setZoom(baseZoom.value);
  nextTick(() => centerViewport('auto'));
};
const bumpZoom = () => setZoom(zoom.value * 1.16);
const zoomPercent = computed(() => Math.round((zoom.value / baseZoom.value - 1) * 100));
const canZoomIn = computed(() => zoom.value < maxZoom.value - 0.02);
const canZoomOut = computed(() => zoom.value > baseZoom.value * 0.4 && zoom.value > MIN_ZOOM + 0.001);
const mapStyle = computed(() => ({
  width: `${contentSize.value.width * zoom.value}px`,
  height: `${contentSize.value.height * zoom.value}px`,
  transform: mapPan.value.x || mapPan.value.y ? `translate(${mapPan.value.x}px, ${mapPan.value.y}px)` : undefined
}));

const getSvgElement = () => svgHost.value?.querySelector('svg') as SVGSVGElement | undefined;

const prepareSvgSize = () => {
  const svgElement = getSvgElement();
  if (!svgElement) {
    contentSize.value = { width: SVG_FALLBACK_WIDTH, height: SVG_FALLBACK_HEIGHT };
    return;
  }
  fitSvgViewBoxToContent(svgElement);
  const size = readSvgViewBoxSize(svgElement);
  contentSize.value = {
    width: size.width || SVG_FALLBACK_WIDTH,
    height: size.height || SVG_FALLBACK_HEIGHT
  };
};

const centerViewport = (behavior: ScrollBehavior = 'auto') => {
  const viewportEl = viewport.value;
  if (!viewportEl) return;
  const targetLeft = Math.max(0, (viewportEl.scrollWidth - viewportEl.clientWidth) / 2);
  const targetTop = Math.max(0, (viewportEl.scrollHeight - viewportEl.clientHeight) / 2);
  viewportEl.scrollTo({ top: targetTop, left: targetLeft, behavior });
};

let lastViewportWidth = 0;
let lastViewportHeight = 0;

const rememberViewportSize = () => {
  const viewportEl = viewport.value;
  if (!viewportEl) return;
  lastViewportWidth = viewportEl.clientWidth;
  lastViewportHeight = viewportEl.clientHeight;
};

const fitToViewport = (options: { preserveRelative?: boolean } = {}) => {
  const { preserveRelative = true } = options;
  const viewportEl = viewport.value;
  if (!viewportEl) return;
  const { width, height } = contentSize.value;
  if (!width || !height) return;
  rememberViewportSize();
  const viewportWidth = Math.max(1, viewportEl.clientWidth - 16);
  const viewportHeight = Math.max(1, viewportEl.clientHeight - 16);
  const targetBase = Math.max(MIN_ZOOM, Math.min(viewportWidth / width, viewportHeight / height));
  if (focusedSection.value && preserveRelative) {
    baseZoom.value = targetBase;
    nextTick(() => fitFocusedSection());
    return;
  }
  if (!preserveRelative) focusedSection.value = null;
  const relative = preserveRelative && baseZoom.value > 0 ? zoom.value / baseZoom.value : 1;
  const nextZoom = Number(clampZoom(targetBase * relative).toFixed(4));
  if (
    preserveRelative &&
    Math.abs(targetBase - baseZoom.value) < 0.0005 &&
    Math.abs(nextZoom - zoom.value) < 0.0005
  ) {
    return;
  }
  baseZoom.value = targetBase;
  setZoom(nextZoom);
  if (!preserveRelative) {
    nextTick(() => centerViewport('auto'));
  }
};

const deriveTableAndChair = (value?: number) => {
  if (value == null || Number.isNaN(value)) {
    return { table: undefined, chair: undefined };
  }
  const normalized = Math.abs(Math.trunc(value));
  if (normalized < 100) {
    return { table: normalized, chair: undefined };
  }
  const table = Math.floor(normalized / 100);
  const remainder = normalized % 100;
  return {
    table,
    chair: remainder === 0 ? undefined : remainder
  };
};

const buildLayoutKey = (tableNumber?: number, chairNumber?: number) => {
  // tableNumber может быть 0 для танцпола, поэтому проверяем !== undefined
  if (tableNumber === undefined || tableNumber === null || chairNumber === undefined || chairNumber === null) return undefined;
  return tableNumber * 100 + chairNumber;
};

// Стул с явными data-table и data-chair относится к указанному столу
// независимо от порядка элементов в SVG.
const hasExplicitSeatPosition = (element: Element) => {
  const table = parseNumber(element.getAttribute('data-table'));
  const chair = parseNumber(element.getAttribute('data-chair'));
  return table !== undefined && table > 0 && chair !== undefined && chair > 0;
};

const extractSeatMeta = (element: Element | null): SeatMeta | null => {
  if (!element) return null;
  const dataset = (element as HTMLElement).dataset;
  if (!dataset) return null;

  let seatId = parseNumber(dataset.seatId ?? dataset.seat ?? dataset.seatNumber ?? dataset.seatindex);
  let tableNumber = parseNumber(dataset.table ?? dataset.tableNumber ?? dataset.tablenumber);
  let chairNumber = parseNumber(dataset.chair ?? dataset.chairNumber ?? dataset.seatindex ?? dataset.seat);

  if (tableNumber && tableNumber >= 100 && !chairNumber) {
    const composite = deriveTableAndChair(tableNumber);
    tableNumber = composite.table;
    chairNumber = composite.chair ?? chairNumber;
  }

  if ((!tableNumber || !chairNumber) && seatId) {
    const composite = deriveTableAndChair(seatId);
    tableNumber = composite.table ?? tableNumber;
    chairNumber = composite.chair ?? chairNumber;
  }

  if ((!tableNumber || !chairNumber) && dataset.table) {
    const compositeValue = parseNumber(dataset.table);
    if (compositeValue) {
      const composite = deriveTableAndChair(compositeValue);
      tableNumber = composite.table ?? tableNumber;
      chairNumber = composite.chair ?? chairNumber;
    }
  }

  if (!seatId && dataset.seatId) {
    seatId = parseNumber(dataset.seatId);
  }

  return { seatId, tableNumber, chairNumber };
};

const buildSeatIndex = () => {
  const host = svgHost.value;
  if (!host) return;
  const idMap = new Map<number, SVGElement>();
  const layoutMap = new Map<number, SVGElement>();
  const positionMap = new Map<string, SVGElement>();
  const tableMap = new Map<number, SVGElement>();
  const nodes = host.querySelectorAll<SVGElement>('[data-seat-id], [data-table], [data-chair]');
  let currentTableNumber: number | undefined;
  nodes.forEach((node) => {
    const tableAttrRaw = node.getAttribute('data-table');
    const tableAttrNumber = parseNumber(tableAttrRaw);
    const isSeatNode =
      !node.hasAttribute('data-row-marker') &&
      (node.hasAttribute('data-seat-id') ||
        node.hasAttribute('data-chair') ||
        (tableAttrNumber != null && tableAttrNumber >= 100));

    if (tableAttrNumber != null && !Number.isNaN(tableAttrNumber) && !isSeatNode) {
      currentTableNumber = tableAttrNumber;
      tableMap.set(tableAttrNumber, node);
    }
    // Специальная обработка для танцпола (tableNumber = 0)
    if (tableAttrNumber === 0) {
      tableMap.set(0, node);
    }

    const meta = extractSeatMeta(node);
    if (!meta) return;
    if (currentTableNumber != null && isSeatNode && !hasExplicitSeatPosition(node)) {
      meta.tableNumber = currentTableNumber;
    }
    if (meta.seatId && !Number.isNaN(meta.seatId)) {
      idMap.set(meta.seatId, node);
    }
    // tableNumber может быть 0 для танцпола, поэтому проверяем !== undefined
    if (meta.tableNumber !== undefined && meta.tableNumber !== null && meta.chairNumber !== undefined && meta.chairNumber !== null) {
      const key = `${meta.tableNumber}-${meta.chairNumber}`;
      if (!positionMap.has(key)) {
        positionMap.set(key, node);
      }
      const layoutKey = buildLayoutKey(meta.tableNumber, meta.chairNumber);
      if (layoutKey !== undefined && !layoutMap.has(layoutKey)) {
        layoutMap.set(layoutKey, node);
      }
    }
  });
  seatElementsById.value = idMap;
  seatElementsByLayout.value = layoutMap;
  seatElementsByPosition.value = positionMap;
  tableElementsByNumber.value = tableMap;
};

const resolveSeatElement = (seatId: number, tableNumber: number, chairNumber: number) => {
  const layoutKey = buildLayoutKey(tableNumber, chairNumber);
  if (layoutKey != null) {
    const byLayout = seatElementsByLayout.value.get(layoutKey);
    if (byLayout) return byLayout;
  }
  const byPosition = seatElementsByPosition.value.get(`${tableNumber}-${chairNumber}`);
  if (byPosition) return byPosition;
  const byId = seatElementsById.value.get(seatId);
  if (byId) return byId;
  return null;
};

const applySeatColor = (node: SVGElement, seat: Seat) => {
  // Танцпол (tableNumber = 0) не красим, сохраняем оригинальный цвет
  if (seat.tableNumber === 0) {
    // Для танцпола сохраняем оригинальный цвет #E46904, если не выбран
    // Используем !important чтобы переопределить CSS правила
    if (seatStore.selected.has(seat.id) || seat.status === 'AVAILABLE') {
      node.style.setProperty('fill', '#E46904', 'important');
    } else {
      node.style.setProperty('fill', '#6c757d', 'important');
    }
    if (seatStore.selected.has(seat.id)) {
      node.style.setProperty('stroke', '#dbff06', 'important');
      node.style.setProperty('stroke-width', '6', 'important');
    } else {
      node.style.removeProperty('stroke');
      node.style.removeProperty('stroke-width');
    }
    return;
  }

  if (seatStore.selected.has(seat.id)) {
    const color = resolveAvailableSeatColor(seat.priceCents, seat.categoryColorHex, seatStore.priceColorMap);
    node.style.fill = color;
    node.style.setProperty('stroke', '#dbff06', 'important');
    node.style.setProperty('stroke-width', '6', 'important');
    return;
  }
  node.style.removeProperty('stroke');
  node.style.removeProperty('stroke-width');
  if (seat.status === 'AVAILABLE') {
    const color = resolveAvailableSeatColor(seat.priceCents, seat.categoryColorHex, seatStore.priceColorMap);
    node.style.fill = color;
  } else {
    // Купленные, забронированные, удерживаемые и заблокированные места — одним серым
    node.style.fill = '#6c757d';
  }
};

const parseRgb = (value: string) => {
  const match = value.match(/rgba?\(\s*(\d+)[,\s]+(\d+)[,\s]+(\d+)/i);
  if (match) return [Number(match[1]), Number(match[2]), Number(match[3])];
  const hex = value.trim().match(/^#([0-9a-f]{6})$/i);
  if (hex) {
    const numeric = parseInt(hex[1], 16);
    return [(numeric >> 16) & 255, (numeric >> 8) & 255, numeric & 255];
  }
  return null;
};

const updateSeatNumberContrast = (node: SVGElement) => {
  const label = node.nextElementSibling;
  if (!(label instanceof SVGTextElement)) return;
  if (label.hasAttribute('data-seat-id') || label.hasAttribute('data-chair') || label.hasAttribute('data-table')) return;
  const rgb = parseRgb(getComputedStyle(node).fill);
  if (!rgb) return;
  const [r, g, b] = rgb.map((channel) => {
    const value = channel / 255;
    return value <= 0.03928 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  });
  const luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b;
  const contrastWithWhite = 1.05 / (luminance + 0.05);
  const contrastWithDark = (luminance + 0.05) / 0.066;
  label.style.setProperty('fill', contrastWithDark >= contrastWithWhite ? '#1f2328' : '#ffffff', 'important');
  label.setAttribute('font-weight', '700');
};

const addSeatTitle = (node: SVGElement, seat: Seat) => {
  const price = new Intl.NumberFormat('ru-RU', {
    style: 'currency',
    currency: 'RUB',
    maximumFractionDigits: 0
  }).format(seat.priceCents / 100);
  const status =
    seatStore.selected.has(seat.id)
      ? 'выбрано'
      : seat.status === 'AVAILABLE'
        ? 'свободно'
        : seat.status === 'SOLD'
          ? 'продано'
          : seat.status === 'HELD'
            ? 'удерживается'
            : 'недоступно';
  const text = `${formatSeatPlace(seat)} · ${price} · ${status}`;
  let title = node.querySelector(':scope > title');
  if (!title) {
    title = document.createElementNS('http://www.w3.org/2000/svg', 'title');
    node.appendChild(title);
  }
  if (title.textContent !== text) title.textContent = text;
};

const updateSeatAppearance = () => {
  if (!seatStore.seats.length) return;
  seatStore.seats.forEach((seat) => {
    const node = resolveSeatElement(seat.id, seat.tableNumber, seat.chairNumber);
    if (!node) return;
    node.classList.remove(
      'seat-available',
      'seat-held',
      'seat-sold',
      'seat-blocked',
      'seat-selected',
      'seat-filtered'
    );
    node.classList.add(`seat-${seat.status.toLowerCase()}`);
    if (seatStore.selected.has(seat.id)) {
      node.classList.add('seat-selected');
    }
    if (seatStore.priceFilter && seat.priceCents !== seatStore.priceFilter) {
      node.classList.add('seat-filtered');
    }
    applySeatColor(node, seat);
    updateSeatNumberContrast(node);
    if (seat.tableNumber !== 0) addSeatTitle(node, seat);
  });
  updateDanceFloorInfo();
  updateTableColors();
};

const updateDanceFloorInfo = () => {
  const host = svgHost.value;
  if (!host) return;

  // Находим все элементы танцпола
  const danceFloorElements = host.querySelectorAll('[data-table="0"].dance-floor');

  if (danceFloorElements.length === 0) return;

  // Получаем информацию о местах танцпола
  const danceFloorSeats = seatStore.seats.filter(s => s.tableNumber === 0);
  const availableSeats = danceFloorSeats.filter(s => s.status === 'AVAILABLE');
  const totalSeats = danceFloorSeats.length;

  // Получаем цену (берем цену первого доступного места)
  const price = availableSeats.length > 0 ? availableSeats[0].priceCents : 0;

  // Форматируем цену
  const formatPrice = (cents: number) => {
    return new Intl.NumberFormat('ru-RU', {
      style: 'currency',
      currency: 'RUB',
      maximumFractionDigits: 0
    }).format(cents / 100);
  };

  const priceText = price > 0 ? formatPrice(price) : 'Цена не установлена';

  // Создаем текст для title
  const titleText = `Танцпол · ${priceText}`;

  // Обновляем title для всех элементов танцпола
  danceFloorElements.forEach((element) => {
    const svgElement = element as SVGElement;
    svgElement.setAttribute('title', titleText);
  });
};

const updateTableColors = () => {
  if (!seatStore.seats.length) return;
  const seen = new Set<number>();

  seatStore.seats.forEach((seat) => {
    const tableNumber = seat.tableNumber;
    // tableNumber может быть 0 для танцпола, поэтому проверяем !== undefined вместо truthy
    if (tableNumber === undefined || tableNumber === null || seen.has(tableNumber)) return;
    seen.add(tableNumber);

    const node = tableElementsByNumber.value.get(tableNumber);
    if (!node) return;

    const seatsForTable = seatStore.seats.filter((s) => s.tableNumber === tableNumber);
    if (!seatsForTable.length) return;

    const totalSeats = seatsForTable.length;
    const soldOrBlockedCount = seatsForTable.filter(
      (s) => s.status !== 'AVAILABLE'
    ).length;
    const allSoldOrBlocked = soldOrBlockedCount === totalSeats && totalSeats > 0;

    if (allSoldOrBlocked) {
      // Если все места за столом куплены/заблокированы — делаем стол полностью "погашенным"
      node.setAttribute('fill', '#6c757d');
      node.setAttribute('opacity', '0.6');
      return;
    }

    // Частично занятый стол: гасим его пропорционально доле купленных мест
    const soldFraction = totalSeats > 0 ? soldOrBlockedCount / totalSeats : 0;
    const availableSeat =
      seatsForTable.find((s) => s.status === 'AVAILABLE') ?? seatsForTable[0];
    const color = resolveAvailableSeatColor(availableSeat.priceCents, availableSeat.categoryColorHex, seatStore.priceColorMap);
    node.setAttribute('fill', color);

    // opacity от 1.0 (0% продано) до 0.0 (100% продано, но этот случай уже обработан выше)
    const opacity = 1 - soldFraction;
    node.setAttribute('opacity', opacity.toFixed(2));
  });
};

const findSeatByMeta = (meta: SeatMeta) => {
  // tableNumber может быть 0 для танцпола, поэтому проверяем !== undefined
  if (meta.tableNumber !== undefined && meta.tableNumber !== null && meta.chairNumber !== undefined && meta.chairNumber !== null) {
    return seatStore.seats.find(
      (seat) => seat.tableNumber === meta.tableNumber && seat.chairNumber === meta.chairNumber
    );
  }
  if (meta.seatId) {
    const byId = seatStore.seats.find((seat) => seat.id === meta.seatId);
    if (byId) return byId;
  }
  return null;
};

const isElementVisible = (element: Element, viewportEl: HTMLElement) => {
  const elementRect = element.getBoundingClientRect();
  const viewportRect = viewportEl.getBoundingClientRect();
  return (
    elementRect.top >= viewportRect.top &&
    elementRect.bottom <= viewportRect.bottom &&
    elementRect.left >= viewportRect.left &&
    elementRect.right <= viewportRect.right
  );
};

const scrollIntoView = (element: Element | null | undefined, behavior: ScrollBehavior = 'smooth') => {
  if (!element) return;
  const viewportEl = viewport.value;
  if (!viewportEl) {
    element.scrollIntoView({ behavior, block: 'center', inline: 'center' });
    return;
  }
  const elementRect = element.getBoundingClientRect();
  const viewportRect = viewportEl.getBoundingClientRect();
  const offsetX = elementRect.left - viewportRect.left - viewportRect.width / 2 + elementRect.width / 2;
  const offsetY = elementRect.top - viewportRect.top - viewportRect.height / 2 + elementRect.height / 2;
  if (Math.abs(offsetX) < 1 && Math.abs(offsetY) < 1) return;
  viewportEl.scrollBy({ left: offsetX, top: offsetY, behavior });
};

const ZONE_ZOOM_FACTOR = 1.2;

const isPhoneMap = () => window.matchMedia('(max-width: 767px)').matches;

const escapeAttr = (value: string) => value.replace(/\\/g, '\\\\').replace(/"/g, '\\"');

const isMeasurableMapElement = (element: Element) => {
  if (element.hasAttribute('data-row-marker')) return false;
  if (element instanceof SVGTextElement && (element.getAttribute('font-size') === '1' || element.getAttribute('fill') === 'none')) {
    return false;
  }
  return true;
};

const svgUserBox = (svg: SVGSVGElement, element: Element) => {
  if (!isMeasurableMapElement(element)) return null;
  if (!(element instanceof SVGGraphicsElement) || typeof element.getBBox !== 'function') return null;
  try {
    const box = element.getBBox();
    if (!box.width && !box.height) return null;
    const matrix = element.getCTM();
    const root = svg.getCTM();
    if (!matrix || !root) return new DOMRect(box.x, box.y, box.width, box.height);
    const transform = root.inverse().multiply(matrix);
    const points = [
      new DOMPoint(box.x, box.y),
      new DOMPoint(box.x + box.width, box.y),
      new DOMPoint(box.x, box.y + box.height),
      new DOMPoint(box.x + box.width, box.y + box.height)
    ].map((point) => point.matrixTransform(transform));
    const xs = points.map((point) => point.x);
    const ys = points.map((point) => point.y);
    return new DOMRect(
      Math.min(...xs),
      Math.min(...ys),
      Math.max(...xs) - Math.min(...xs),
      Math.max(...ys) - Math.min(...ys)
    );
  } catch {
    return null;
  }
};

const unionRects = (rects: DOMRect[]) => {
  if (!rects.length) return null;
  const left = Math.min(...rects.map((rect) => rect.left));
  const top = Math.min(...rects.map((rect) => rect.top));
  const right = Math.max(...rects.map((rect) => rect.right));
  const bottom = Math.max(...rects.map((rect) => rect.bottom));
  return new DOMRect(left, top, right - left, bottom - top);
};

const collectZoneElements = (zone: Element) => {
  const host = svgHost.value;
  const elements: Element[] = [zone];
  if (!host) return elements;
  const name = zone.getAttribute('data-zone-name');
  const number = zone.getAttribute('data-zone-number');
  const pushVisible = (element: Element) => {
    if (!isMeasurableMapElement(element) || elements.includes(element)) return;
    elements.push(element);
  };
  if (name) {
    host.querySelectorAll(`[data-zone="${escapeAttr(name)}"]`).forEach(pushVisible);
  }
  if (number) {
    host.querySelectorAll(`[data-zone-number="${escapeAttr(number)}"]`).forEach(pushVisible);
  }
  return elements;
};

const collectTablesElements = () => {
  const host = svgHost.value;
  if (!host) return [] as Element[];
  return Array.from(host.querySelectorAll<SVGElement>('[data-table], [data-seat-id]')).filter((element) => {
    if (!isMeasurableMapElement(element)) return false;
    if (element.getAttribute('data-table') === '0' || element.classList.contains('dance-floor')) return false;
    if (element.hasAttribute('data-zone') || element.closest('[data-zone], .scheme-zone')) return false;
    return true;
  });
};

const collectDanceElements = () => {
  const host = svgHost.value;
  if (!host) return [] as Element[];
  return Array.from(host.querySelectorAll('[data-table="0"], .dance-floor'));
};

const findZoneElement = (name?: string | null, number?: string | null) => {
  const host = svgHost.value;
  if (!host) return null;
  if (name) {
    const byName = host.querySelector(`.scheme-zone[data-zone-name="${escapeAttr(name)}"], [data-zone-name="${escapeAttr(name)}"]`);
    if (byName) return byName;
  }
  if (number) {
    return host.querySelector(`.scheme-zone[data-zone-number="${escapeAttr(number)}"]`);
  }
  return null;
};

const sectionElements = (section: FocusedSection) => {
  if (section.kind === 'zone') {
    const zone = findZoneElement(section.name, section.number);
    return zone ? collectZoneElements(zone) : [];
  }
  if (section.kind === 'tables') return collectTablesElements();
  return collectDanceElements();
};

const visibleScreenRects = (elements: Element[]) =>
  elements
    .filter(isMeasurableMapElement)
    .map((element) => element.getBoundingClientRect())
    .filter((rect) => rect.width > 0 || rect.height > 0);

const scrollElementsToCenter = (elements: Element[]) => {
  const viewportEl = viewport.value;
  if (!viewportEl || !elements.length) return;
  mapPan.value = { x: 0, y: 0 };
  const union = unionRects(visibleScreenRects(elements));
  if (!union) return;
  const viewportRect = viewportEl.getBoundingClientRect();
  const nextLeft = viewportEl.scrollLeft + union.left - viewportRect.left - viewportRect.width / 2 + union.width / 2;
  const nextTop = viewportEl.scrollTop + union.top - viewportRect.top - viewportRect.height / 2 + union.height / 2;
  const maxLeft = Math.max(0, viewportEl.scrollWidth - viewportEl.clientWidth);
  const maxTop = Math.max(0, viewportEl.scrollHeight - viewportEl.clientHeight);
  viewportEl.scrollTo({
    left: Math.min(maxLeft, Math.max(0, nextLeft)),
    top: Math.min(maxTop, Math.max(0, nextTop)),
    behavior: 'auto'
  });
  const centered = unionRects(visibleScreenRects(elements));
  if (!centered) return;
  const afterRect = viewportEl.getBoundingClientRect();
  mapPan.value = {
    x: afterRect.left + afterRect.width / 2 - (centered.left + centered.width / 2),
    y: afterRect.top + afterRect.height / 2 - (centered.top + centered.height / 2)
  };
};

const fitElementsToViewport = (elements: Element[]) => {
  const svg = getSvgElement();
  const viewportEl = viewport.value;
  if (!svg || !viewportEl || !elements.length) return false;
  const seatElements = elements.filter(
    (element) => element.hasAttribute('data-seat-id') || element.getAttribute('data-table') === '0'
  );
  const fitTargets = seatElements.length ? seatElements : elements;
  const union = unionRects(
    fitTargets.map((element) => svgUserBox(svg, element)).filter((box): box is DOMRect => !!box)
  );
  if (!union || union.width <= 0 || union.height <= 0) return false;
  const viewBox = svg.viewBox.baseVal;
  const unitX = contentSize.value.width / (viewBox.width || contentSize.value.width || 1);
  const unitY = contentSize.value.height / (viewBox.height || contentSize.value.height || 1);
  const padX = seatElements.length ? 28 : 10;
  const padTop = seatElements.length ? 36 : 12;
  const padBottom = isPhoneMap() ? (seatElements.length ? 64 : 56) : 12;
  const availableWidth = Math.max(1, viewportEl.clientWidth - padX * 2);
  const availableHeight = Math.max(1, viewportEl.clientHeight - padTop - padBottom);
  const widthAtUnitZoom = union.width * unitX;
  const heightAtUnitZoom = union.height * unitY;
  if (!widthAtUnitZoom || !heightAtUnitZoom) return false;
  let nextZoom = Math.min(availableWidth / widthAtUnitZoom, availableHeight / heightAtUnitZoom);
  if (isPhoneMap() && seatElements.length) {
    const sampleBox = svgUserBox(svg, seatElements[0]);
    const seatUnit = sampleBox ? Math.max(sampleBox.width, sampleBox.height) : 0;
    const minSeatPx = 22;
    if (seatUnit > 0) {
      const seatPx = seatUnit * unitX * nextZoom;
      if (seatPx < minSeatPx) {
        nextZoom = minSeatPx / (seatUnit * unitX);
      }
    }
  }
  mapPan.value = { x: 0, y: 0 };
  setZoom(nextZoom);
  nextTick(() => {
    requestAnimationFrame(() => {
      requestAnimationFrame(() => scrollElementsToCenter(fitTargets));
    });
  });
  return true;
};

const fitFocusedSection = () => {
  const section = focusedSection.value;
  if (!section) return;
  fitElementsToViewport(sectionElements(section));
};

const focusSection = (section: FocusedSection, elements: Element[]) => {
  focusedSection.value = section;
  if (!fitElementsToViewport(elements)) {
    focusedSection.value = null;
  }
};

const focusZoneToScreen = (zone: Element) => {
  const name = zone.getAttribute('data-zone-name') || zone.getAttribute('data-zone') || '';
  focusSection(
    { kind: 'zone', name, number: zone.getAttribute('data-zone-number') },
    collectZoneElements(zone)
  );
};

type SeatInfo = {
  seatId: number;
  price: string;
  section: string;
  place: string;
  left: number;
  top: number;
  arrowLeft: number;
  below: boolean;
};

const seatInfo = ref<SeatInfo | null>(null);
const seatInfoEl = ref<HTMLElement | null>(null);
let seatInfoHideTimer: number | null = null;

const formatSeatPrice = (cents: number) =>
  `${new Intl.NumberFormat('ru-RU', { maximumFractionDigits: 0 }).format(cents / 100)} руб.`;

const seatInfoContent = (seat: Seat) => {
  const row = seat.displayRowNumber ?? seat.tableNumber;
  const section = seat.zoneName || seat.categoryName?.replace(/\s*\d+[\s₽]*/g, '').trim() || '';
  let place: string;
  if (seat.zoneName || seat.displayRowNumber != null) {
    place = `${row} ряд, ${seat.chairNumber} место`;
  } else {
    place = `Стол ${seat.tableNumber}, место ${seat.chairNumber}`;
  }
  return {
    price: formatSeatPrice(seat.priceCents),
    section,
    place
  };
};

const positionSeatInfo = () => {
  const info = seatInfo.value;
  const container = viewport.value?.closest('.hall-map-container') as HTMLElement | null;
  if (!info || !container) return;
  const seat = seatStore.seats.find((item) => item.id === info.seatId);
  if (!seat || !seatStore.selected.has(seat.id)) {
    seatInfo.value = null;
    return;
  }
  const element = resolveSeatElement(seat.id, seat.tableNumber, seat.chairNumber);
  if (!element) return;
  const seatRect = element.getBoundingClientRect();
  const containerRect = container.getBoundingClientRect();
  const viewportRect = viewport.value!.getBoundingClientRect();
  const popup = seatInfoEl.value;
  const popupWidth = popup?.offsetWidth || 150;
  const popupHeight = popup?.offsetHeight || 78;
  const seatCenterX = seatRect.left + seatRect.width / 2 - containerRect.left;
  const seatTop = seatRect.top - containerRect.top;
  const seatBottom = seatRect.bottom - containerRect.top;
  const gap = 10;
  const below = seatTop - popupHeight - gap < viewportRect.top - containerRect.top;
  const minLeft = viewportRect.left - containerRect.left + 6;
  const maxLeft = viewportRect.right - containerRect.left - popupWidth - 6;
  const left = Math.min(Math.max(seatCenterX - popupWidth / 2, minLeft), Math.max(minLeft, maxLeft));
  const top = below ? seatBottom + gap : seatTop - popupHeight - gap;
  const arrowLeft = Math.min(Math.max(seatCenterX - left, 14), popupWidth - 14);
  const hidden =
    seatRect.bottom < viewportRect.top ||
    seatRect.top > viewportRect.bottom ||
    seatRect.right < viewportRect.left ||
    seatRect.left > viewportRect.right;
  seatInfo.value = {
    ...info,
    ...seatInfoContent(seat),
    left,
    top,
    arrowLeft,
    below
  };
  if (popup) popup.style.visibility = hidden ? 'hidden' : 'visible';
};

const showSeatInfo = (seat: Seat) => {
  if (seatInfoHideTimer !== null) {
    clearTimeout(seatInfoHideTimer);
    seatInfoHideTimer = null;
  }
  seatInfo.value = {
    seatId: seat.id,
    ...seatInfoContent(seat),
    left: 0,
    top: 0,
    arrowLeft: 0,
    below: false
  };
  nextTick(() => {
    positionSeatInfo();
    requestAnimationFrame(positionSeatInfo);
  });
};

const hideSeatInfo = () => {
  seatInfo.value = null;
};

const followSeatInfo = () => {
  if (seatInfo.value) positionSeatInfo();
};

const focusZone = (zone: Element) => {
  if (isPhoneMap()) {
    focusZoneToScreen(zone);
    return;
  }
  setZoom(zoom.value * ZONE_ZOOM_FACTOR);
  nextTick(() => {
    requestAnimationFrame(() => scrollIntoView(zone));
  });
};

const handleSeatClick = (event: Event) => {
  const clicked = event.target as Element | null;
  const seatTarget = clicked?.closest<HTMLElement>('[data-seat-id],[data-table],[data-chair]');
  const zone = clicked?.closest<HTMLElement>('.scheme-zone, [data-zone-name]');
  if (zone && !seatTarget) {
    focusZone(zone);
    return;
  }

  const target = seatTarget;
  const meta = extractSeatMeta(target as Element);
  if (!meta) return;

  if (isPhoneMap()) {
    const seatZoneName =
      target?.closest('[data-zone]')?.getAttribute('data-zone') ||
      target?.getAttribute('data-zone') ||
      null;
    const seatZoneNumber =
      target?.closest('[data-zone-number]')?.getAttribute('data-zone-number') ||
      target?.getAttribute('data-zone-number') ||
      null;
    const seatZone = findZoneElement(seatZoneName, seatZoneNumber);
    const focused = focusedSection.value;
    if (seatZone && (!focused || focused.kind !== 'zone' || focused.name !== (seatZoneName || seatZone.getAttribute('data-zone-name')))) {
      focusZoneToScreen(seatZone);
      return;
    }
    if (meta.tableNumber === 0 && focused?.kind !== 'dance') {
      focusSection({ kind: 'dance' }, collectDanceElements());
      return;
    }
    if (meta.tableNumber && meta.tableNumber !== 0 && !seatZone && focused?.kind !== 'tables') {
      focusSection({ kind: 'tables' }, collectTablesElements());
      return;
    }
  }
  
  // Специальная обработка для танцпола (tableNumber = 0)
  if (meta.tableNumber === 0) {
    const danceFloorSeats = seatStore.seats.filter(
      (s) => s.tableNumber === 0 && (s.status === 'AVAILABLE' || selectionHoldStore.danceFloorSeatIds.includes(s.id))
    );
    
    if (danceFloorSeats.length === 0) {
      blockedMessage.value = 'Танцпол полностью занят. Пожалуйста, выберите другое место.';
      if (blockedTimer !== null) {
        clearTimeout(blockedTimer);
      }
      blockedTimer = window.setTimeout(() => {
        blockedMessage.value = null;
        blockedTimer = null;
      }, 3000);
      return;
    }
    
    // Отправляем событие родительскому компоненту для показа quantity selector
    emit('danceFloorClicked', {
      availableSeats: danceFloorSeats.length,
      price: danceFloorSeats[0].priceCents
    });
    return;
  }
  
  const seat = findSeatByMeta(meta);
  if (!seat) {
    if (meta.tableNumber) {
      const seatsForTable = seatStore.seats.filter(
        (s) => s.tableNumber === meta.tableNumber
      );
      const allSoldOrBlocked =
        seatsForTable.length > 0 &&
        seatsForTable.every((s) => s.status !== 'AVAILABLE');

      // Если весь стол уже занят — показываем такое же всплывающее сообщение
      if (allSoldOrBlocked) {
        blockedMessage.value = 'Этот стол уже полностью занят. Пожалуйста, выберите другой стол.';
        if (blockedTimer !== null) {
          clearTimeout(blockedTimer);
        }
        blockedTimer = window.setTimeout(() => {
          blockedMessage.value = null;
          blockedTimer = null;
        }, 3000);
        return;
      }

      // Иначе просто фокусируем и немного увеличиваем зум
      setZoom(zoom.value * 1.2);
      scrollIntoView(tableElementsByNumber.value.get(meta.tableNumber) ?? target ?? null);
    }
    return;
  }
  // Если место уже занято или недоступно — показываем сообщение и не даём его выбрать
  if (seat.status !== 'AVAILABLE' && !seatStore.selected.has(seat.id)) {
    blockedMessage.value = 'Это место уже занято. Пожалуйста, выберите другое место.';
    if (blockedTimer !== null) {
      clearTimeout(blockedTimer);
    }
    blockedTimer = window.setTimeout(() => {
      blockedMessage.value = null;
      blockedTimer = null;
    }, 3000);
    return;
  }
  const wasSelected = seatStore.selected.has(seat.id);
  seatStore.toggleSeat(seat.id);
  if (wasSelected) {
    if (seatInfo.value?.seatId === seat.id) hideSeatInfo();
    return;
  }
  showSeatInfo(seat);

  const seatElement = resolveSeatElement(seat.id, seat.tableNumber, seat.chairNumber);
  const viewportEl = viewport.value;
  if (seatElement && viewportEl && !isElementVisible(seatElement, viewportEl)) {
    nextTick(() => {
      requestAnimationFrame(() => scrollIntoView(seatElement, 'auto'));
    });
  }
};

const loadSchemeFromUrl = async (url: string) => {
  loadingScheme.value = true;
  schemeError.value = null;
  try {
    const response = await fetch(url);
    if (!response.ok) {
      throw new Error(`Failed to load scheme: ${response.status}`);
    }
    const svgText = await response.text();
    if (!svgText.includes('<svg')) {
      throw new Error('Scheme response is not an SVG');
    }
    svgMarkup.value = normalizeUnnumberedRowSeatsMarkup(svgText);
    await nextTick();
    hydrateSvg();
    fitToViewport({ preserveRelative: false });
    centerViewport('auto');
  } catch (error) {
    console.error('Error loading scheme from URL:', error);
    svgMarkup.value = '';
    schemeError.value = 'Не удалось загрузить схему зала. Обновите страницу или загрузите схему ещё раз.';
  } finally {
    loadingScheme.value = false;
  }
};

const hydrateSvg = (options: { fitViewBox?: boolean } = {}) => {
  const { fitViewBox = true } = options;
  // Находим элемент танцпола и добавляем атрибут data-table="0"
  const host = svgHost.value;
  if (host) {

    // Ищем все кружки с data-table="0" (танцпол)
    const danceFloorCircles = host.querySelectorAll('[data-table="0"]');
    danceFloorCircles.forEach((circle) => {
      const circleEl = circle as SVGElement;
      circleEl.classList.add('dance-floor');
      // Принудительно устанавливаем оранжевый цвет для танцпола, если не выбран
      if (!circleEl.classList.contains('seat-selected')) {
        circleEl.style.setProperty('fill', '#E46904', 'important');
      }
    });

    // Ищем элемент танцпола по data-seat-id="7" или по цвету #E46904
    const danceFloorElement = host.querySelector('[data-seat-id="7"]:not([data-chair])') as SVGElement;
    if (danceFloorElement) {
      danceFloorElement.setAttribute('data-table', '0');
      // Добавляем класс для идентификации танцпола
      danceFloorElement.classList.add('dance-floor');
      if (!danceFloorElement.classList.contains('seat-selected')) {
        danceFloorElement.style.setProperty('fill', '#E46904', 'important');
      }
    }

    // Также ищем по цвету на случай, если data-seat-id другой
    const allCircles = host.querySelectorAll('circle[fill="#E46904"], circle[fill="#e46904"]');
    allCircles.forEach((circle) => {
      if (!circle.hasAttribute('data-table')) {
        const circleEl = circle as SVGElement;
        circleEl.setAttribute('data-table', '0');
        circleEl.classList.add('dance-floor');
        if (!circleEl.classList.contains('seat-selected')) {
          circleEl.style.setProperty('fill', '#E46904', 'important');
        }
      }
    });
  }
  buildSeatIndex();
  updateSeatAppearance();
  updateDanceFloorInfo();
  if (fitViewBox) prepareSvgSize();
  host?.querySelectorAll<SVGElement>('.scheme-zone, [data-zone-name]').forEach((zone) => {
    zone.style.cursor = 'pointer';
    if (!zone.hasAttribute('data-zone-press')) {
      zone.setAttribute('data-zone-press', 'true');
      const press = () => zone.classList.add('zone-pressed');
      const release = () => {
        window.setTimeout(() => zone.classList.remove('zone-pressed'), 280);
      };
      zone.addEventListener('pointerdown', press);
      zone.addEventListener('pointerup', release);
      zone.addEventListener('pointercancel', release);
      zone.addEventListener('pointerleave', () => zone.classList.remove('zone-pressed'));
    }
    const name = zone.getAttribute('data-zone-name');
    let title = zone.querySelector(':scope > title');
    if (!title) {
      title = document.createElementNS('http://www.w3.org/2000/svg', 'title');
      zone.insertBefore(title, zone.firstChild);
    }
    title.textContent = name ? `${name}: нажмите, чтобы приблизить` : 'Нажмите, чтобы приблизить зону';
  });
};

onMounted(async () => {
  if (props.schemeUrl) {
    await loadSchemeFromUrl(props.schemeUrl);
  } else {
    await nextTick();
    hydrateSvg();
    fitToViewport({ preserveRelative: false });
    centerViewport('auto');
  }
  
  svgHost.value?.addEventListener('click', handleSeatClick);
  viewport.value?.addEventListener('scroll', followSeatInfo, { passive: true });
  viewportObserver = new ResizeObserver(() => {
    const viewportEl = viewport.value;
    if (!viewportEl) return;
    if (viewportEl.clientWidth === lastViewportWidth && viewportEl.clientHeight === lastViewportHeight) {
      return;
    }
    fitToViewport();
  });
  if (viewport.value) {
    viewportObserver.observe(viewport.value);
  }
});

watch(
  () => props.schemeUrl,
  async (newUrl) => {
    if (newUrl) {
      await loadSchemeFromUrl(newUrl);
    } else {
      schemeError.value = null;
      svgMarkup.value = hallSvg;
      await nextTick();
      hydrateSvg();
      fitToViewport({ preserveRelative: false });
      centerViewport('auto');
    }
  }
);

onBeforeUnmount(() => {
  svgHost.value?.removeEventListener('click', handleSeatClick);
  viewport.value?.removeEventListener('scroll', followSeatInfo);
  if (seatInfoHideTimer !== null) clearTimeout(seatInfoHideTimer);
  viewportObserver?.disconnect();
  viewportObserver = null;
});

watch(
  () => ({
    seats: seatStore.seats.map((seat) => ({
      id: seat.id,
      status: seat.status,
      price: seat.priceCents
    })),
    selected: Array.from(seatStore.selected.values()),
    filter: seatStore.priceFilter,
    colors: seatStore.priceColorMap
  }),
  () => {
    updateSeatAppearance();
    updateDanceFloorInfo();
    nextTick(followSeatInfo);
  },
  { deep: true }
);

watch(zoom, () => nextTick(followSeatInfo));

watch(
  () => seatStore.seats.length,
  () => {
    nextTick(() => {
      hydrateSvg({ fitViewBox: false });
    });
  }
);
</script>

<style scoped>
.hall-map-error {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 240px;
  padding: 1.5rem;
  text-align: center;
  color: var(--bs-secondary-color, #6c757d);
}
</style>


