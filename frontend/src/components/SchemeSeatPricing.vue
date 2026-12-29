<template>
  <div class="pricing-editor mb-4">
    <div class="pricing-editor__head">
      <strong><i class="bi bi-tags me-1"></i> Цены по зонам, рядам и местам</strong>
      <button type="button" class="pricing-btn" :disabled="loading" @click="load">
        <i class="bi bi-arrow-clockwise me-1"></i> Обновить
      </button>
    </div>
    <div class="card-body">
      <div v-if="loading" class="text-center py-3">
        <span class="spinner-border spinner-border-sm"></span>
      </div>
      <p v-else-if="loadError" class="text-danger mb-0">{{ loadError }}</p>
      <div v-else-if="layout && !layout.hasScheme" class="text-body-secondary">
        У мероприятия нет схемы зала. Выберите схему из библиотеки в форме мероприятия.
      </div>

      <template v-else-if="layout?.layout">
        <p class="small text-body-secondary mb-2">
          <template v-if="layout.schemeName">Схема «{{ layout.schemeName }}». </template>
          У каждой зоны свои ряды и места. Цену можно задать всей зоне, отдельному ряду или одному месту.
          Для танцпола указываются количество мест и цена. Цены сохраняются только для этого мероприятия.
        </p>

        <div v-if="layout.layout.errors.length" class="pricing-alert pricing-alert--error">
          В разметке схемы есть ошибки:
          <ul class="mb-0">
            <li v-for="issue in uniqueErrors" :key="issue.message">
              {{ issue.message }}<template v-if="issue.count > 1"> ({{ issue.count }})</template>
            </li>
          </ul>
        </div>

        <div v-if="pricing && !pricing.hasZones && pricing.seats.length" class="pricing-alert pricing-alert--warn">
          На схеме нет зон. В редакторе схемы добавьте зоны инструментом «Зона» и обведите ими места,
          например Партер, Фойе, 2 этаж и VIP зона. После обновления схемы мероприятия места появятся в списке своих зон.
        </div>

        <div v-if="pricePalette.length" class="price-palette mb-3">
          <div class="fw-semibold small mb-2">Ценовая палитра</div>
          <p class="small text-body-secondary mb-2">
            Каждая цена получает свой цвет. Его можно задать для цены, ряда, секции или отдельного места.
          </p>
          <div class="d-flex flex-wrap gap-2">
            <label v-for="item in pricePalette" :key="item.priceCents" class="price-palette__item">
              <input
                type="color"
                :value="item.color"
                :aria-label="`Цвет цены ${item.label}`"
                @input="setPriceColor(item.priceCents, ($event.target as HTMLInputElement).value)"
              />
              <span>{{ item.label }}</span>
              <span class="text-body-secondary">{{ item.count }}</span>
            </label>
          </div>
        </div>

        <div v-if="zones.length" class="d-flex flex-wrap gap-2 mb-3">
          <button
            v-for="zone in zones"
            :key="zone.name"
            type="button"
            class="badge rounded-pill border text-dark bg-white d-inline-flex align-items-center gap-1"
            @click="selectZone(zone.name)"
          >
            <span
              v-for="color in zone.colors"
              :key="`${zone.name}-${color}`"
              class="legend-dot"
              :style="{ background: color }"
            ></span>
            {{ zone.name }}
            <span class="text-body-secondary">({{ zone.count }})</span>
          </button>
          <span v-if="pricing?.hasDanceFloor" class="badge rounded-pill border text-dark bg-white d-inline-flex align-items-center gap-1">
            <span class="legend-dot" style="background: #e46904"></span>
            Танцпол
            <span class="text-body-secondary">({{ danceFloorCapacity || 0 }})</span>
          </span>
        </div>

        <div class="row g-3">
          <div class="col-xl-6">
            <div class="position-relative">
              <div
                ref="mapHost"
                class="scheme-price-map"
                @pointerdown="onPointerDown"
                @pointermove="onPointerMove"
                @pointerup="onPointerUp"
                @pointercancel="onPointerUp"
                v-html="svgMarkup"
              ></div>
              <div
                v-if="marquee"
                class="selection-box"
                :style="{
                  left: marquee.left + 'px',
                  top: marquee.top + 'px',
                  width: marquee.width + 'px',
                  height: marquee.height + 'px'
                }"
              ></div>
            </div>
            <div class="small text-body-secondary mt-1">
              Нажмите на место или протяните рамку, чтобы выделить места. Shift или Ctrl добавляет места к выделению.
              Выделено: {{ selectedKeys.size }}.
            </div>

            <div class="border rounded p-2 mt-2">
              <div class="fw-semibold small mb-2">Цена для выделенных мест</div>
              <div class="d-flex flex-wrap align-items-end gap-2">
                <div>
                  <label class="form-label small mb-1">Цена, ₽</label>
                  <input v-model="selectionPrice" type="number" min="0" step="1" class="form-control form-control-sm" style="width: 140px" />
                </div>
                <button type="button" class="pricing-btn pricing-btn--dark" :disabled="!selectedKeys.size" @click="applySelectionPrice">
                  Применить к выделенным
                </button>
                <button type="button" class="pricing-btn" :disabled="!selectedKeys.size" @click="clearSelection">
                  Снять выделение
                </button>
              </div>
            </div>
          </div>

          <div class="col-xl-6">
            <div v-if="pricing?.hasDanceFloor" class="border rounded p-2 mb-3 dance-floor-box">
              <div class="d-flex align-items-center gap-2 mb-2">
                <span class="legend-dot" style="background: #e46904"></span>
                <strong>Танцпол</strong>
              </div>
              <div class="row g-2">
                <div class="col-6">
                  <label class="form-label small mb-1">Количество мест</label>
                  <input v-model.number="danceFloorCapacity" type="number" min="1" class="form-control form-control-sm" />
                </div>
                <div class="col-6">
                  <label class="form-label small mb-1">Цена, ₽</label>
                  <div class="d-flex align-items-center gap-1">
                    <input v-model="danceFloorPrice" type="number" min="0" step="1" class="form-control form-control-sm" @input="paint" />
                    <input
                      v-if="priceToCents(danceFloorPrice)"
                      type="color"
                      class="price-color-input"
                      :value="colorForPrice(priceToCents(danceFloorPrice))"
                      aria-label="Цвет цены танцпола"
                      @input="setPriceColor(priceToCents(danceFloorPrice) || 0, ($event.target as HTMLInputElement).value)"
                    />
                  </div>
                </div>
              </div>
            </div>

            <div class="price-list">
              <div v-for="zone in zones" :key="zone.name" class="zone-block border rounded mb-2">
                <div class="zone-header d-flex flex-wrap align-items-center gap-2 p-2">
                  <button type="button" class="btn btn-sm btn-link p-0 text-decoration-none" @click="zone.collapsed = !zone.collapsed">
                    <i class="bi" :class="zone.collapsed ? 'bi-chevron-right' : 'bi-chevron-down'"></i>
                  </button>
                  <span
                    v-for="color in zone.colors"
                    :key="`${zone.name}-dot-${color}`"
                    class="legend-dot"
                    :style="{ background: color }"
                  ></span>
                  <button type="button" class="btn btn-sm btn-link p-0 fw-semibold text-decoration-none text-dark" @click="selectZone(zone.name)">
                    {{ zone.name }}
                  </button>
                  <span class="small text-body-secondary">{{ zone.count }} мест</span>
                  <div class="ms-auto d-flex align-items-center gap-1">
                    <input
                      v-if="zone.priceCents"
                      type="color"
                      class="price-color-input"
                      :value="colorForPrice(zone.priceCents)"
                      :aria-label="`Цвет зоны ${zone.name}`"
                      @input="setPriceColor(zone.priceCents, ($event.target as HTMLInputElement).value)"
                    />
                    <input
                      v-model="zone.price"
                      type="number"
                      min="0"
                      step="1"
                      class="form-control form-control-sm"
                      style="width: 110px"
                      placeholder="Цена, ₽"
                      :aria-label="`Цена зоны ${zone.name}`"
                    />
                    <button type="button" class="pricing-btn" @click="applyZonePrice(zone)">
                      Применить к зоне
                    </button>
                  </div>
                </div>

                <div v-if="!zone.collapsed" class="px-2 pb-2">
                  <div v-for="row in zone.rows" :key="row.key" class="row-block border-top pt-2 mt-1">
                    <div class="d-flex flex-wrap align-items-center gap-2 mb-1">
                      <span
                        v-for="color in row.colors"
                        :key="`${row.key}-dot-${color}`"
                        class="legend-dot"
                        :style="{ background: color }"
                      ></span>
                      <button type="button" class="btn btn-sm btn-link p-0 fw-semibold text-decoration-none" @click="selectRow(zone.name, row.displayRow)">
                        Ряд {{ row.displayRow }}
                      </button>
                      <span class="small text-body-secondary">{{ row.seats.length }} мест</span>
                      <div class="ms-auto d-flex align-items-center gap-1">
                        <input
                          v-if="row.priceCents"
                          type="color"
                          class="price-color-input"
                          :value="colorForPrice(row.priceCents)"
                          :aria-label="`Цвет ряда ${row.displayRow} зоны ${zone.name}`"
                          @input="setPriceColor(row.priceCents, ($event.target as HTMLInputElement).value)"
                        />
                        <input
                          v-model="row.price"
                          type="number"
                          min="0"
                          step="1"
                          class="form-control form-control-sm"
                          style="width: 110px"
                          placeholder="Цена, ₽"
                          :aria-label="`Цена ряда ${row.displayRow} зоны ${zone.name}`"
                        />
                        <button type="button" class="pricing-btn" @click="applyRowPrice(row)">
                          Применить к ряду
                        </button>
                      </div>
                    </div>
                    <div class="seat-price-grid">
                      <label
                        v-for="seat in row.seats"
                        :key="seat.key"
                        class="seat-price"
                        :class="{ selected: selectedKeys.has(seat.key), locked: seat.status === 'SOLD' || seat.status === 'HELD' }"
                      >
                        <span class="seat-price-name" @click.prevent="selectSeat(seat.key)">
                          {{ zone.name }}, ряд {{ row.displayRow }}, место {{ seat.chairNumber }}
                        </span>
                        <span class="input-group input-group-sm">
                          <span class="input-group-text p-1">
                            <input
                              v-if="priceToCents(seat.price)"
                              type="color"
                              class="price-color-input"
                              :value="colorForPrice(priceToCents(seat.price))"
                              :aria-label="`Цвет места ${seat.chairNumber} ряда ${row.displayRow}`"
                              @input="setPriceColor(priceToCents(seat.price) || 0, ($event.target as HTMLInputElement).value)"
                            />
                          </span>
                          <input
                            v-model="seat.price"
                            type="number"
                            min="0"
                            step="1"
                            class="form-control"
                            :aria-label="`${zone.name}, ряд ${row.displayRow}, место ${seat.chairNumber}, цена`"
                            @focus="selectSeat(seat.key, true)"
                            @input="onSeatPriceInput"
                          />
                          <span class="input-group-text">₽</span>
                        </span>
                        <span v-if="seat.status === 'SOLD'" class="small text-body-secondary">продано</span>
                        <span v-else-if="seat.status === 'HELD'" class="small text-body-secondary">забронировано</span>
                      </label>
                    </div>
                  </div>
                </div>
              </div>
              <div v-if="!zones.length && !pricing?.hasDanceFloor" class="text-body-secondary small">
                На схеме нет мест.
              </div>
            </div>

            <button type="button" class="pricing-btn pricing-btn--primary" :disabled="saving || layout.layout.errors.length > 0" @click="save">
              <span v-if="saving" class="spinner-border spinner-border-sm me-1"></span>
              Сохранить места и цены
            </button>
            <div class="small text-body-secondary mt-2">
              Проданные и забронированные места при сохранении сохраняют прежнюю цену.
            </div>
          </div>
        </div>
      </template>

      <p v-if="actionError" class="text-danger small mt-2 mb-0">{{ actionError }}</p>
      <p v-if="success" class="text-success small mt-2 mb-0">{{ success }}</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue';
import {
  fetchAdminPriceColors,
  fetchConcertSchemeLayout,
  fetchSchemePricingLayout,
  saveAdminPriceColors,
  saveSchemeSeatPricing,
  type ConcertSchemeLayout,
  type SchemePricingLayout
} from '../services/api';
import { normalizeUnnumberedRowSeatsMarkupWithCount } from '../utils/unnumberedRowSeats';
import { fitSvgViewBoxToContent } from '../utils/svgContentBounds';
import {
  buildPriceColorMap,
  readLocalPriceColors,
  writeLocalPriceColors,
  type PriceColorMap
} from '../utils/seatColors';

interface SeatPrice {
  key: string;
  tableNumber: number;
  chairNumber: number;
  zoneName: string;
  displayRow: number;
  price: string;
  status: string;
  categoryId: number | null;
  categoryColorHex: string | null;
  element: SVGElement | null;
}

interface RowGroup {
  key: string;
  displayRow: number;
  price: string;
  priceCents: number | null;
  colors: string[];
  seats: SeatPrice[];
}

interface ZoneGroup {
  name: string;
  colors: string[];
  count: number;
  price: string;
  priceCents: number | null;
  collapsed: boolean;
  rows: RowGroup[];
}

const props = defineProps<{
  concertId: number;
  sessionId?: number;
  categories: Array<{ id: number; name: string; priceCents: number; colorHex?: string | null }>;
}>();

const emit = defineEmits<{
  saved: [];
}>();

const layout = ref<ConcertSchemeLayout | null>(null);
const pricing = ref<SchemePricingLayout | null>(null);
const loading = ref(false);
const saving = ref(false);
const loadError = ref('');
const actionError = ref('');
const success = ref('');
const svgMarkup = ref('');
const mapHost = ref<HTMLElement | null>(null);
const seats = ref<SeatPrice[]>([]);
const zones = ref<ZoneGroup[]>([]);
const selectedKeys = ref(new Set<string>());
const selectionPrice = ref('');
const danceFloorCapacity = ref<number | null>(null);
const danceFloorPrice = ref('');
const priceColorOverrides = ref<PriceColorMap>({});
const marquee = ref<{ left: number; top: number; width: number; height: number } | null>(null);

const uniqueErrors = computed(() => {
  const grouped = new Map<string, number>();
  layout.value?.layout?.errors.forEach((issue) => grouped.set(issue.message, (grouped.get(issue.message) || 0) + 1));
  return [...grouped.entries()].map(([message, count]) => ({ message, count }));
});

let dragStart: { x: number; y: number; additive: boolean } | null = null;
let dragged = false;

const formatPrice = (cents: number) => `${(Number(cents || 0) / 100).toLocaleString('ru-RU')} ₽`;

const priceToCents = (value: string | number) => {
  if (value === '' || value === null || value === undefined) return null;
  const number = Number(value);
  if (!Number.isFinite(number) || number < 0) return null;
  return Math.round(number * 100);
};

const centsToInput = (cents: number | null | undefined) => (cents == null ? '' : String(cents / 100));

const parseNumber = (value: string | null) => {
  if (value == null || value.trim() === '') return undefined;
  const number = Number(value);
  return Number.isFinite(number) ? number : undefined;
};

const pricedSeats = () => {
  const items = seats.value.map((seat) => ({
    priceCents: priceToCents(seat.price) || 0,
    categoryId: seat.categoryId,
    categoryColorHex: seat.categoryColorHex
  }));
  const danceCents = priceToCents(danceFloorPrice.value);
  if (pricing.value?.hasDanceFloor && danceCents) {
    items.push({ priceCents: danceCents, categoryId: null, categoryColorHex: '#E46904' });
  }
  return items;
};

const priceColorMap = computed(() => buildPriceColorMap(pricedSeats(), priceColorOverrides.value));

const colorForPrice = (priceCents: number | null | undefined) =>
  (priceCents && priceColorMap.value[priceCents]) || '#adb5bd';

const colorsForSeats = (items: SeatPrice[]) => {
  const colors = [...new Set(items.map((seat) => colorForPrice(priceToCents(seat.price))).filter(Boolean))];
  return colors.length ? colors : ['#adb5bd'];
};

const pricePalette = computed(() => {
  const counts = new Map<number, number>();
  pricedSeats().forEach((seat) => {
    if (seat.priceCents > 0) counts.set(seat.priceCents, (counts.get(seat.priceCents) || 0) + 1);
  });
  return [...counts.entries()]
    .sort((a, b) => b[0] - a[0])
    .map(([priceCents, count]) => ({
      priceCents,
      count,
      color: colorForPrice(priceCents),
      label: formatPrice(priceCents)
    }));
});

let colorSaveTimer: number | null = null;
let colorSaveChain: Promise<void> = Promise.resolve();

const persistPriceColors = async () => {
  writeLocalPriceColors(props.concertId, priceColorOverrides.value);
  const payload = Object.entries(priceColorOverrides.value).map(([priceCents, colorHex]) => ({
    priceCents: Number(priceCents),
    colorHex
  }));
  colorSaveChain = colorSaveChain.then(async () => {
    try {
      await saveAdminPriceColors(props.concertId, payload);
    } catch {
      // Цвета уже стоят на схеме; повторное сохранение отправит актуальную палитру.
    }
  });
  await colorSaveChain;
};

const schedulePriceColorSave = () => {
  if (colorSaveTimer != null) window.clearTimeout(colorSaveTimer);
  colorSaveTimer = window.setTimeout(() => {
    colorSaveTimer = null;
    void persistPriceColors();
  }, 250);
};

const setPriceColor = (priceCents: number, color: string) => {
  if (!priceCents || !/^#[0-9A-Fa-f]{6}$/.test(color)) return;
  priceColorOverrides.value = { ...priceColorOverrides.value, [priceCents]: color.toUpperCase() };
  buildZones();
  paint();
  schedulePriceColorSave();
};

const onSeatPriceInput = () => {
  buildZones();
  paint();
};

const buildZones = () => {
  const previousCollapsed = new Map(zones.value.map((zone) => [zone.name, zone.collapsed]));
  const grouped = new Map<string, Map<number, SeatPrice[]>>();
  const order: string[] = [];
  seats.value.forEach((seat) => {
    if (!grouped.has(seat.zoneName)) {
      grouped.set(seat.zoneName, new Map());
      order.push(seat.zoneName);
    }
    const rows = grouped.get(seat.zoneName)!;
    const list = rows.get(seat.displayRow) || [];
    list.push(seat);
    rows.set(seat.displayRow, list);
  });
  zones.value = order.map((name) => {
    const commonPrice = (items: SeatPrice[]) => {
      const prices = new Set(items.map((seat) => seat.price));
      return prices.size === 1 ? [...prices][0] : '';
    };
    const rows = [...grouped.get(name)!.entries()]
      .sort((a, b) => a[0] - b[0])
      .map(([displayRow, rowSeats]) => {
        const sorted = rowSeats.sort((a, b) => a.chairNumber - b.chairNumber);
        const price = commonPrice(sorted);
        return {
          key: `${name}-${displayRow}`,
          displayRow,
          price,
          priceCents: priceToCents(price),
          colors: colorsForSeats(sorted),
          seats: sorted
        };
      });
    const zoneSeats = rows.flatMap((row) => row.seats);
    const price = commonPrice(zoneSeats);
    return {
      name,
      colors: colorsForSeats(zoneSeats),
      count: zoneSeats.length,
      price,
      priceCents: priceToCents(price),
      collapsed: previousCollapsed.get(name) ?? true,
      rows
    };
  });
};

const paint = () => {
  seats.value.forEach((seat) => {
    if (!seat.element) return;
    seat.element.style.setProperty('fill', colorForPrice(priceToCents(seat.price)), 'important');
    if (selectedKeys.value.has(seat.key)) {
      seat.element.style.setProperty('stroke', '#dbff06', 'important');
      seat.element.style.setProperty('stroke-width', '4', 'important');
    } else if (seat.status === 'SOLD' || seat.status === 'HELD') {
      seat.element.style.setProperty('stroke', '#6c757d', 'important');
      seat.element.style.setProperty('stroke-width', '3', 'important');
      seat.element.style.setProperty('opacity', '0.55');
    } else {
      seat.element.style.removeProperty('stroke');
      seat.element.style.removeProperty('stroke-width');
      seat.element.style.removeProperty('opacity');
    }
    seat.element.style.cursor = 'pointer';
    const title = seat.element.querySelector('title') || document.createElementNS('http://www.w3.org/2000/svg', 'title');
    const cents = priceToCents(seat.price);
    title.textContent = `${seat.zoneName}, ряд ${seat.displayRow}, место ${seat.chairNumber}`
      + (cents != null ? `, ${formatPrice(cents)}` : '')
      + (seat.status === 'SOLD' ? ', продано' : seat.status === 'HELD' ? ', забронировано' : '');
    if (!title.parentNode) seat.element.appendChild(title);
  });
};

const load = async () => {
  loading.value = true;
  loadError.value = '';
  try {
    const [layoutData, pricingData] = await Promise.all([
      fetchConcertSchemeLayout(props.concertId, props.sessionId),
      fetchSchemePricingLayout(props.concertId, props.sessionId)
    ]);
    layout.value = layoutData;
    pricing.value = pricingData;
    let svg = '';
    if (layoutData.salesSchemeUrl) {
      const response = await fetch(layoutData.salesSchemeUrl);
      if (response.ok) svg = await response.text();
    }
    const normalized = svg.includes('<svg')
      ? normalizeUnnumberedRowSeatsMarkupWithCount(svg)
      : { svg: '', seats: 0, rows: [] as number[] };
    svgMarkup.value = normalized.svg;
    danceFloorCapacity.value = pricingData.hasDanceFloor ? pricingData.danceFloorCapacity : null;
    danceFloorPrice.value = pricingData.hasDanceFloor ? centsToInput(pricingData.danceFloorPriceCents) : '';
    loading.value = false;
    await nextTick();

    const elements = new Map<string, SVGElement>();
    mapHost.value?.querySelectorAll<SVGElement>('[data-chair], [data-seat-id]').forEach((element) => {
      if (element.hasAttribute('data-row-marker')) return;
      let table = parseNumber(element.getAttribute('data-table'));
      let chair = parseNumber(element.getAttribute('data-chair'));
      const seatId = parseNumber(element.getAttribute('data-seat-id'));
      if ((table === undefined || chair === undefined) && seatId !== undefined && seatId >= 100) {
        table = Math.floor(seatId / 100);
        chair = seatId % 100;
      }
      if (table === undefined || chair === undefined || table < 1 || chair < 1) return;
      const key = `${table}-${chair}`;
      if (!elements.has(key)) elements.set(key, element);
    });

    seats.value = pricingData.seats.map((seat) => {
      const zoneName = seat.zoneName && seat.zoneName.trim()
        ? seat.zoneName.trim()
        : pricingData.hasZones
          ? 'Места'
          : seat.categoryName && seat.seatId
            ? seat.categoryName
            : 'Места';
      return {
        key: `${seat.tableNumber}-${seat.chairNumber}`,
        tableNumber: seat.tableNumber,
        chairNumber: seat.chairNumber,
        zoneName,
        displayRow: seat.displayRowNumber || seat.tableNumber,
        price: seat.seatId ? centsToInput(seat.priceCents) : '',
        status: seat.status || '',
        categoryId: seat.categoryId,
        categoryColorHex: props.categories.find((category) => category.id === seat.categoryId)?.colorHex || null,
        element: elements.get(`${seat.tableNumber}-${seat.chairNumber}`) || null
      };
    });
    const localColors = readLocalPriceColors(props.concertId);
    try {
      const remote = await fetchAdminPriceColors(props.concertId);
      const next: PriceColorMap = { ...localColors };
      remote.forEach((item) => {
        next[item.priceCents] = item.colorHex;
      });
      priceColorOverrides.value = next;
    } catch {
      priceColorOverrides.value = localColors;
    }
    selectedKeys.value = new Set();
    buildZones();
    paint();
    fitSchemeToContent();
  } catch (err: any) {
    loadError.value = err.response?.data?.message || 'Не удалось загрузить схему мероприятия';
    loading.value = false;
  }
};

const fitSchemeToContent = () => {
  const svg = mapHost.value?.querySelector('svg') as SVGSVGElement | null;
  if (!svg) return;
  fitSvgViewBoxToContent(svg);
  svg.removeAttribute('width');
  svg.removeAttribute('height');
};

const seatFromEvent = (event: PointerEvent) => {
  const target = document.elementFromPoint(event.clientX, event.clientY);
  const element = target?.closest?.('[data-seat-id], [data-chair]') as SVGElement | null;
  if (!element || element.hasAttribute('data-row-marker')) return null;
  const table = parseNumber(element.getAttribute('data-table'));
  const chair = parseNumber(element.getAttribute('data-chair'));
  if (table === undefined || chair === undefined) return null;
  return seats.value.find((seat) => seat.key === `${table}-${chair}`) || null;
};

const onPointerDown = (event: PointerEvent) => {
  if (event.button !== 0) return;
  try {
    mapHost.value?.setPointerCapture?.(event.pointerId);
  } catch {
    // Выделение работает и без захвата указателя.
  }
  dragStart = { x: event.clientX, y: event.clientY, additive: event.shiftKey || event.ctrlKey || event.metaKey };
  dragged = false;
};

const onPointerMove = (event: PointerEvent) => {
  if (!dragStart || !mapHost.value) return;
  const dx = event.clientX - dragStart.x;
  const dy = event.clientY - dragStart.y;
  if (!dragged && Math.hypot(dx, dy) < 6) return;
  dragged = true;
  const bounds = mapHost.value.getBoundingClientRect();
  marquee.value = {
    left: Math.min(dragStart.x, event.clientX) - bounds.left + mapHost.value.scrollLeft,
    top: Math.min(dragStart.y, event.clientY) - bounds.top + mapHost.value.scrollTop,
    width: Math.abs(dx),
    height: Math.abs(dy)
  };
};

const onPointerUp = (event: PointerEvent) => {
  if (!dragStart) return;
  const start = dragStart;
  dragStart = null;
  const next = start.additive ? new Set(selectedKeys.value) : new Set<string>();

  if (dragged && marquee.value) {
    const host = mapHost.value;
    const bounds = host?.getBoundingClientRect();
    if (bounds && host) {
      const left = bounds.left - host.scrollLeft + marquee.value.left;
      const top = bounds.top - host.scrollTop + marquee.value.top;
      const right = left + marquee.value.width;
      const bottom = top + marquee.value.height;
      seats.value.forEach((seat) => {
        if (!seat.element) return;
        const rect = seat.element.getBoundingClientRect();
        const cx = rect.left + rect.width / 2;
        const cy = rect.top + rect.height / 2;
        if (cx >= left && cx <= right && cy >= top && cy <= bottom) next.add(seat.key);
      });
    }
  } else {
    const seat = seatFromEvent(event);
    if (seat) {
      if (start.additive && next.has(seat.key)) next.delete(seat.key);
      else next.add(seat.key);
    }
  }
  marquee.value = null;
  dragged = false;
  selectedKeys.value = next;
  paint();
};

const setSelection = (keys: string[]) => {
  selectedKeys.value = new Set(keys);
  paint();
};

const clearSelection = () => setSelection([]);

const selectSeat = (key: string, keepOthers = false) => {
  if (keepOthers) {
    const next = new Set(selectedKeys.value);
    next.add(key);
    selectedKeys.value = next;
    paint();
    return;
  }
  setSelection([key]);
};

const selectZone = (name: string) => setSelection(seats.value.filter((seat) => seat.zoneName === name).map((seat) => seat.key));

const selectRow = (zoneName: string, displayRow: number) =>
  setSelection(seats.value.filter((seat) => seat.zoneName === zoneName && seat.displayRow === displayRow).map((seat) => seat.key));

const requirePrice = (value: string) => {
  const cents = priceToCents(value);
  if (cents == null) {
    actionError.value = 'Укажите цену от 0 ₽';
    return null;
  }
  actionError.value = '';
  return cents;
};

const applyPrice = (targets: SeatPrice[], value: string) => {
  if (requirePrice(value) == null) return;
  targets.forEach((seat) => {
    seat.price = String(Number(value));
  });
  buildZones();
  paint();
};

const applySelectionPrice = () => applyPrice(seats.value.filter((seat) => selectedKeys.value.has(seat.key)), selectionPrice.value);
const applyZonePrice = (zone: ZoneGroup) => applyPrice(zone.rows.flatMap((row) => row.seats), zone.price);
const applyRowPrice = (row: RowGroup) => applyPrice(row.seats, row.price);

const save = async () => {
  actionError.value = '';
  success.value = '';
  const withoutPrice = seats.value.filter((seat) => priceToCents(seat.price) == null);
  if (withoutPrice.length) {
    const first = withoutPrice[0];
    actionError.value = `Укажите цену каждому месту. Без цены: ${withoutPrice.length}. Например: ${first.zoneName}, ряд ${first.displayRow}, место ${first.chairNumber}.`;
    return;
  }
  if (pricing.value?.hasDanceFloor) {
    if (!danceFloorCapacity.value || danceFloorCapacity.value < 1) {
      actionError.value = 'Укажите количество мест танцпола';
      return;
    }
    if (priceToCents(danceFloorPrice.value) == null) {
      actionError.value = 'Укажите цену танцпола';
      return;
    }
  }
  saving.value = true;
  try {
    const result = await saveSchemeSeatPricing(props.concertId, {
      seats: seats.value.map((seat) => ({
        tableNumber: seat.tableNumber,
        chairNumber: seat.chairNumber,
        categoryId: 0,
        priceOverrideCents: priceToCents(seat.price)
      })),
      danceFloorCategoryId: null,
      danceFloorPriceOverrideCents: pricing.value?.hasDanceFloor ? priceToCents(danceFloorPrice.value) : null,
      danceFloorCapacity: pricing.value?.hasDanceFloor ? danceFloorCapacity.value : null,
      sessionId: props.sessionId
    });
    const parts = [`Создано мест: ${result.created}`, `обновлено: ${result.updated}`];
    if (result.skipped) parts.push(`проданные или забронированные места без изменений: ${result.skipped}`);
    success.value = parts.join(', ') + '.';
    await persistPriceColors();
    emit('saved');
    await load();
  } catch (err: any) {
    actionError.value = err.response?.data?.message || err.response?.data?.error || 'Не удалось сохранить цены';
  } finally {
    saving.value = false;
  }
};

watch(() => [props.concertId, props.sessionId], load, { immediate: true });
</script>

<style scoped>
.pricing-editor {
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  overflow: hidden;
}

.pricing-editor > .card-header {
  padding: 16px 20px;
  border-bottom: 1px solid #eceee7;
  background: #fff;
}

.pricing-editor .btn {
  border-radius: 10px;
}

.pricing-editor :deep(.form-control) {
  border-radius: 10px;
}

.pricing-editor :deep(.form-control:focus) {
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.scheme-price-map {
  position: relative;
  border: 1px solid #dee2e6;
  border-radius: 8px;
  background: #fff;
  overflow: auto;
  max-height: 720px;
  user-select: none;
  touch-action: none;
}

.scheme-price-map :deep(svg) {
  width: 100%;
  height: auto;
  display: block;
}

.legend-dot {
  width: 12px;
  height: 12px;
  border-radius: 50%;
  display: inline-block;
}

.price-palette__item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 8px;
  border: 1px solid #e5e6e0;
  border-radius: 999px;
  background: #fff;
  font-size: 0.82rem;
}

.price-palette__item input,
.price-color-input {
  width: 28px;
  height: 28px;
  padding: 0;
  border: 0;
  background: transparent;
  cursor: pointer;
}

.selection-box {
  position: absolute;
  border: 1px dashed #0b0b0b;
  background: rgba(219, 255, 6, 0.28);
  pointer-events: none;
}

.price-list {
  max-height: 760px;
  overflow: auto;
}

.pricing-editor {
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
  overflow: hidden;
}

.pricing-editor__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 14px 16px;
  border-bottom: 1px solid #eceee7;
}

.pricing-editor .card-body {
  padding: 16px;
}

.pricing-btn {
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

.pricing-btn:hover:not(:disabled) {
  border-color: #dbff06;
  background: #dbff06;
}

.pricing-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.pricing-btn--dark {
  border-color: #0b0b0b;
  background: #0b0b0b;
  color: #fff;
}

.pricing-btn--dark:hover:not(:disabled) {
  border-color: #dbff06;
  background: #dbff06;
  color: #000;
}

.pricing-alert {
  margin-bottom: 12px;
  padding: 10px 12px;
  border-radius: 14px;
}

.pricing-alert--error {
  background: #fff4f3;
  color: #9f231b;
}

.pricing-alert--warn {
  background: #fff8e6;
  color: #7a5410;
}

.pricing-btn--primary {
  width: 100%;
  min-height: 44px;
  margin-top: 8px;
  border-color: #0b0b0b;
  background: #0b0b0b;
  color: #fff;
}

.pricing-btn--primary:hover:not(:disabled) {
  border-color: #dbff06;
  background: #dbff06;
  color: #000;
}

.zone-header {
  background: #f6f7f1;
  border-radius: 6px 6px 0 0;
}

.dance-floor-box {
  background: #fafbf6;
}

.zone-block,
.seat-price {
  border-radius: 12px !important;
}

.seat-price-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(230px, 1fr));
  gap: 6px;
}

.seat-price {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 6px;
  border: 1px solid #e9ecef;
  border-radius: 6px;
  background: #fff;
}

.seat-price.selected {
  border-color: #0b0b0b;
  background: #f7fbd9;
}

.seat-price.locked {
  opacity: 0.7;
}

.seat-price-name {
  font-size: 0.82rem;
  cursor: pointer;
}
</style>
