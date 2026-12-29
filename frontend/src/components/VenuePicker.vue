<template>
  <div class="venue-picker">
    <label class="venue-picker__field">
      <span>{{ label }}</span>
      <select :value="selected" @change="onSelect">
        <option value="">Указать вручную</option>
        <option v-for="item in venues" :key="item.id" :value="String(item.id)">
          {{ item.name }}{{ place(item) ? ` · ${place(item)}` : '' }}
        </option>
      </select>
    </label>
    <p v-if="!live" class="venue-picker__hint">
      Список собран из мероприятий и схем. Чтобы сохранять площадки в справочнике, перезапустите backend в IntelliJ.
    </p>
    <p v-else-if="canManage" class="venue-picker__hint">
      Адрес и карта берутся из площадки.
      <RouterLink to="/admin/venues">Открыть площадки</RouterLink>
    </p>
    <p v-else class="venue-picker__hint">Выберите площадку из списка или укажите адрес вручную.</p>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { RouterLink } from 'vue-router';
import { loadVenueCatalog } from '../services/venues';
import type { Venue } from '../types';
import { venueAddress } from '../utils/venue';
import { useAdminStore } from '../stores/adminStore';

const props = withDefaults(defineProps<{
  modelValue?: number | null;
  matchName?: string | null;
  label?: string;
}>(), {
  modelValue: null,
  matchName: '',
  label: 'Площадка'
});

const emit = defineEmits<{
  'update:modelValue': [value: number | null];
  apply: [venue: Venue | null];
}>();

const adminStore = useAdminStore();
const canManage = computed(() => adminStore.roles.includes('ROLE_ADMIN') || adminStore.roles.includes('ROLE_MANAGER'));
const venues = ref<Venue[]>([]);
const live = ref(true);

const selected = computed(() => {
  if (props.modelValue) return String(props.modelValue);
  const name = (props.matchName || '').trim().toLocaleLowerCase('ru-RU');
  const matched = name ? venues.value.find((item) => item.name.trim().toLocaleLowerCase('ru-RU') === name) : null;
  return matched ? String(matched.id) : '';
});
const place = (venue: Venue) => venueAddress(venue);

const onSelect = (event: Event) => {
  const value = (event.target as HTMLSelectElement).value;
  if (!value) {
    emit('update:modelValue', null);
    emit('apply', null);
    return;
  }
  const id = Number(value);
  const venue = venues.value.find((item) => item.id === id) || null;
  emit('update:modelValue', venue && venue.id > 0 ? venue.id : null);
  emit('apply', venue);
};

onMounted(async () => {
  try {
    const catalog = await loadVenueCatalog();
    venues.value = catalog.venues;
    live.value = catalog.live;
  } catch {
    venues.value = [];
    live.value = false;
  }
});
</script>

<style scoped>
.venue-picker {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.venue-picker__field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 0;
}

.venue-picker__field span {
  font-size: 0.88rem;
  font-weight: 600;
}

.venue-picker select {
  width: 100%;
  min-height: 44px;
  padding: 9px 12px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  background: #fff;
}

.venue-picker__hint {
  margin: 0;
  color: #6d716a;
  font-size: 0.82rem;
}

.venue-picker__hint a {
  color: #141414;
  font-weight: 600;
}
</style>
