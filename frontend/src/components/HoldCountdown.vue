<template>
  <span v-if="holdStore.active" class="hold-countdown" :class="{ urgent: holdStore.remainingSeconds <= 60 }" :title="'Места удерживаются за вами'">
    <i class="bi bi-clock"></i>
    <span>{{ holdStore.countdown }}</span>
  </span>
</template>

<script setup lang="ts">
import { useSelectionHoldStore } from '../stores/selectionHoldStore';

const holdStore = useSelectionHoldStore();
</script>

<style scoped>
.hold-countdown {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 999px;
  background: #dbff06;
  color: #0b0b0b;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  line-height: 1.3;
  white-space: nowrap;
}

.hold-countdown.urgent {
  background: #1a1a1a;
  color: #dbff06;
}
</style>
