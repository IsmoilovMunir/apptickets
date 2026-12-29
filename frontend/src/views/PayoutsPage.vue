<template>
  <section class="payouts">
    <header class="payouts__header">
      <div>
        <h1>Выплаты</h1>
        <p>Продажи, возвраты, комиссия платформы и сумма к выплате организатору за период.</p>
      </div>
      <button type="button" class="payouts-btn payouts-btn--ghost" :disabled="loading" @click="load">
        <i class="bi bi-arrow-clockwise" :class="{ 'is-spinning': loading }"></i>
        Обновить
      </button>
    </header>

    <div class="payouts-filters">
      <div class="payouts-presets" role="tablist" aria-label="Период">
        <button
          v-for="preset in presets"
          :key="preset.id"
          type="button"
          class="payouts-presets__item"
          :class="{ 'is-active': period === preset.id }"
          @click="setPeriod(preset.id)"
        >
          {{ preset.label }}
        </button>
      </div>
      <label>
        С
        <input v-model="from" type="date" @change="period = 'custom'; load()" />
      </label>
      <label>
        По
        <input v-model="to" type="date" @change="period = 'custom'; load()" />
      </label>
    </div>

    <p v-if="report && !report.live" class="payouts-alert">
      Запись выплат и комиссия появятся после перезапуска backend в IntelliJ. Сейчас отчёт собран из проданных и возвращённых билетов, комиссия пока равна нулю.
    </p>
    <p v-if="error" class="payouts-alert payouts-alert--error">{{ error }}</p>
    <div v-else-if="loading && !report" class="payouts-empty">Собираем выплаты…</div>

    <template v-else-if="report">
      <div class="payouts-metrics">
        <article>
          <span>Продажи</span>
          <strong>{{ money(report.grossCents) }}</strong>
        </article>
        <article>
          <span>Возвраты</span>
          <strong>{{ money(report.refundCents) }}</strong>
        </article>
        <article>
          <span>Комиссия</span>
          <strong>{{ money(report.feeCents) }}</strong>
        </article>
        <article class="payouts-metrics__accent">
          <span>К выплате</span>
          <strong>{{ money(report.dueCents) }}</strong>
        </article>
      </div>

      <section class="payouts-card">
        <h2>Организаторы</h2>
        <div v-if="report.organizers.length === 0" class="payouts-empty">За период нет продаж.</div>
        <div v-else class="payouts-table">
          <article v-for="row in report.organizers" :key="row.organizerId" class="payouts-row">
            <div>
              <strong>{{ row.organizerName }}</strong>
              <span>{{ row.sold }} продано · возвратов {{ row.refunds }}</span>
            </div>
            <div>
              <span>Продажи</span>
              <strong>{{ money(row.grossCents) }}</strong>
            </div>
            <div>
              <span>Комиссия {{ row.feePercent }}%</span>
              <strong>{{ money(row.feeCents) }}</strong>
            </div>
            <div>
              <span>Остаток</span>
              <strong>{{ money(row.balanceCents) }}</strong>
            </div>
            <div v-if="canManage" class="payouts-row__actions">
              <label>
                Комиссия, %
                <input v-model.number="fees[row.organizerId]" type="number" min="0" max="100" step="0.1" :disabled="!report.live" />
              </label>
              <button type="button" class="payouts-btn payouts-btn--ghost payouts-btn--small" :disabled="!report.live || saving" @click="saveFee(row.organizerId)">
                Сохранить
              </button>
              <button type="button" class="payouts-btn payouts-btn--primary payouts-btn--small" :disabled="!report.live || saving || row.balanceCents <= 0" @click="record(row)">
                Записать выплату
              </button>
            </div>
          </article>
        </div>
      </section>

      <section class="payouts-card">
        <h2>Записанные выплаты</h2>
        <div v-if="report.payouts.length === 0" class="payouts-empty">Выплат за этот период пока нет.</div>
        <article v-for="item in report.payouts" :key="item.id" class="payouts-record">
          <div>
            <strong>{{ item.organizerName }}</strong>
            <span>{{ item.periodFrom }} — {{ item.periodTo }}</span>
          </div>
          <strong>{{ money(item.amountCents) }}</strong>
          <span class="payouts-status" :class="item.status === 'PAID' ? 'is-paid' : ''">{{ item.status === 'PAID' ? 'Выплачено' : 'Черновик' }}</span>
          <button
            v-if="canManage && item.status !== 'PAID'"
            type="button"
            class="payouts-btn payouts-btn--primary payouts-btn--small"
            :disabled="!report.live || saving"
            @click="pay(item.id)"
          >
            Отметить выплаченной
          </button>
        </article>
      </section>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { createPayout, markPayoutPaid, updateOrganizerFee } from '../services/api';
import { loadPayoutReport } from '../services/payouts';
import type { PayoutOrganizerRow, PayoutReport } from '../types';
import { useAdminStore } from '../stores/adminStore';
import { money } from '../utils/payment';

const adminStore = useAdminStore();
const canManage = computed(() => adminStore.roles.includes('ROLE_ADMIN') || adminStore.roles.includes('ROLE_MANAGER'));

const moscowToday = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Moscow' }).format(new Date());
const shiftDay = (days: number) => {
  const date = new Date(`${moscowToday()}T12:00:00+03:00`);
  date.setDate(date.getDate() + days);
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Moscow' }).format(date);
};

const presets = [
  { id: 'today', label: 'Сегодня' },
  { id: 'week', label: '7 дней' },
  { id: 'month', label: '30 дней' },
  { id: 'all', label: 'Весь период' }
] as const;
type PeriodId = (typeof presets)[number]['id'] | 'custom';

const period = ref<PeriodId>('month');
const from = ref(shiftDay(-29));
const to = ref(moscowToday());
const loading = ref(false);
const saving = ref(false);
const error = ref('');
const report = ref<PayoutReport | null>(null);
const fees = reactive<Record<number, number>>({});

const setPeriod = (id: PeriodId) => {
  period.value = id;
  if (id === 'today') {
    from.value = moscowToday();
    to.value = moscowToday();
  } else if (id === 'week') {
    from.value = shiftDay(-6);
    to.value = moscowToday();
  } else if (id === 'month') {
    from.value = shiftDay(-29);
    to.value = moscowToday();
  } else if (id === 'all') {
    from.value = '2020-01-01';
    to.value = moscowToday();
  }
  load();
};

const load = async () => {
  loading.value = true;
  error.value = '';
  try {
    report.value = await loadPayoutReport(from.value, to.value);
    report.value.organizers.forEach((row) => {
      fees[row.organizerId] = row.feePercent;
    });
  } catch {
    error.value = 'Не удалось загрузить выплаты';
  } finally {
    loading.value = false;
  }
};

const saveFee = async (organizerId: number) => {
  if (!report.value?.live) return;
  saving.value = true;
  error.value = '';
  try {
    await updateOrganizerFee(organizerId, Number(fees[organizerId] || 0));
    await load();
  } catch {
    error.value = 'Не удалось сохранить комиссию';
  } finally {
    saving.value = false;
  }
};

const record = async (row: PayoutOrganizerRow) => {
  if (!report.value?.live) return;
  saving.value = true;
  error.value = '';
  try {
    await createPayout({ organizerId: row.organizerId, from: from.value, to: to.value });
    await load();
  } catch (err: unknown) {
    const message = (err as { response?: { data?: { message?: string } } }).response?.data?.message;
    error.value = message || 'Не удалось записать выплату';
  } finally {
    saving.value = false;
  }
};

const pay = async (id: number) => {
  if (!report.value?.live) return;
  saving.value = true;
  error.value = '';
  try {
    await markPayoutPaid(id);
    await load();
  } catch {
    error.value = 'Не удалось отметить выплату';
  } finally {
    saving.value = false;
  }
};

onMounted(load);
</script>

<style scoped>
.payouts { padding: 24px 28px 40px; }
.payouts__header { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: 16px; margin-bottom: 18px; }
.payouts__header h1 { margin: 0 0 6px; font-size: 1.7rem; }
.payouts__header p { max-width: 680px; margin: 0; color: #6d716a; }
.payouts-btn { display: inline-flex; align-items: center; justify-content: center; gap: 7px; min-height: 42px; padding: 0 16px; border: 1px solid transparent; border-radius: 12px; font-size: 0.88rem; font-weight: 600; cursor: pointer; }
.payouts-btn--small { min-height: 36px; padding: 0 12px; font-size: 0.84rem; }
.payouts-btn--primary { background: #141414; color: #fff; }
.payouts-btn--primary:hover:not(:disabled) { background: #dbff06; color: #000; }
.payouts-btn--ghost { border-color: #dedfd9; background: #fff; color: #141414; }
.payouts-btn--ghost:hover:not(:disabled) { border-color: #dbff06; background: #dbff06; }
.payouts-btn:disabled { opacity: 0.45; cursor: not-allowed; }
.payouts-filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: end; margin-bottom: 16px; }
.payouts-filters label { display: flex; flex-direction: column; gap: 6px; font-size: 0.82rem; font-weight: 600; }
.payouts-filters input { min-height: 42px; padding: 0 10px; border: 1px solid #dedfd9; border-radius: 12px; }
.payouts-presets { display: flex; flex-wrap: wrap; gap: 6px; }
.payouts-presets__item { min-height: 42px; padding: 0 12px; border: 1px solid #dedfd9; border-radius: 12px; background: #fff; cursor: pointer; }
.payouts-presets__item.is-active { background: #141414; color: #dbff06; border-color: #141414; }
.payouts-metrics { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; margin-bottom: 16px; }
.payouts-metrics article { padding: 16px; border: 1px solid #e5e6e0; border-radius: 18px; background: #fff; }
.payouts-metrics span { color: #6d716a; font-size: 0.82rem; font-weight: 600; }
.payouts-metrics strong { display: block; margin-top: 6px; font-size: 1.3rem; }
.payouts-metrics__accent { background: #141414; color: #fff; border-color: #141414; }
.payouts-metrics__accent span { color: #dbff06; }
.payouts-card { margin-bottom: 16px; padding: 18px; border: 1px solid #e5e6e0; border-radius: 18px; background: #fff; }
.payouts-card h2 { margin: 0 0 12px; font-size: 1.1rem; }
.payouts-row, .payouts-record { display: grid; grid-template-columns: minmax(160px, 1.4fr) repeat(3, minmax(90px, 0.7fr)) minmax(220px, 1.3fr); gap: 12px; align-items: center; padding: 12px 0; border-top: 1px solid #ecece6; }
.payouts-record { grid-template-columns: minmax(160px, 1.4fr) 120px 120px auto; }
.payouts-row span, .payouts-record span { display: block; color: #6d716a; font-size: 0.8rem; }
.payouts-row__actions { display: flex; flex-wrap: wrap; gap: 8px; align-items: end; }
.payouts-row__actions label { display: flex; flex-direction: column; gap: 4px; font-size: 0.75rem; font-weight: 600; }
.payouts-row__actions input { width: 88px; min-height: 36px; padding: 0 8px; border: 1px solid #dedfd9; border-radius: 10px; }
.payouts-status { display: inline-flex; width: fit-content; padding: 4px 10px; border-radius: 999px; background: #fff4d6; color: #8a5a00; font-weight: 700; }
.payouts-status.is-paid { background: #e3f6e9; color: #1d6b3c; }
.payouts-alert { margin: 0 0 14px; padding: 12px 16px; border-radius: 14px; background: #f7fbd9; color: #2f3b08; }
.payouts-alert--error { border: 1px solid #f1c4c0; background: #fff4f3; color: #9f231b; }
.payouts-empty { padding: 20px 0; color: #6d716a; }
.is-spinning { animation: payouts-spin 0.8s linear infinite; }
@keyframes payouts-spin { to { transform: rotate(360deg); } }
@media (max-width: 900px) {
  .payouts { padding: 18px 14px 36px; }
  .payouts-metrics, .payouts-row, .payouts-record { grid-template-columns: 1fr; }
}
</style>
