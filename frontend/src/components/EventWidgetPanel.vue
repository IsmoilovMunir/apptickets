<template>
  <section class="widget">
    <header class="widget__header">
      <div>
        <h2>Виджет продажи</h2>
        <p>Вставьте код на сайт организатора. Покупатель выбирает места и оформляет заказ прямо на этой странице.</p>
      </div>
      <a class="widget-btn widget-btn--ghost" :href="widgetUrl" target="_blank" rel="noopener">
        Открыть виджет
      </a>
    </header>

    <p v-if="concert.published === false" class="widget-alert">
      Мероприятие скрыто с сайта. Виджет заработает после публикации.
    </p>
    <p v-if="copied" class="widget-alert">Код скопирован.</p>

    <div class="widget-grid">
      <article class="widget-card">
        <h3>Предпросмотр</h3>
        <iframe class="widget-preview" :src="widgetUrl" title="Предпросмотр виджета продажи"></iframe>
      </article>

      <article class="widget-card">
        <h3>Код для сайта</h3>
        <label>
          Встроить блок продажи
          <textarea readonly :value="inlineCode" rows="5"></textarea>
        </label>
        <button type="button" class="widget-btn widget-btn--primary" @click="copy(inlineCode)">Скопировать код блока</button>

        <label>
          Кнопка «Купить билеты»
          <textarea readonly :value="buttonCode" rows="4"></textarea>
        </label>
        <button type="button" class="widget-btn widget-btn--ghost" @click="copy(buttonCode)">Скопировать код кнопки</button>

        <label>
          Прямая ссылка
          <input readonly :value="widgetUrl" />
        </label>
        <button type="button" class="widget-btn widget-btn--ghost" @click="copy(widgetUrl)">Скопировать ссылку</button>
      </article>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import type { Concert } from '../types';

const props = defineProps<{ concert: Concert }>();
const copied = ref(false);

const origin = computed(() => window.location.origin);
const widgetUrl = computed(() => `${origin.value}/widget/${props.concert.slug}`);
const inlineCode = computed(() =>
  `<div data-appticket-widget data-event="${props.concert.slug}"></div>\n<script src="${origin.value}/widget.js" async><\/script>`
);
const buttonCode = computed(() =>
  `<button type="button" data-appticket-event="${props.concert.slug}">Купить билеты</button>\n<script src="${origin.value}/widget.js" async><\/script>`
);

const copy = async (value: string) => {
  try {
    await navigator.clipboard.writeText(value);
    copied.value = true;
    window.setTimeout(() => {
      copied.value = false;
    }, 2000);
  } catch {
    copied.value = false;
  }
};
</script>

<style scoped>
.widget { margin-bottom: 16px; }
.widget__header { display: flex; flex-wrap: wrap; align-items: flex-end; justify-content: space-between; gap: 16px; margin-bottom: 16px; }
.widget__header h2 { margin: 0 0 6px; font-size: 1.35rem; }
.widget__header p { margin: 0; max-width: 640px; color: #6d716a; }
.widget-alert { margin: 0 0 14px; padding: 12px 16px; border-radius: 14px; background: #f7fbd9; color: #2f3b08; }
.widget-grid { display: grid; grid-template-columns: minmax(280px, 1.1fr) minmax(280px, 0.9fr); gap: 16px; }
.widget-card { padding: 18px; border: 1px solid #e5e6e0; border-radius: 18px; background: #fff; }
.widget-card h3 { margin: 0 0 12px; font-size: 1.05rem; }
.widget-preview { width: 100%; min-height: 640px; border: 1px solid #ecece6; border-radius: 16px; background: #f7f7f4; }
.widget-card label { display: flex; flex-direction: column; gap: 6px; margin: 14px 0 8px; font-size: 0.86rem; font-weight: 600; }
.widget-card textarea, .widget-card input { width: 100%; padding: 10px 12px; border: 1px solid #dedfd9; border-radius: 12px; font-weight: 400; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 0.8rem; }
.widget-btn { display: inline-flex; align-items: center; justify-content: center; min-height: 40px; padding: 0 14px; border: 1px solid transparent; border-radius: 12px; font-size: 0.86rem; font-weight: 600; cursor: pointer; text-decoration: none; }
.widget-btn--primary { background: #141414; color: #fff; }
.widget-btn--primary:hover { background: #dbff06; color: #000; }
.widget-btn--ghost { border-color: #dedfd9; background: #fff; color: #141414; }
.widget-btn--ghost:hover { border-color: #dbff06; background: #dbff06; color: #000; }
@media (max-width: 900px) {
  .widget-grid { grid-template-columns: 1fr; }
}
</style>
