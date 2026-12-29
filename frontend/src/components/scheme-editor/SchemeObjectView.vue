<template>
  <g
    :data-object-id="object.id"
    :transform="rotationTransform"
    class="scheme-object"
    :class="{ selected: selected }"
  >
    <template v-if="object.type === 'zone'">
      <rect
        :x="object.x"
        :y="object.y"
        :width="object.width"
        :height="object.height"
        :rx="object.radius || 0"
        :fill="object.fill"
        :stroke="object.stroke"
        :stroke-width="object.stroke === 'none' ? 0 : object.strokeWidth"
        :opacity="object.opacity"
      />
      <text
        :x="object.x + object.width / 2"
        :y="object.y + 36"
        :font-size="object.fontSize || 40"
        font-family="Arial, sans-serif"
        font-weight="bold"
        text-anchor="middle"
        dominant-baseline="central"
        :fill="object.stroke === 'none' ? '#333333' : object.stroke"
        pointer-events="none"
      >{{ object.zoneName }}</text>
    </template>

    <rect
      v-else-if="object.type === 'rect'"
      :x="object.x"
      :y="object.y"
      :width="object.width"
      :height="object.height"
      :rx="object.radius || 0"
      :fill="object.fill"
      :stroke="object.stroke"
      :stroke-width="object.stroke === 'none' ? 0 : object.strokeWidth"
      :opacity="object.opacity"
    />

    <ellipse
      v-else-if="object.type === 'ellipse'"
      :cx="object.x + object.width / 2"
      :cy="object.y + object.height / 2"
      :rx="object.width / 2"
      :ry="object.height / 2"
      :fill="object.fill"
      :stroke="object.stroke"
      :stroke-width="object.stroke === 'none' ? 0 : object.strokeWidth"
      :opacity="object.opacity"
    />

    <line
      v-else-if="object.type === 'line'"
      :x1="object.x"
      :y1="object.y"
      :x2="object.x2 ?? object.x"
      :y2="object.y2 ?? object.y"
      :stroke="object.stroke === 'none' ? '#333333' : object.stroke"
      :stroke-width="Math.max(0.5, object.strokeWidth)"
      stroke-linecap="round"
    />
    <line
      v-if="object.type === 'line'"
      :x1="object.x"
      :y1="object.y"
      :x2="object.x2 ?? object.x"
      :y2="object.y2 ?? object.y"
      stroke="transparent"
      :stroke-width="Math.max(24, object.strokeWidth * 3)"
    />

    <text
      v-else-if="object.type === 'text'"
      :x="object.x + object.width / 2"
      :y="object.y + object.height / 2"
      :font-size="object.fontSize || 48"
      font-family="Arial, sans-serif"
      text-anchor="middle"
      dominant-baseline="central"
      :fill="object.fill"
      :opacity="object.opacity"
    >{{ object.text }}</text>
    <rect
      v-if="object.type === 'text'"
      :x="object.x"
      :y="object.y"
      :width="object.width"
      :height="object.height"
      fill="transparent"
    />

    <template v-else-if="object.type === 'table'">
      <rect
        v-if="object.shape === 'rect'"
        :x="object.x"
        :y="object.y"
        :width="object.width"
        :height="object.height"
        :rx="object.radius ?? 12"
        :fill="object.fill"
        :stroke="object.stroke"
        :stroke-width="object.stroke === 'none' ? 0 : object.strokeWidth"
        :opacity="object.opacity"
      />
      <ellipse
        v-else
        :cx="centerX"
        :cy="centerY"
        :rx="object.width / 2"
        :ry="object.height / 2"
        :fill="object.fill"
        :stroke="object.stroke"
        :stroke-width="object.stroke === 'none' ? 0 : object.strokeWidth"
        :opacity="object.opacity"
      />
      <text
        v-if="object.showNumber !== false"
        :x="centerX"
        :y="centerY"
        :font-size="Math.max(10, Math.min(object.width, object.height) * 0.45)"
        font-family="Arial, sans-serif"
        font-weight="bold"
        text-anchor="middle"
        dominant-baseline="central"
        fill="#ffffff"
        pointer-events="none"
      >{{ object.tableNumber }}</text>
      <circle
        v-for="(chair, index) in object.chairs || []"
        :key="chair.number + '-' + index"
        :cx="centerX + chair.dx"
        :cy="centerY + chair.dy"
        :r="object.chairRadius || 19"
        :fill="object.chairFill || '#505050'"
        :data-chair-index="index"
        class="scheme-chair"
        :class="{ 'chair-selected': selectedChair === index }"
      />
      <circle
        v-if="selectedChairPosition"
        :cx="centerX + selectedChairPosition.dx"
        :cy="centerY + selectedChairPosition.dy"
        :r="(object.chairRadius || 19) + 6 / scale"
        fill="none"
        stroke="#0d6efd"
        :stroke-width="3 / scale"
        pointer-events="none"
      />
    </template>

    <template v-else-if="object.type === 'seat'">
      <rect
        v-if="object.shape === 'rect'"
        :x="object.x"
        :y="object.y"
        :width="object.width"
        :height="object.height"
        rx="6"
        :fill="object.fill"
      />
      <ellipse
        v-else
        :cx="object.x + object.width / 2"
        :cy="object.y + object.height / 2"
        :rx="object.width / 2"
        :ry="object.height / 2"
        :fill="object.fill"
      />
      <text
        v-if="object.showNumber"
        :x="object.x + object.width / 2"
        :y="object.y + object.height / 2"
        :font-size="Math.min(object.width, object.height) * 0.5"
        font-family="Arial, sans-serif"
        text-anchor="middle"
        dominant-baseline="central"
        fill="#ffffff"
        pointer-events="none"
      >{{ object.seatNumber }}</text>
    </template>

    <template v-else-if="object.type === 'dancefloor'">
      <rect
        v-if="object.shape === 'rect'"
        :x="object.x"
        :y="object.y"
        :width="object.width"
        :height="object.height"
        :rx="object.radius || 0"
        fill="#E46904"
      />
      <ellipse
        v-else
        :cx="object.x + object.width / 2"
        :cy="object.y + object.height / 2"
        :rx="object.width / 2"
        :ry="object.height / 2"
        fill="#E46904"
      />
      <text
        v-if="object.label"
        :x="object.x + object.width / 2"
        :y="object.y + object.height / 2"
        :font-size="Math.max(12, Math.min(object.width, object.height) / 5)"
        font-family="Arial, sans-serif"
        text-anchor="middle"
        dominant-baseline="central"
        fill="#ffffff"
        pointer-events="none"
      >{{ object.label }}</text>
    </template>
  </g>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { SchemeObject } from '../../utils/schemeEditor';

const props = withDefaults(defineProps<{
  object: SchemeObject;
  selected?: boolean;
  selectedChair?: number | null;
  scale?: number;
}>(), {
  selected: false,
  selectedChair: null,
  scale: 1
});

const centerX = computed(() => props.object.x + props.object.width / 2);
const centerY = computed(() => props.object.y + props.object.height / 2);

const selectedChairPosition = computed(() => {
  if (props.selectedChair === null || props.selectedChair === undefined) return null;
  return props.object.chairs?.[props.selectedChair] ?? null;
});

const rotationTransform = computed(() => {
  if (!props.object.rotation || props.object.type === 'line') return undefined;
  return `rotate(${props.object.rotation} ${centerX.value} ${centerY.value})`;
});
</script>

<style scoped>
.scheme-object {
  cursor: move;
}
</style>
