<template>
  <section class="venues">
    <header class="venues__header">
      <div>
        <h1>Площадки</h1>
        <p>Адрес, карта и схемы зала хранятся один раз. В мероприятии площадку выбирают из этого списка.</p>
      </div>
      <div class="venues__actions">
        <button type="button" class="venues-btn venues-btn--ghost" :disabled="loading" @click="load">
          <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
          Обновить
        </button>
        <button v-if="canManage" type="button" class="venues-btn venues-btn--primary" @click="openCreate">
          <i class="bi bi-plus-lg"></i>
          Новая площадка
        </button>
      </div>
    </header>

    <p v-if="!live" class="venues-alert">
      Справочник площадок появится после перезапуска backend в IntelliJ. Пока список собран из мероприятий и схем.
    </p>
    <p v-if="error" class="venues-alert venues-alert--error">{{ error }}</p>

    <form v-if="canManage && showForm" class="venues-form" @submit.prevent="save">
      <h2>{{ editingId ? 'Изменить площадку' : 'Новая площадка' }}</h2>
      <div class="venues-form__grid">
        <label>Название *<input v-model="form.name" required maxlength="255" placeholder="Ресторан «Асаки»" /></label>
        <label>Город<input v-model="form.city" maxlength="255" placeholder="Москва" /></label>
        <label>Адрес<input v-model="form.address" maxlength="500" placeholder="Улица, дом" /></label>
        <label>Широта<input v-model="form.lat" type="number" step="any" placeholder="55.771" /></label>
        <label>Долгота<input v-model="form.lon" type="number" step="any" placeholder="37.660" /></label>
        <label class="venues-form__wide">Описание<textarea v-model="form.description" rows="3" maxlength="5000"></textarea></label>
      </div>
      <div class="venues-form__actions">
        <button class="venues-btn venues-btn--primary" :disabled="saving || !live">Сохранить</button>
        <button type="button" class="venues-btn venues-btn--ghost" @click="showForm = false">Отмена</button>
      </div>
      <p v-if="formError" class="venues-alert venues-alert--error">{{ formError }}</p>
    </form>

    <label class="venues-search">
      <i class="bi bi-search"></i>
      <input v-model="query" type="search" placeholder="Название, город или адрес" aria-label="Поиск площадок" />
    </label>

    <div v-if="loading && venues.length === 0" class="venues-empty">Загружаем площадки…</div>
    <div v-else-if="visible.length === 0" class="venues-empty">
      <span class="venues-empty__icon"><i class="bi bi-geo-alt"></i></span>
      <h2>{{ venues.length ? 'Площадки не найдены' : 'Площадок пока нет' }}</h2>
      <p v-if="venues.length">Измените поиск.</p>
      <p v-else>Нажмите «Новая площадка», укажите адрес и координаты. Затем выберите площадку в мероприятии и привяжите к ней схему зала.</p>
    </div>

    <div v-else class="venues-grid">
      <article v-for="item in visible" :key="item.id" class="venues-card">
        <div class="venues-card__head">
          <span class="venues-avatar"><i class="bi bi-geo-alt"></i></span>
          <div>
            <h2><RouterLink :to="`/admin/venues/${item.id}`">{{ item.name }}</RouterLink></h2>
            <p>{{ place(item) || 'Адрес не указан' }}</p>
          </div>
        </div>
        <dl class="venues-stats">
          <div><dt>Мероприятия</dt><dd>{{ item.eventsCount }}</dd></div>
          <div><dt>Схемы</dt><dd>{{ item.schemesCount }}</dd></div>
          <div><dt>Карта</dt><dd>{{ item.lat != null && item.lon != null ? 'Есть' : 'Нет' }}</dd></div>
        </dl>
        <div class="venues-card__actions">
          <RouterLink class="venues-btn venues-btn--ghost venues-btn--small" :to="`/admin/venues/${item.id}`">Открыть</RouterLink>
          <button v-if="canManage && live && item.id > 0" type="button" class="venues-btn venues-btn--ghost venues-btn--small" @click="openEdit(item)">Изменить</button>
          <button v-if="canManage && live && item.id > 0" type="button" class="venues-btn venues-btn--ghost venues-btn--small" @click="remove(item)">Удалить</button>
        </div>
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { RouterLink } from 'vue-router';
import { createVenue, deleteVenue, updateVenue } from '../services/api';
import { loadVenueCatalog } from '../services/venues';
import type { Venue } from '../types';
import { venueAddress } from '../utils/venue';
import { useAdminStore } from '../stores/adminStore';

const adminStore = useAdminStore();
const canManage = computed(() => adminStore.roles.includes('ROLE_ADMIN') || adminStore.roles.includes('ROLE_MANAGER'));
const venues = ref<Venue[]>([]);
const loading = ref(false);
const live = ref(true);
const error = ref('');
const query = ref('');
const showForm = ref(false);
const saving = ref(false);
const formError = ref('');
const editingId = ref<number | null>(null);
const form = reactive({ name: '', city: '', address: '', lat: '', lon: '', description: '' });

const place = (venue: Venue) => venueAddress(venue);
const visible = computed(() => {
  const needle = query.value.trim().toLocaleLowerCase('ru-RU');
  if (!needle) return venues.value;
  return venues.value.filter((item) =>
    [item.name, item.city || '', item.address || ''].some((value) => value.toLocaleLowerCase('ru-RU').includes(needle))
  );
});

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    const catalog = await loadVenueCatalog();
    venues.value = catalog.venues;
    live.value = catalog.live;
  } catch {
    error.value = 'Не удалось загрузить площадки';
  } finally {
    loading.value = false;
  }
};

const resetForm = () => {
  form.name = '';
  form.city = '';
  form.address = '';
  form.lat = '';
  form.lon = '';
  form.description = '';
  formError.value = '';
};

const openCreate = () => {
  editingId.value = null;
  resetForm();
  showForm.value = true;
};

const openEdit = (venue: Venue) => {
  editingId.value = venue.id;
  form.name = venue.name;
  form.city = venue.city || '';
  form.address = venue.address || '';
  form.lat = venue.lat == null ? '' : String(venue.lat);
  form.lon = venue.lon == null ? '' : String(venue.lon);
  form.description = venue.description || '';
  formError.value = '';
  showForm.value = true;
};

const numberOrNull = (value: string | number) => {
  const text = String(value ?? '').trim();
  if (!text) return null;
  const parsed = Number(text);
  return Number.isFinite(parsed) ? parsed : null;
};

const save = async () => {
  if (!live.value) {
    formError.value = 'Перезапустите backend в IntelliJ, чтобы сохранить площадку.';
    return;
  }
  saving.value = true;
  formError.value = '';
  const payload = {
    name: form.name.trim(),
    city: form.city.trim() || null,
    address: form.address.trim() || null,
    lat: numberOrNull(form.lat),
    lon: numberOrNull(form.lon),
    description: form.description.trim() || null
  };
  try {
    if (editingId.value) await updateVenue(editingId.value, payload);
    else await createVenue(payload);
    showForm.value = false;
    await load();
  } catch (err) {
    const data = (err as { response?: { data?: { message?: string } } })?.response?.data;
    formError.value = data?.message || 'Не удалось сохранить площадку';
  } finally {
    saving.value = false;
  }
};

const remove = async (venue: Venue) => {
  if (!confirm(`Удалить площадку «${venue.name}»? Мероприятия и схемы останутся без привязки.`)) return;
  try {
    await deleteVenue(venue.id);
    await load();
  } catch {
    error.value = 'Не удалось удалить площадку';
  }
};

onMounted(load);
</script>

<style scoped>
.venues {
  --lime: #dbff06;
  --ink: #0b0b0b;
  padding: 28px 32px 48px;
  color: #141414;
}
.venues__header { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: 16px; margin-bottom: 18px; }
.venues__header h1 { margin: 0 0 6px; font-size: 1.7rem; }
.venues__header p { max-width: 680px; margin: 0; color: #6d716a; }
.venues__actions, .venues-form__actions, .venues-card__actions { display: flex; flex-wrap: wrap; gap: 8px; }
.venues-btn { display: inline-flex; align-items: center; justify-content: center; gap: 7px; min-height: 42px; padding: 0 16px; border: 1px solid transparent; border-radius: 12px; font-size: 0.88rem; font-weight: 600; text-decoration: none; cursor: pointer; }
.venues-btn--small { min-height: 36px; padding: 0 12px; font-size: 0.84rem; }
.venues-btn--primary { background: var(--ink); color: #fff; }
.venues-btn--primary:hover:not(:disabled) { background: var(--lime); color: #000; }
.venues-btn--ghost { border-color: #dedfd9; background: #fff; color: #141414; }
.venues-btn--ghost:hover:not(:disabled) { border-color: var(--lime); background: var(--lime); }
.venues-btn:disabled { opacity: 0.45; cursor: not-allowed; }
.venues-form, .venues-card { border: 1px solid #e5e6e0; border-radius: 18px; background: #fff; }
.venues-form { margin-bottom: 18px; padding: 20px 22px; }
.venues-form h2 { margin: 0 0 14px; font-size: 1.1rem; }
.venues-form__grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; }
.venues-form label { display: flex; flex-direction: column; gap: 6px; font-size: 0.86rem; font-weight: 600; }
.venues-form input, .venues-form textarea { min-height: 42px; padding: 8px 12px; border: 1px solid #dedfd9; border-radius: 12px; font-weight: 400; }
.venues-form__wide { grid-column: 1 / -1; }
.venues-form__actions { margin-top: 14px; }
.venues-search { position: relative; display: block; max-width: 380px; margin: 0 0 16px; }
.venues-search i { position: absolute; left: 13px; top: 13px; color: #8a8e85; }
.venues-search input { width: 100%; min-height: 44px; padding: 0 12px 0 36px; border: 1px solid #dedfd9; border-radius: 12px; }
.venues-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.venues-card { padding: 16px; }
.venues-card__head { display: grid; grid-template-columns: auto 1fr; gap: 12px; align-items: center; }
.venues-card h2 { margin: 0; font-size: 1.05rem; }
.venues-card h2 a { color: inherit; text-decoration: none; }
.venues-card p { margin: 4px 0 0; color: #6d716a; }
.venues-avatar { width: 44px; height: 44px; display: inline-flex; align-items: center; justify-content: center; border-radius: 14px; background: var(--ink); color: var(--lime); }
.venues-stats { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; margin: 14px 0; }
.venues-stats div { padding: 8px 10px; border-radius: 12px; background: #f6f7f1; }
.venues-stats dt { color: #74786f; font-size: 0.72rem; font-weight: 600; }
.venues-stats dd { margin: 2px 0 0; font-weight: 700; }
.venues-alert { margin: 0 0 14px; padding: 12px 16px; border-radius: 14px; background: #f7fbd9; color: #2f3b08; }
.venues-alert--error { border: 1px solid #f1c4c0; background: #fff4f3; color: #9f231b; }
.venues-empty { display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 48px 20px; border: 1px dashed #d8dad2; border-radius: 18px; background: #fff; text-align: center; }
.venues-empty__icon { width: 56px; height: 56px; display: inline-flex; align-items: center; justify-content: center; border-radius: 16px; background: var(--ink); color: var(--lime); font-size: 1.4rem; }
.venues-empty h2 { margin: 6px 0 0; font-size: 1.15rem; }
.venues-empty p { max-width: 460px; margin: 0; color: #6d716a; }
.is-spinning { animation: venues-spin 0.8s linear infinite; }
@keyframes venues-spin { to { transform: rotate(360deg); } }
@media (max-width: 900px) {
  .venues-form__grid, .venues-grid { grid-template-columns: 1fr; }
}
@media (max-width: 767px) {
  .venues { padding: 18px 14px 36px; }
  .venues__header { flex-direction: column; align-items: flex-start; }
}
</style>
