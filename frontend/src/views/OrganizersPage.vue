<template>
  <section class="py-4">
    <div class="container-fluid">
      <div class="d-flex justify-content-between align-items-start mb-4">
        <div>
          <h2 class="h4 mb-1">Организаторы</h2>
          <p class="text-body-secondary small mb-0">
            Регистрация организаторов и их продажи. Мероприятия создаёт сам организатор после входа.
          </p>
        </div>
        <button class="btn btn-outline-primary" :disabled="loading" @click="load">Обновить</button>
      </div>

      <div class="row g-4">
        <div class="col-lg-4">
          <div class="card border-0 shadow-sm">
            <div class="card-body">
              <h3 class="h6 mb-3">Новый организатор</h3>
              <form class="row g-3" @submit.prevent="submit">
                <div class="col-12">
                  <label class="form-label">Название</label>
                  <input v-model="form.name" class="form-control" required maxlength="255" placeholder="Ресторан «Асаки»" />
                </div>
                <div class="col-12">
                  <label class="form-label">Логин</label>
                  <input v-model="form.username" class="form-control" required minlength="3" maxlength="64" pattern="[A-Za-z0-9._-]+" />
                </div>
                <div class="col-12">
                  <label class="form-label">Пароль</label>
                  <input v-model="form.password" type="text" class="form-control" required minlength="8" maxlength="72" autocomplete="new-password" />
                  <div class="form-text">Передайте логин и пароль организатору. Он входит на эту же страницу /admin.</div>
                </div>
                <div class="col-12">
                  <label class="form-label">Контакт</label>
                  <input v-model="form.contactName" class="form-control" maxlength="255" />
                </div>
                <div class="col-md-6">
                  <label class="form-label">Телефон</label>
                  <input v-model="form.phone" class="form-control" maxlength="64" />
                </div>
                <div class="col-md-6">
                  <label class="form-label">Email</label>
                  <input v-model="form.email" type="email" class="form-control" maxlength="255" />
                </div>
                <div class="col-12">
                  <button class="btn btn-primary" :disabled="saving">
                    <span v-if="saving" class="spinner-border spinner-border-sm me-2"></span>
                    Зарегистрировать
                  </button>
                </div>
              </form>
              <p v-if="formError" class="text-danger mt-3 mb-0">{{ formError }}</p>
              <p v-if="formSuccess" class="text-success mt-3 mb-0">{{ formSuccess }}</p>
            </div>
          </div>
        </div>

        <div class="col-lg-8">
          <div v-if="error" class="alert alert-danger">{{ error }}</div>
          <div v-else-if="loading" class="text-body-secondary">Загрузка…</div>
          <div v-else-if="organizers.length === 0" class="alert alert-light border">Организаторов пока нет.</div>
          <div v-else class="d-flex flex-column gap-3">
            <article v-for="item in organizers" :key="item.id" class="card border-0 shadow-sm">
              <div class="card-body">
                <div class="d-flex justify-content-between align-items-start gap-3">
                  <div>
                    <h3 class="h5 mb-1">{{ item.name }}</h3>
                    <div class="text-body-secondary small">
                      Логин: {{ item.username || '—' }}
                      <span v-if="item.phone"> · {{ item.phone }}</span>
                      <span v-if="item.email"> · {{ item.email }}</span>
                    </div>
                  </div>
                  <div class="d-flex gap-2">
                    <button class="btn btn-sm btn-outline-primary" @click="startEdit(item)">
                      {{ editingId === item.id ? 'Закрыть' : 'Изменить' }}
                    </button>
                    <button class="btn btn-sm btn-outline-secondary" @click="toggle(item.id)">
                      {{ openId === item.id ? 'Скрыть' : 'Мероприятия' }}
                    </button>
                  </div>
                </div>
                <form v-if="editingId === item.id" class="row g-3 mt-2" @submit.prevent="saveEdit">
                  <div class="col-md-6">
                    <label class="form-label">Название</label>
                    <input v-model="editForm.name" class="form-control" required maxlength="255" />
                  </div>
                  <div class="col-md-6">
                    <label class="form-label">Логин</label>
                    <input v-model="editForm.username" class="form-control" required minlength="3" maxlength="64" pattern="[A-Za-z0-9._-]+" />
                  </div>
                  <div class="col-md-6">
                    <label class="form-label">Новый пароль</label>
                    <input v-model="editForm.password" type="text" class="form-control" maxlength="72" autocomplete="new-password" placeholder="Пусто — не менять" />
                  </div>
                  <div class="col-md-6">
                    <label class="form-label">Контакт</label>
                    <input v-model="editForm.contactName" class="form-control" maxlength="255" />
                  </div>
                  <div class="col-md-6">
                    <label class="form-label">Телефон</label>
                    <input v-model="editForm.phone" class="form-control" maxlength="64" />
                  </div>
                  <div class="col-md-6">
                    <label class="form-label">Email</label>
                    <input v-model="editForm.email" type="email" class="form-control" maxlength="255" />
                  </div>
                  <div class="col-12">
                    <div class="form-check">
                      <input id="organizer-enabled" v-model="editForm.enabled" class="form-check-input" type="checkbox" />
                      <label class="form-check-label" for="organizer-enabled">Вход разрешён</label>
                    </div>
                  </div>
                  <div class="col-12 d-flex gap-2">
                    <button class="btn btn-primary" :disabled="editSaving">
                      <span v-if="editSaving" class="spinner-border spinner-border-sm me-2"></span>
                      Сохранить
                    </button>
                    <button type="button" class="btn btn-outline-secondary" @click="editingId = null">Отмена</button>
                  </div>
                  <div v-if="editError" class="col-12 text-danger">{{ editError }}</div>
                  <div v-if="editSuccess" class="col-12 text-success">{{ editSuccess }}</div>
                </form>
                <div class="row g-2 mt-3">
                  <div class="col-4">
                    <div class="stat">
                      <div class="stat-value">{{ item.eventsCount }}</div>
                      <div class="stat-label">мероприятий</div>
                    </div>
                  </div>
                  <div class="col-4">
                    <div class="stat">
                      <div class="stat-value">{{ item.ticketsSold }}</div>
                      <div class="stat-label">билетов продано</div>
                    </div>
                  </div>
                  <div class="col-4">
                    <div class="stat">
                      <div class="stat-value">{{ money(item.revenueCents) }}</div>
                      <div class="stat-label">выручка</div>
                    </div>
                  </div>
                </div>
                <div v-if="openId === item.id" class="mt-3">
                  <div v-if="detailLoading" class="text-body-secondary small">Загрузка мероприятий…</div>
                  <div v-else-if="detailError" class="text-danger small">{{ detailError }}</div>
                  <div v-else-if="!detail || detail.events.length === 0" class="text-body-secondary small">Мероприятий ещё нет.</div>
                  <div v-else class="table-responsive">
                    <table class="table table-sm align-middle mb-0">
                      <thead>
                        <tr>
                          <th>Мероприятие</th>
                          <th>Дата</th>
                          <th>Билеты</th>
                          <th>Выручка</th>
                        </tr>
                      </thead>
                      <tbody>
                        <tr v-for="event in detail.events" :key="event.id">
                          <td>
                            <div class="fw-semibold">{{ event.title }}</div>
                            <div class="text-body-secondary small">{{ event.venue || 'Площадка не указана' }}</div>
                          </td>
                          <td>{{ formatDate(event.concertDate) }}</td>
                          <td>{{ event.ticketsSold }}</td>
                          <td>{{ money(event.revenueCents) }}</td>
                        </tr>
                      </tbody>
                    </table>
                  </div>
                </div>
              </div>
            </article>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { createOrganizer, fetchOrganizer, fetchOrganizers, updateOrganizer } from '../services/api';
import type { OrganizerSummary } from '../types';

const organizers = ref<OrganizerSummary[]>([]);
const loading = ref(false);
const saving = ref(false);
const error = ref('');
const formError = ref('');
const formSuccess = ref('');
const openId = ref<number | null>(null);
const detail = ref<OrganizerSummary | null>(null);
const detailLoading = ref(false);
const detailError = ref('');

const form = reactive({
  name: '',
  username: '',
  password: '',
  contactName: '',
  phone: '',
  email: ''
});

const editingId = ref<number | null>(null);
const editSaving = ref(false);
const editError = ref('');
const editSuccess = ref('');
const editForm = reactive({
  name: '',
  username: '',
  password: '',
  contactName: '',
  phone: '',
  email: '',
  enabled: true
});

const money = (cents: number) =>
  new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB', maximumFractionDigits: 0 }).format((cents || 0) / 100);

const formatDate = (value?: string | null) => {
  if (!value) return '—';
  return new Intl.DateTimeFormat('ru-RU', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value));
};

const messageOf = (err: unknown) => {
  const data = (err as { response?: { data?: { message?: string } } })?.response?.data;
  return data?.message || 'Не удалось выполнить запрос';
};

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    organizers.value = await fetchOrganizers();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
};

const submit = async () => {
  saving.value = true;
  formError.value = '';
  formSuccess.value = '';
  try {
    const created = await createOrganizer({ ...form });
    formSuccess.value = `Организатор «${created.name}» создан. Логин: ${form.username}`;
    form.name = '';
    form.username = '';
    form.password = '';
    form.contactName = '';
    form.phone = '';
    form.email = '';
    await load();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    saving.value = false;
  }
};

const startEdit = (item: OrganizerSummary) => {
  editError.value = '';
  editSuccess.value = '';
  if (editingId.value === item.id) {
    editingId.value = null;
    return;
  }
  editingId.value = item.id;
  editForm.name = item.name;
  editForm.username = item.username || '';
  editForm.password = '';
  editForm.contactName = item.contactName || '';
  editForm.phone = item.phone || '';
  editForm.email = item.email || '';
  editForm.enabled = item.enabled;
};

const saveEdit = async () => {
  if (editingId.value == null) return;
  editSaving.value = true;
  editError.value = '';
  editSuccess.value = '';
  try {
    const saved = await updateOrganizer(editingId.value, {
      name: editForm.name.trim(),
      username: editForm.username.trim(),
      password: editForm.password.trim() || undefined,
      contactName: editForm.contactName.trim(),
      phone: editForm.phone.trim(),
      email: editForm.email.trim(),
      enabled: editForm.enabled
    });
    editForm.password = '';
    editSuccess.value = `Данные «${saved.name}» сохранены. Логин: ${saved.username || editForm.username}`;
    if (openId.value === saved.id) {
      detail.value = saved;
    }
    await load();
  } catch (err) {
    editError.value = messageOf(err);
  } finally {
    editSaving.value = false;
  }
};

const toggle = async (id: number) => {
  if (openId.value === id) {
    openId.value = null;
    detail.value = null;
    return;
  }
  openId.value = id;
  detail.value = null;
  detailError.value = '';
  detailLoading.value = true;
  try {
    detail.value = await fetchOrganizer(id);
  } catch (err) {
    detailError.value = messageOf(err);
  } finally {
    detailLoading.value = false;
  }
};

onMounted(load);
</script>

<style scoped>
.stat {
  background: #f8f9fa;
  border-radius: 12px;
  padding: 10px 12px;
}
.stat-value {
  font-weight: 700;
  font-size: 1.05rem;
}
.stat-label {
  color: #6c757d;
  font-size: 0.75rem;
}
</style>
