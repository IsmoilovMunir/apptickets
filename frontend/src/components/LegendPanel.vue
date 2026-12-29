<template>
  <div class="legend-card" :class="{ 'legend-card--plain': plain }">
    <div v-if="!plain" class="legend-card__title">Категории</div>
    <div class="legend-card__items">
      <div v-for="item in priceLegend" :key="item.key" class="legend-card__item">
        <span class="legend-dot" :style="{ background: item.color }"></span>
        <span class="legend-card__full">{{ item.label }}</span>
        <span class="legend-card__price">{{ item.priceLabel }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { useSeatStore } from '../stores/seatStore';
import { getPriceLegendFallback, resolveAvailableSeatColor } from '../utils/seatColors';

defineProps<{
  plain?: boolean;
}>();

const seatStore = useSeatStore();

const formatPrice = (cents: number) =>
  new Intl.NumberFormat('ru-RU', {
    style: 'currency',
    currency: 'RUB',
    maximumFractionDigits: 0
  }).format(cents / 100);

const priceLegend = computed(() => {
  if (!seatStore.seats.length) {
    return getPriceLegendFallback().map((item) => ({
      key: item.label,
      label: item.label,
      priceLabel: item.label,
      color: item.color
    }));
  }
  const map = new Map<number, { key: string; label: string; priceLabel: string; color: string }>();
  seatStore.seats.forEach((seat) => {
    if (!seat.priceCents || map.has(seat.priceCents)) {
      return;
    }
    const priceLabel = formatPrice(seat.priceCents);
    map.set(seat.priceCents, {
      key: String(seat.priceCents),
      label: seat.categoryName ? `${seat.categoryName} · ${priceLabel}` : priceLabel,
      priceLabel,
      color: resolveAvailableSeatColor(seat.priceCents, seat.categoryColorHex, seatStore.priceColorMap)
    });
  });
  return Array.from(map.entries())
    .sort((a, b) => b[0] - a[0])
    .map(([, item]) => item);
});
</script>

<style scoped>
.legend-card {
  border: 1px solid rgba(0, 0, 0, 0.08);
  border-radius: 16px;
  padding: 12px;
  background: #fff;
}

.legend-card__title {
  margin-bottom: 8px;
  font-size: 0.75rem;
  font-weight: 600;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  color: #6c757d;
}

.legend-card__items {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 16px;
}

.legend-card__item {
  display: flex;
  align-items: center;
  gap: 8px;
}

.legend-card__price {
  display: none;
}

.legend-card--plain {
  border: 0;
  padding: 0;
  background: transparent;
}

@media (max-width: 767px) {
  .legend-card {
    border: 0;
    padding: 0;
    background: transparent;
  }

  .legend-card__title,
  .legend-card__full {
    display: none;
  }

  .legend-card__items {
    flex-wrap: wrap;
    gap: 8px;
  }

  .legend-card__item {
    flex: 0 0 auto;
    padding: 6px 10px;
    border-radius: 999px;
    background: #fff;
    box-shadow: 0 1px 4px rgba(0, 0, 0, 0.08);
  }

  .legend-card__price {
    display: inline;
    font-size: 0.8rem;
    font-weight: 600;
    white-space: nowrap;
  }
}
</style>
