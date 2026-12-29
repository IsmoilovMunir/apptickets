<template>
  <div class="concerts-management">
    <div class="container-fluid py-4">
      <!-- Отладочная информация -->
      <div v-if="false" class="alert alert-info">
        Страница управления концертами загружена
      </div>
      <RouterLink to="/admin/concerts" class="event-back">
        <i class="bi bi-arrow-left"></i>
        {{ organizerOnly ? 'К моим мероприятиям' : 'К мероприятиям' }}
      </RouterLink>

      <header v-if="isNewPage" class="event-header">
        <div>
          <p class="event-header__eyebrow">Новое мероприятие</p>
          <h1>Создание мероприятия</h1>
          <p>Заполните описание, укажите площадку и выберите способ продажи билетов. Схему и цены можно настроить после создания.</p>
        </div>
      </header>

      <header v-else-if="editingConcert" class="event-header">
        <div class="event-header__poster" :style="editingConcert.posterUrl ? { backgroundImage: `url('${editingConcert.posterUrl}')` } : {}">
          <i v-if="!editingConcert.posterUrl" class="bi bi-image"></i>
        </div>
        <div class="event-header__info">
          <div class="event-header__status-row">
            <span class="event-status" :class="`event-status--${eventStatus.key}`">
              <i :class="eventStatus.icon"></i>{{ eventStatus.label }}
            </span>
            <span v-if="editingConcert.eventType" class="event-header__type">{{ editingConcert.eventType }}</span>
            <span v-if="editingConcert.ageRestriction" class="event-header__type">{{ editingConcert.ageRestriction }}</span>
          </div>
          <h1>{{ editingConcert.title }}</h1>
          <div class="event-header__meta">
            <span><i class="bi bi-calendar3"></i>{{ editingConcert.concertDate ? formatDate(new Date(editingConcert.concertDate)) : 'Дата не указана' }}</span>
            <span><i class="bi bi-geo-alt"></i>{{ [editingConcert.venue, editingConcert.city].filter(Boolean).join(', ') || 'Площадка не указана' }}</span>
            <span><i class="bi bi-link-45deg"></i>/{{ editingConcert.slug }}</span>
          </div>
        </div>
        <div class="event-header__actions">
          <a v-if="editingConcert.published !== false" :href="`/${editingConcert.slug}`" target="_blank" rel="noopener" class="event-btn event-btn--ghost">
            <i class="bi bi-box-arrow-up-right"></i>
            На сайте
          </a>
          <RouterLink v-if="editingConcert.published === false" :to="`/admin/concerts/new?id=${editingConcert.id}&step=5`" class="event-btn event-btn--ghost">
            <i class="bi bi-list-check"></i>
            Продолжить по шагам
          </RouterLink>
          <button type="button" class="event-btn event-btn--primary" @click="selectTab('description')">
            <i class="bi bi-pencil"></i>
            Редактировать
          </button>
        </div>
      </header>

      <div v-if="isDetailPage && loading && !editingConcert" class="event-loading">
        <span class="spinner-border spinner-border-sm"></span>
        Загружаем мероприятие…
      </div>

      <div v-else-if="isDetailPage && !loading && !editingConcert" class="event-not-found">
        <i class="bi bi-calendar-x"></i>
        <h2>Мероприятие не найдено</h2>
        <p>Оно удалено или недоступно вашей учётной записи.</p>
        <RouterLink to="/admin/concerts" class="event-btn event-btn--primary">К списку мероприятий</RouterLink>
      </div>

      <nav v-if="isDetailPage && editingConcert" class="event-tabs" aria-label="Разделы мероприятия">
        <button
          v-for="tab in eventTabs"
          :key="tab.key"
          type="button"
          class="event-tabs__item"
          :class="{ 'is-active': activeTab === tab.key }"
          :aria-current="activeTab === tab.key ? 'page' : undefined"
          @click="selectTab(tab.key)"
        >
          <i :class="tab.icon"></i>
          {{ tab.label }}
          <span v-if="tab.key === 'seats' && overviewSeats.length" class="event-tabs__count">{{ overviewSeats.length }}</span>
        </button>
      </nav>

      <section v-if="isDetailPage && editingConcert && activeTab === 'overview'" class="event-overview">
        <div class="event-metrics">
          <article class="event-metric">
            <span class="event-metric__icon"><i class="bi bi-ticket-perforated"></i></span>
            <span class="event-metric__label">Продано билетов</span>
            <strong>{{ seatStats.sold }}</strong>
            <span class="event-metric__hint">{{ seatStats.capacity ? `из ${seatStats.capacity} мест в продаже` : 'места ещё не созданы' }}</span>
          </article>
          <article class="event-metric event-metric--accent">
            <span class="event-metric__icon"><i class="bi bi-cash-stack"></i></span>
            <span class="event-metric__label">Выручка</span>
            <strong>{{ formatPrice(seatStats.revenue) || '0 ₽' }}</strong>
            <span class="event-metric__hint">по проданным местам</span>
          </article>
          <article class="event-metric">
            <span class="event-metric__icon"><i class="bi bi-hourglass-split"></i></span>
            <span class="event-metric__label">Забронировано</span>
            <strong>{{ seatStats.held }}</strong>
            <span class="event-metric__hint">мест удерживаются покупателями</span>
          </article>
          <article class="event-metric">
            <span class="event-metric__icon"><i class="bi bi-check2-circle"></i></span>
            <span class="event-metric__label">Свободно</span>
            <strong>{{ seatStats.available }}</strong>
            <span class="event-metric__hint">{{ seatStats.blocked ? `заблокировано: ${seatStats.blocked}` : 'доступно для покупки' }}</span>
          </article>
        </div>

        <div class="event-overview__grid">
          <div class="event-overview__main">
            <article class="event-card">
              <div class="event-card__head">
                <div>
                  <h2>Заполненность зала</h2>
                  <p>{{ seatStats.capacity ? `Продано ${soldPercent}% мест` : 'Добавьте места, чтобы открыть продажу' }}</p>
                </div>
                <button type="button" class="event-link" @click="selectTab('seats')">Схема и цены <i class="bi bi-arrow-right"></i></button>
              </div>
              <div class="event-bar">
                <span class="event-bar__sold" :style="{ width: `${percentOf(seatStats.sold)}%` }"></span>
                <span class="event-bar__held" :style="{ width: `${percentOf(seatStats.held)}%` }"></span>
                <span class="event-bar__blocked" :style="{ width: `${percentOf(seatStats.blocked)}%` }"></span>
              </div>
              <div class="event-legend">
                <span><i class="is-sold"></i>Продано {{ seatStats.sold }}</span>
                <span><i class="is-held"></i>Забронировано {{ seatStats.held }}</span>
                <span><i class="is-available"></i>Свободно {{ seatStats.available }}</span>
                <span><i class="is-blocked"></i>Заблокировано {{ seatStats.blocked }}</span>
              </div>

              <div v-if="categoryStats.length" class="event-categories">
                <div v-for="category in categoryStats" :key="category.name" class="event-category">
                  <span class="event-category__color" :style="{ background: category.color || '#1a1a1a' }"></span>
                  <span class="event-category__name">{{ category.name }}</span>
                  <span class="event-category__price">{{ category.priceLabel }}</span>
                  <span class="event-category__sold">{{ category.sold }} / {{ category.total }}</span>
                </div>
              </div>
            </article>

            <article class="event-card">
              <div class="event-card__head">
                <div>
                  <h2>О мероприятии</h2>
                  <p>Основная информация для покупателей</p>
                </div>
                <button type="button" class="event-link" @click="selectTab('description')">Изменить <i class="bi bi-arrow-right"></i></button>
              </div>
              <p class="event-description" :class="{ 'is-empty': !editingConcert.description }">
                {{ editingConcert.description || 'Описание пока не заполнено.' }}
              </p>
              <dl class="event-details">
                <div>
                  <dt>Дата мероприятия</dt>
                  <dd>{{ editingConcert.concertDate ? formatDate(new Date(editingConcert.concertDate)) : '—' }}</dd>
                </div>
                <div>
                  <dt>Начало события</dt>
                  <dd>{{ editingConcert.eventStartTime ? formatDate(new Date(editingConcert.eventStartTime)) : '—' }}</dd>
                </div>
                <div>
                  <dt>Запуск гостей</dt>
                  <dd>{{ editingConcert.guestStartTime ? formatDate(new Date(editingConcert.guestStartTime)) : '—' }}</dd>
                </div>
                <div>
                  <dt>Площадка</dt>
                  <dd>{{ editingConcert.venue || '—' }}</dd>
                </div>
                <div>
                  <dt>Город / адрес</dt>
                  <dd>{{ editingConcert.city || '—' }}</dd>
                </div>
                <div>
                  <dt>Продажа билетов</dt>
                  <dd>{{ editingConcert.simpleMode ? 'По категориям, без схемы зала' : 'По схеме зала' }}</dd>
                </div>
              </dl>
            </article>
          </div>

          <aside class="event-overview__side">
            <article class="event-card">
              <div class="event-card__head">
                <div>
                  <h2>Готовность к продаже</h2>
                  <p>{{ readyCount }} из {{ readiness.length }} пунктов выполнено</p>
                </div>
              </div>
              <ul class="event-checklist">
                <li v-for="item in readiness" :key="item.label" :class="{ 'is-done': item.done }">
                  <i :class="item.done ? 'bi bi-check-circle-fill' : 'bi bi-circle'"></i>
                  <span>
                    <strong>{{ item.label }}</strong>
                    <small>{{ item.hint }}</small>
                  </span>
                  <button v-if="!item.done" type="button" @click="selectTab(item.tab)">Исправить</button>
                </li>
              </ul>
            </article>

            <article class="event-card">
              <div class="event-card__head">
                <div>
                  <h2>Быстрые действия</h2>
                </div>
              </div>
              <div class="event-quick">
                <button type="button" @click="selectTab('description')"><i class="bi bi-card-text"></i><span>Описание и афиша</span><i class="bi bi-chevron-right"></i></button>
                <button type="button" @click="selectTab('sessions')"><i class="bi bi-calendar2-week"></i><span>Сеансы</span><i class="bi bi-chevron-right"></i></button>
                <button type="button" @click="selectTab('seats')"><i class="bi bi-grid-3x3-gap"></i><span>Схема и цены</span><i class="bi bi-chevron-right"></i></button>
                <button type="button" @click="selectTab('orders')"><i class="bi bi-receipt"></i><span>Заказы</span><i class="bi bi-chevron-right"></i></button>
                <button type="button" @click="selectTab('tickets')"><i class="bi bi-ticket-perforated"></i><span>Билеты</span><i class="bi bi-chevron-right"></i></button>
                <button type="button" @click="selectTab('widget')"><i class="bi bi-window"></i><span>Виджет продажи</span><i class="bi bi-chevron-right"></i></button>
                <button type="button" @click="selectTab('settings')"><i class="bi bi-sliders"></i><span>Настройки и публикация</span><i class="bi bi-chevron-right"></i></button>
              </div>
            </article>
          </aside>
        </div>
      </section>

      <div v-if="error" class="event-alert event-alert--error" role="alert">
        <div>
          <strong>Ошибка доступа</strong>
          <p>{{ error }}</p>
          <p v-if="error.includes('403') || error.includes('Доступ запрещен')" class="event-alert__hint">
            Войдите под учётной записью администратора или менеджера. Сотрудник на входе управляет только проверкой билетов. Организатор видит только свои мероприятия.
          </p>
        </div>
        <button type="button" class="event-alert__close" aria-label="Закрыть" @click="error = ''">
          <i class="bi bi-x-lg"></i>
        </button>
      </div>

      <div v-if="successMessage" class="event-alert event-alert--ok" role="alert">
        <span>{{ successMessage }}</span>
        <button type="button" class="event-alert__close" aria-label="Закрыть" @click="successMessage = ''">
          <i class="bi bi-x-lg"></i>
        </button>
      </div>

      <!-- Форма создания/редактирования -->
      <ol v-if="isDetailPage && editingConcert && activeTab === 'seats'" class="pricing-steps">
        <li :class="{ 'is-done': editingConcert.simpleMode || !!editingConcert.salesSchemeUrl }">
          <span>1</span>
          <div>
            <strong>{{ editingConcert.simpleMode ? 'Способ продажи' : 'Схема зала' }}</strong>
            <small>{{ editingConcert.simpleMode ? 'Билеты по категориям, без схемы' : editingConcert.salesSchemeUrl ? 'Схема выбрана' : 'Выберите схему из библиотеки' }}</small>
          </div>
        </li>
        <li :class="{ 'is-done': existingSeats.length > 0 }">
          <span>2</span>
          <div>
            <strong>{{ editingConcert.simpleMode ? 'Категории билетов и цены' : 'Цены по зонам, рядам и местам' }}</strong>
            <small>{{ existingSeats.length ? `${existingSeats.length} мест в продаже` : 'Задайте цены и сохраните места' }}</small>
          </div>
        </li>
      </ol>

      <div v-if="showEventForm" class="card event-form mb-4">
        <div class="card-header event-form__head">
          <div>
            <h2>
              {{ isNewPage ? 'Данные мероприятия' : activeTab === 'settings' ? 'Настройки мероприятия' : activeTab === 'seats' ? 'Схема зала' : 'Описание мероприятия' }}
            </h2>
            <p>
              {{ isNewPage
                ? 'Поля со звёздочкой обязательны.'
                : activeTab === 'settings'
                  ? 'Адрес страницы, видимость на сайте, способ продажи и уведомления.'
                  : activeTab === 'seats'
                    ? 'Выберите схему из библиотеки. Если подходящей схемы нет, отправьте заявку из окна библиотеки.'
                    : 'Название, афиша, дата, площадка и текст, которые видят покупатели.' }}
            </p>
          </div>
        </div>
        <div class="card-body">
          <form novalidate @submit.prevent="saveConcert">
            <div class="row g-3">
              <div v-show="showDescriptionFields" class="col-md-6">
                <label class="form-label">Название мероприятия *</label>
                <input
                  type="text"
                  v-model="concertForm.title"
                  @input="handleTitleChange"
                  class="form-control"
                  required
                  placeholder="Введите название мероприятия"
                />
              </div>
              <div v-show="isNewPage || activeTab === 'settings'" class="col-md-6">
                <label class="form-label">Адрес страницы (slug) *</label>
                <input
                  type="text"
                  v-model="concertForm.slug"
                  class="form-control"
                  required
                  pattern="[a-z0-9-]+"
                  placeholder="name-concert"
                />
                <small class="text-body-secondary">Страница на сайте: /{{ concertForm.slug || 'адрес-страницы' }}. Только латинские буквы, цифры и дефисы.</small>
              </div>
              <div v-show="showDescriptionFields" class="col-12">
                <label class="form-label">Описание</label>
                <textarea
                  v-model="concertForm.description"
                  class="form-control"
                  rows="4"
                  placeholder="Описание концерта"
                ></textarea>
              </div>
              <div v-show="showDescriptionFields" class="col-md-4">
                <label class="form-label">Дата и время мероприятия *</label>
                <input
                  type="datetime-local"
                  v-model="concertForm.concertDate"
                  class="form-control"
                  required
                />
              </div>
              <div v-show="showDescriptionFields" class="col-md-4">
                <label class="form-label">Дата и время начала события</label>
                <input
                  type="datetime-local"
                  v-model="concertForm.eventStartTime"
                  class="form-control"
                />
              </div>
              <div v-show="showDescriptionFields" class="col-md-4">
                <label class="form-label">Дата и время запуска гостей</label>
                <input
                  type="datetime-local"
                  v-model="concertForm.guestStartTime"
                  class="form-control"
                />
              </div>
              <div v-show="showDescriptionFields" class="col-12">
                <VenuePicker
                  :model-value="concertForm.venueId"
                  :match-name="concertForm.venue"
                  @update:model-value="concertForm.venueId = $event"
                  @apply="applyVenue"
                />
              </div>
              <div v-show="showDescriptionFields" class="col-md-6">
                <label class="form-label">Место проведения</label>
                <input
                  type="text"
                  v-model="concertForm.venue"
                  class="form-control"
                  placeholder="Название места"
                />
              </div>
              <div v-show="showDescriptionFields" class="col-md-6">
                <label class="form-label">Город / адрес</label>
                <input
                  type="text"
                  v-model="concertForm.city"
                  class="form-control"
                  placeholder="м. Текстильщики, ул. Юных Ленинцев, 12, ресторан «АСАКИ»"
                />
              </div>
              <div v-show="showDescriptionFields" class="col-md-6">
                <label class="form-label">Координаты для карты (широта, долгота)</label>
                <div class="input-group input-group-sm">
                  <input
                    type="number"
                    step="any"
                    v-model.number="concertForm.venueLat"
                    class="form-control"
                    placeholder="55.771"
                  />
                  <input
                    type="number"
                    step="any"
                    v-model.number="concertForm.venueLon"
                    class="form-control"
                    placeholder="37.660"
                  />
                </div>
                <small class="text-body-secondary">Укажите для отображения карты. Можно взять с Яндекс.Карт (правый клик → «Что здесь?»)</small>
              </div>
              <div v-show="isNewPage || activeTab === 'settings'" class="col-md-4">
                <label class="form-label">Валюта</label>
                <select v-model="concertForm.currency" class="form-select">
                  <option value="RUB">RUB</option>
                  <option value="USD">USD</option>
                  <option value="EUR">EUR</option>
                </select>
              </div>
              <div v-show="showDescriptionFields" class="col-md-4">
                <label class="form-label">Возрастное ограничение</label>
                <input
                  type="text"
                  v-model="concertForm.ageRestriction"
                  class="form-control"
                  placeholder="18+"
                />
              </div>
              <div v-show="showDescriptionFields" class="col-md-4">
                <label class="form-label">Тип мероприятия</label>
                <input
                  type="text"
                  v-model="concertForm.eventType"
                  class="form-control"
                  placeholder="Концерт"
                />
              </div>
              <div v-show="showDescriptionFields" class="col-12">
                <label class="form-label">Афиша</label>
                <div v-if="concertForm.posterUrl" class="mb-2">
                  <img :src="concertForm.posterUrl" alt="Poster" style="max-width: 300px; max-height: 300px;" class="img-thumbnail" />
                  <button type="button" class="event-btn event-btn--ghost event-btn--on-light" @click="concertForm.posterUrl = ''">
                    <i class="bi bi-trash"></i> Удалить
                  </button>
                </div>
                <input
                  type="file"
                  accept="image/*"
                  @change="handlePosterUpload"
                  class="form-control"
                  :disabled="posterUploading"
                />
                <small v-if="posterUploading" class="text-body-secondary">Загрузка...</small>
              </div>
              <div v-if="isDetailPage && activeTab === 'settings' && editingConcert" class="col-12">
                <div class="event-setting">
                  <div>
                    <strong>Показывать на сайте</strong>
                    <p>Когда мероприятие скрыто, покупатели не видят его страницу. Билеты и история сохраняются.</p>
                  </div>
                  <button
                    type="button"
                    class="event-switch"
                    :class="{ 'is-on': editingConcert.published !== false }"
                    role="switch"
                    :aria-checked="editingConcert.published !== false"
                    :disabled="publicationSaving"
                    @click="toggleConcertPublished(editingConcert)"
                  >
                    <span></span>
                  </button>
                </div>
              </div>
              <div v-show="isNewPage || activeTab === 'settings'" class="col-12">
                <div class="form-check mb-3">
                  <input
                    type="checkbox"
                    class="form-check-input"
                    id="simpleModeCheck"
                    v-model="concertForm.simpleMode"
                  />
                  <label class="form-check-label" for="simpleModeCheck">
                    <strong>Простой режим</strong> — без схемы зала. Билеты продаются по категории и количеству. Для ресторана столы и стулья задаются галочкой в управлении местами.
                  </label>
                </div>
              </div>
              <div v-show="isNewPage || activeTab === 'settings'" class="col-12">
                <label class="form-label">
                  <i class="bi bi-telegram me-1"></i>
                  Telegram Chat ID менеджеров концерта
                </label>
                <input
                  type="text"
                  v-model="concertForm.telegramManagerChatIds"
                  class="form-control"
                  placeholder="123456789, 987654321"
                />
                <small class="text-body-secondary d-block mt-1">
                  Через запятую. Подписавшиеся получают уведомления о бронях и статусах этого концерта в боте.
                  Узнать свой ID: напишите боту <code>/start</code> или <code>/myid</code>.
                </small>
              </div>
              <div v-if="!concertForm.simpleMode && (isNewPage || activeTab === 'seats')" class="col-12">
                <ConcertSchemePicker
                  :model-value="concertForm.salesSchemeUrl || ''"
                  @update:model-value="concertForm.salesSchemeUrl = $event"
                  v-model:pending-scheme="pendingScheme"
                  :concert-id="editingConcert?.id ?? null"
                  @assigned="onSchemeAssigned"
                />
              </div>
            </div>
            <div v-if="isNewPage || activeTab !== 'seats' || schemeNeedsSave" class="mt-4 d-flex gap-2">
              <button type="submit" class="event-btn event-btn--primary" :disabled="saving">
                <span v-if="saving" class="spinner-border spinner-border-sm me-2"></span>
                <i class="bi bi-check-lg me-1"></i>
                {{ isNewPage ? 'Создать мероприятие' : activeTab === 'seats' ? 'Сохранить схему' : 'Сохранить изменения' }}
              </button>
              <button type="button" class="event-btn event-btn--ghost event-btn--on-light" @click="cancelEdit">
                <i class="bi bi-x-lg me-1"></i>
                {{ isNewPage ? 'Отмена' : 'Отменить изменения' }}
              </button>
            </div>
            <p v-if="saveError" class="text-danger small mt-2 mb-0">
              <i class="bi bi-exclamation-circle me-1"></i>{{ saveError }}
            </p>
          </form>
        </div>
      </div>

      <SalesRecords
        v-if="isDetailPage && editingConcert && (activeTab === 'orders' || activeTab === 'tickets')"
        :key="activeTab"
        :mode="activeTab === 'orders' ? 'orders' : 'tickets'"
        :concert-id="editingConcert.id"
        embedded
      />

      <!-- Форма создания мест -->
      <div v-if="isDetailPage && activeTab === 'settings' && editingConcert" class="card event-danger mb-4">
        <div class="card-body">
          <div>
            <h2>Удаление мероприятия</h2>
            <p>Мероприятие будет удалено вместе с настройками продажи. Это действие нельзя отменить.</p>
          </div>
          <button type="button" class="event-btn event-btn--danger" @click="deleteConcertHandler(editingConcert.id)">
            <i class="bi bi-trash"></i>
            Удалить мероприятие
          </button>
        </div>
      </div>

      <EventSessionsPanel
        v-if="isDetailPage && editingConcert && activeTab === 'sessions'"
        :concert="editingConcert"
      />

      <EventWidgetPanel
        v-if="isDetailPage && editingConcert && activeTab === 'widget'"
        :concert="editingConcert"
      />

      <div v-if="isDetailPage && activeTab === 'seats' && showCreateSeatsForm && selectedConcertForSeats" class="card event-seats mb-4">
        <div class="card-header event-form__head">
          <h5 class="mb-0">
            <i class="bi bi-grid-3x3-gap me-2"></i>
            {{ selectedConcertForSeats.simpleMode ? 'Категории билетов и цены' : 'Места и цены мероприятия' }}
            <span class="visually-hidden">для мероприятия {{ selectedConcertForSeats.title }}</span>
            <span v-if="selectedConcertForSeats.simpleMode" class="event-chip">Без схемы зала</span>
            <span v-if="!existingSeatsLoading && existingSeats.length > 0" class="event-chip">
              {{ existingSeats.length }} мест
            </span>
          </h5>
          <label v-if="seatSessions.length > 1" class="sessions-pick">
            Сеанс
            <select v-model="selectedSeatSessionId" @change="reloadSeatsForSession">
              <option v-for="session in seatSessions" :key="session.id" :value="session.id">
                {{ formatSessionWhen(session.startsAt) }}
              </option>
            </select>
          </label>
        </div>
        <div class="card-body">
          <EventTicketCategories
            v-if="selectedConcertForSeats.simpleMode || !selectedConcertForSeats.salesSchemeUrl"
            :concert-id="selectedConcertForSeats.id"
            :session-id="selectedSeatSessionId || undefined"
            :seats="existingSeats"
            :categories="seatCategories"
            :loading="existingSeatsLoading"
            @changed="reloadSeatsAfterScheme"
            @categories-changed="loadSeatCategories"
          />

          <div v-if="!selectedConcertForSeats.simpleMode && !selectedConcertForSeats.salesSchemeUrl" class="pricing-empty">
            <span><i class="bi bi-map"></i></span>
            <div>
              <strong>Схема зала ещё не выбрана</strong>
              <p>Выберите схему из библиотеки выше, чтобы назначать цены по зонам, рядам и местам. Текущие категории билетов и их цены можно изменить ниже.</p>
            </div>
          </div>

          <SchemeSeatPricing
            v-if="selectedConcertForSeats && !selectedConcertForSeats.simpleMode && selectedConcertForSeats.salesSchemeUrl"
            :key="pricingKey"
            :concert-id="selectedConcertForSeats.id"
            :session-id="selectedSeatSessionId || undefined"
            :categories="seatCategories"
            @saved="reloadSeatsAfterScheme"
          />

          <details class="pricing-details">
            <summary>
              <i class="bi bi-list-check"></i>
              Список мест и служебные действия
              <span>{{ existingSeats.length }} мест</span>
            </summary>
            <div class="pricing-details__body">

          <!-- Существующие места -->
          <div v-if="!existingSeatsLoading && existingSeats.length > 0" class="mb-4">
            <div class="d-flex justify-content-between align-items-center mb-3">
              <h5 class="mb-0">
                <button
                  class="btn btn-link p-0 text-decoration-none fw-bold"
                  @click="showExistingSeats = !showExistingSeats"
                >
                  <i class="bi me-2" :class="showExistingSeats ? 'bi-chevron-down' : 'bi-chevron-right'"></i>
                  <i class="bi bi-check-circle-fill text-success me-2"></i>
                  Существующие места ({{ existingSeats.length }})
                </button>
              </h5>
              <div class="d-flex gap-2">
                <button
                  class="event-btn event-btn--ghost event-btn--on-light event-btn--small"
                  @click="loadExistingSeats(selectedConcertForSeats!.id)"
                  :disabled="existingSeatsLoading"
                >
                  <span v-if="existingSeatsLoading" class="spinner-border spinner-border-sm me-1"></span>
                  <i class="bi bi-arrow-clockwise me-1"></i>
                  Обновить
                </button>
              </div>
            </div>

            <!-- Содержимое секции (показывается только если развернуто) -->
            <div v-show="showExistingSeats">

            <!-- Общая статистика -->
            <div class="row g-2 mb-3">
              <div class="col-3">
                <div class="card border-success">
                  <div class="card-body p-2 text-center">
                    <div class="h6 mb-0">{{ existingSeats.filter(s => s.status === 'AVAILABLE').length }}</div>
                    <small class="text-success">Свободно</small>
                  </div>
                </div>
              </div>
              <div class="col-3">
                <div class="card border-warning">
                  <div class="card-body p-2 text-center">
                    <div class="h6 mb-0">{{ existingSeats.filter(s => s.status === 'HELD').length }}</div>
                    <small class="text-warning">Забронировано</small>
                  </div>
                </div>
              </div>
              <div class="col-3">
                <div class="card border-danger">
                  <div class="card-body p-2 text-center">
                    <div class="h6 mb-0">{{ existingSeats.filter(s => s.status === 'SOLD').length }}</div>
                    <small class="text-danger">Продано</small>
                  </div>
                </div>
              </div>
              <div class="col-3">
                <div class="card border-secondary">
                  <div class="card-body p-2 text-center">
                    <div class="h6 mb-0">{{ existingSeats.filter(s => s.status === 'BLOCKED').length }}</div>
                    <small class="text-secondary">Заблокировано</small>
                  </div>
                </div>
              </div>
            </div>

            <!-- Группировка по категориям -->
            <div
              v-for="group in seatsGroupedByCategory"
              :key="group.categoryName"
              class="card mb-3"
            >
              <div class="card-header d-flex justify-content-between align-items-center py-2">
                <div class="d-flex align-items-center">
                  <button
                    class="btn btn-link p-0 text-decoration-none fw-semibold me-2"
                    @click="toggleCategoryExpanded(group.categoryName)"
                  >
                    <i class="bi me-1" :class="expandedCategories[group.categoryName] ? 'bi-chevron-down' : 'bi-chevron-right'"></i>
                    {{ group.categoryName }}
                  </button>
                  <span class="badge bg-primary me-2">{{ group.seats.length }} мест</span>
                  <span class="badge bg-success">{{ group.available }} свободно</span>
                  <span v-if="group.sold > 0" class="badge bg-danger ms-1">{{ group.sold }} продано</span>
                </div>
                <div class="d-flex gap-2 align-items-center">
                  <span class="text-body-secondary small">{{ formatPrice(group.priceCents) }}</span>
                  <button
                    class="btn btn-sm btn-outline-danger"
                    @click="deleteCategory(group.categoryName)"
                    :disabled="deletingCategory === group.categoryName || group.sold > 0"
                    :title="group.sold > 0 ? 'Нельзя удалить — есть проданные места' : 'Удалить все места этой категории'"
                  >
                    <span v-if="deletingCategory === group.categoryName" class="spinner-border spinner-border-sm me-1"></span>
                    <i class="bi bi-trash me-1" v-else></i>
                    Удалить категорию
                  </button>
                </div>
              </div>

              <div v-show="expandedCategories[group.categoryName]" class="card-body p-0">
                <div class="table-responsive">
                  <table class="table table-sm mb-0">
                    <thead class="table-light">
                      <tr>
                        <th style="width: 160px;">Место</th>
                        <th>Статус</th>
                        <th style="width: 100px;">Действия</th>
                      </tr>
                    </thead>
                    <tbody>
                      <tr v-for="seat in group.seats" :key="seat.id">
                        <td>
                          {{ seat.tableNumber > 0 ? formatSeatPlace(seat) : `№${seat.chairNumber}` }}
                        </td>
                        <td>
                          <span class="badge"
                                :class="{
                                  'bg-success': seat.status === 'AVAILABLE',
                                  'bg-warning': seat.status === 'HELD',
                                  'bg-danger': seat.status === 'SOLD',
                                  'bg-secondary': seat.status === 'BLOCKED'
                                }">
                            {{ seat.status === 'AVAILABLE' ? 'Свободно' :
                               seat.status === 'HELD' ? 'Забронировано' :
                               seat.status === 'SOLD' ? 'Продано' : 'Заблокировано' }}
                          </span>
                        </td>
                        <td>
                          <button
                            class="btn btn-sm btn-outline-danger"
                            @click="handleDeleteSeat(seat)"
                            :disabled="deletingSeats[seat.id] || seat.status === 'SOLD'"
                            :title="seat.status === 'SOLD' ? 'Нельзя удалить проданное место' : 'Удалить место'"
                          >
                            <span v-if="deletingSeats[seat.id]" class="spinner-border spinner-border-sm"></span>
                            <i class="bi bi-trash" v-else></i>
                          </button>
                        </td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>
            </div>

            </div> <!-- Закрываем сворачиваемую секцию -->
          </div>

          <div v-else-if="!existingSeatsLoading && existingSeats.length === 0" class="alert alert-info mb-4">
            <i class="bi bi-info-circle me-2"></i>
            Для этого мероприятия ещё не создано ни одного места.
          </div>

          <div v-else class="text-center mb-4">
            <div class="spinner-border text-primary" role="status">
              <span class="visually-hidden">Загрузка существующих мест...</span>
            </div>
          </div>

          <!-- Простой режим: категория + количество -->
          <form v-if="false" @submit.prevent="createSimpleSeats" class="mb-4">
            <div class="alert alert-info small mb-3">
              <i class="bi bi-info-circle me-1"></i>
              Покупатель выбирает категорию и количество. Галочка «Столы и стулья» нумерует билеты:
              стол 1 место 1, стол 1 место 2 и дальше по кругу, пока стулья стола не кончатся.
            </div>

            <div class="form-check mb-3">
              <input
                id="restaurantTablesCheck"
                v-model="restaurantTables"
                type="checkbox"
                class="form-check-input"
              />
              <label class="form-check-label" for="restaurantTablesCheck">
                <strong>Столы и стулья</strong> — укажите, сколько столов и сколько стульев за каждым.
                Нумерация пойдёт подряд: стол 1 место 1, потом следующий стул, и новый стол, когда стулья кончатся.
              </label>
            </div>

            <div v-if="restaurantTables" class="row g-3 mb-3">
              <div class="col-sm-6">
                <label class="form-label" for="bulkTablesCount">Количество столов</label>
                <input
                  id="bulkTablesCount"
                  v-model.number="bulkTablesCount"
                  type="number"
                  class="form-control"
                  min="1"
                  max="300"
                  placeholder="Например, 50"
                />
              </div>
              <div class="col-sm-6">
                <label class="form-label" for="bulkChairsPerTable">Стульев за каждым столом</label>
                <input
                  id="bulkChairsPerTable"
                  v-model.number="bulkChairsPerTable"
                  type="number"
                  class="form-control"
                  min="1"
                  max="30"
                  placeholder="Например, 11"
                />
              </div>
            </div>

            <!-- Добавить категорию -->
            <div class="mb-3 d-flex align-items-end gap-2">
              <div class="flex-grow-1">
                <label class="form-label small mb-1">Добавить категорию</label>
                <select
                  v-model="categoryToAdd"
                  class="form-select form-select-sm"
                >
                  <option value="">— Выберите категорию —</option>
                  <option
                    v-for="cat in availableCategoriesToAdd"
                    :key="cat.id"
                    :value="cat.id"
                  >
                    {{ cat.name }} — {{ formatPrice(cat.priceCents) }}
                  </option>
                </select>
                <small v-if="availableCategoriesToAdd.length === 0 && simpleSeatsSelection.length > 0" class="text-body-secondary">
                  Все категории добавлены
                </small>
              </div>
              <button
                type="button"
                class="btn btn-outline-primary btn-sm"
                :disabled="!categoryToAdd || availableCategoriesToAdd.length === 0"
                @click="addSimpleCategory"
              >
                <i class="bi bi-plus-lg me-1"></i>
                Добавить
              </button>
            </div>

            <div v-if="simpleSeatsSelection.length === 0" class="alert alert-secondary small mb-3">
              <i class="bi bi-info-circle me-1"></i>
              Добавьте хотя бы одну категорию выше.
            </div>

            <div v-else class="table-responsive mb-3">
              <table class="table table-sm">
                <thead>
                  <tr>
                    <th>Категория</th>
                    <th>Цена</th>
                    <th v-if="!restaurantTables">Количество мест</th>
                    <th style="width: 80px;">Действия</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="item in simpleSeatsSelection" :key="item.categoryId">
                    <td>{{ item.categoryName }}</td>
                    <td>{{ formatPrice(item.priceCents) }}</td>
                    <td v-if="!restaurantTables">
                      <input
                        type="number"
                        v-model.number="item.quantity"
                        class="form-control form-control-sm"
                        min="0"
                        placeholder="0"
                        style="max-width: 120px;"
                      />
                    </td>
                    <td>
                      <button
                        type="button"
                        class="btn btn-sm btn-outline-danger"
                        @click="removeSimpleCategory(item.categoryId)"
                        title="Удалить категорию"
                      >
                        <i class="bi bi-trash"></i>
                      </button>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>

            <p v-if="restaurantTables && restaurantBatchSummary" class="small text-body-secondary mb-3">
              {{ restaurantBatchSummary }}
            </p>

            <button type="submit" class="btn btn-success" :disabled="creatingSeats || !hasSimpleSeatsSelection">
              <span v-if="creatingSeats" class="spinner-border spinner-border-sm me-2"></span>
              <i class="bi bi-check-lg me-1"></i>
              Создать места
            </button>
            <p v-if="createSeatsError" class="text-danger small mt-2 mb-0">
              <i class="bi bi-exclamation-circle me-1"></i>{{ createSeatsError }}
            </p>
          </form>

          <SchemeSeatsPanel
            v-if="selectedConcertForSeats && !selectedConcertForSeats.simpleMode && selectedConcertForSeats.salesSchemeUrl"
            :concert-id="selectedConcertForSeats.id"
            :session-id="selectedSeatSessionId || undefined"
            :categories="seatCategories"
            :comparison-only="true"
            @fill="applySchemeConfiguration"
            @created="reloadSeatsAfterScheme"
          />

          <form v-if="!selectedConcertForSeats?.simpleMode && !selectedConcertForSeats?.salesSchemeUrl && seatCategories.length > 0" @submit.prevent="createSeatsForConcert">
            <div class="mb-3">
              <label class="form-label">Категория мест *</label>
              <select v-model="seatsForm.categoryId" class="form-select" required>
                <option value="">Выберите категорию</option>
                <option v-for="category in seatCategories" :key="category.id" :value="category.id">
                  {{ category.name }}{{ category.priceCents != null && !isNaN(category.priceCents) ? ' - ' + formatPrice(category.priceCents) : '' }}
                </option>
              </select>
            </div>
            <!-- Танцпол -->
            <div class="mb-3">
              <div class="d-flex justify-content-between align-items-center mb-2">
                <label class="form-label mb-0">Танцпол</label>
                <button 
                  type="button" 
                  class="btn btn-sm"
                  :class="showDanceFloor ? 'btn-outline-danger' : 'btn-outline-success'"
                  @click="toggleDanceFloor"
                >
                  <i class="bi" :class="showDanceFloor ? 'bi-x-lg' : 'bi-plus-lg'"></i>
                  {{ showDanceFloor ? 'Убрать танцпол' : 'Добавить танцпол' }}
                </button>
              </div>
              <div v-if="showDanceFloor" class="card border-success">
                <div class="card-body">
                  <div class="alert alert-info small mb-3">
                    <i class="bi bi-info-circle me-1"></i>
                    <strong>Информация:</strong> Все круги в SVG схеме с атрибутом
                    <code>data-table="0"</code> автоматически считаются танцполом.
                    <code>data-seat-id</code> нужен только для визуального различения кругов.
                  </div>
                  <div class="mb-2">
                    <label class="form-label small">Количество мест на танцполе *</label>
                    <input 
                      type="number" 
                      v-model.number="danceFloorCapacity" 
                      class="form-control form-control-sm" 
                      min="1" 
                      placeholder="250"
                      required
                    />
                    <small class="text-body-secondary">Места будут созданы с tableNumber = 0 и присвоены к указанному кружку танцпола</small>
                  </div>
                  <button
                    type="button"
                    class="btn btn-sm btn-success w-100 mt-2"
                    :disabled="!seatsForm.categoryId || !danceFloorCapacity || creatingSeats"
                    @click="createDanceFloorOnly"
                  >
                    <span v-if="creatingSeats" class="spinner-border spinner-border-sm me-2"></span>
                    <i class="bi bi-plus-circle me-1"></i>
                    Создать только танцпол
                  </button>
                </div>
              </div>
            </div>

            <!-- Конфигурация столов -->
            <div class="mb-3">
              <label class="form-label">Конфигурация столов</label>
              <div class="table-responsive">
                <table class="table table-sm">
                  <thead>
                    <tr>
                      <th>Номер стола</th>
                      <th>Количество стульев</th>
                      <th>Действия</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="(table, index) in seatsForm.tables" :key="index">
                      <td>
                        <input 
                          type="number" 
                          v-model.number="table.tableNumber" 
                          class="form-control form-control-sm" 
                          min="1" 
                          required
                        />
                      </td>
                      <td>
                        <input 
                          type="number" 
                          v-model.number="table.chairsCount" 
                          class="form-control form-control-sm" 
                          min="1" 
                          required
                        />
                      </td>
                      <td>
                        <button 
                          type="button" 
                          class="btn btn-sm btn-outline-danger" 
                          @click="seatsForm.tables.splice(index, 1)"
                        >
                          <i class="bi bi-trash"></i>
                        </button>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div class="d-flex flex-wrap align-items-end gap-2 mt-2">
                <div>
                  <label class="form-label small mb-1">Сколько столов</label>
                  <input
                    v-model.number="bulkTablesCount"
                    type="number"
                    class="form-control form-control-sm"
                    min="1"
                    max="300"
                    placeholder="50"
                    style="width: 120px;"
                  />
                </div>
                <div>
                  <label class="form-label small mb-1">Стульев за столом</label>
                  <input
                    v-model.number="bulkChairsPerTable"
                    type="number"
                    class="form-control form-control-sm"
                    min="1"
                    max="30"
                    placeholder="11"
                    style="width: 140px;"
                  />
                </div>
                <button
                  type="button"
                  class="btn btn-sm btn-outline-primary"
                  @click="addTablesInBulk"
                >
                  <i class="bi bi-plus-lg me-1"></i>
                  Добавить пачкой
                </button>
              </div>
            </div>
            <div class="d-flex gap-2">
              <button type="submit" class="btn btn-success" :disabled="creatingSeats">
                <span v-if="creatingSeats" class="spinner-border spinner-border-sm me-2"></span>
                <i class="bi bi-check-lg me-1"></i>
                Создать места
              </button>
              <button type="button" class="btn btn-outline-secondary" @click="cancelCreateSeats">
                Отмена
              </button>
            </div>
            <p v-if="createSeatsError" class="text-danger small mt-2 mb-0">
              <i class="bi bi-exclamation-circle me-1"></i>{{ createSeatsError }}
            </p>
          </form>
            </div>
          </details>
        </div>
      </div>

      <!-- Список концертов -->
      <div v-if="false" class="card">
        <div class="card-header">
          <div class="d-flex flex-wrap align-items-center justify-content-between gap-2">
            <h5 class="mb-0">Список мероприятий</h5>
            <div v-if="eventSearchQuery" class="admin-event-filter">
              <i class="bi bi-funnel"></i>
              <span>Поиск: «{{ eventSearchQuery }}», найдено {{ visibleConcerts.length }}</span>
              <RouterLink to="/admin/concerts">Показать все</RouterLink>
            </div>
          </div>
        </div>
        <div class="card-body">
          <div v-if="loading && concerts.length === 0" class="text-center py-5">
            <div class="spinner-border" role="status">
              <span class="visually-hidden">Загрузка...</span>
            </div>
          </div>
          <div v-else-if="concerts.length === 0" class="text-center py-5 text-body-secondary">
            <i class="bi bi-music-note-beamed" style="font-size: 3rem;"></i>
            <p class="mt-3">Концерты не найдены</p>
            <button class="btn btn-primary" @click="showCreateForm = true">
              <i class="bi bi-plus-lg me-2"></i>
              Создать первый концерт
            </button>
          </div>
          <div v-else class="table-responsive">
            <table class="table table-hover">
              <thead>
                <tr>
                  <th>Название</th>
                  <th>Slug</th>
                  <th>Город</th>
                  <th>Место</th>
                  <th>Дата</th>
                  <th>Действия</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="concert in visibleConcerts" :key="concert.id">
                  <td>
                    <div class="fw-semibold">{{ concert.title }}</div>
                    <small class="text-body-secondary">{{ concert.eventType || 'Концерт' }}</small>
                    <span v-if="concert.simpleMode" class="badge bg-info ms-2">Простой режим</span>
                    <span v-if="concert.published === false" class="badge bg-secondary ms-2">Скрыт</span>
                  </td>
                  <td>
                    <code class="small">/{{ concert.slug }}</code>
                  </td>
                  <td>{{ concert.city || '-' }}</td>
                  <td>{{ concert.venue || '-' }}</td>
                  <td>
                    <div v-if="concert.concertDate">
                      {{ formatDate(new Date(concert.concertDate)) }}
                    </div>
                    <span v-else class="text-body-secondary">-</span>
                  </td>
                  <td>
                    <div class="btn-group btn-group-sm">
                      <button class="btn btn-outline-primary" @click="editConcert(concert)" title="Редактировать">
                        <i class="bi bi-pencil"></i>
                      </button>
                      <button class="btn btn-outline-success" @click="openCreateSeatsForm(concert)" title="Создать места">
                        <i class="bi bi-grid-3x3-gap"></i>
                      </button>
                      <button
                        class="btn btn-outline-secondary"
                        @click="toggleConcertPublished(concert)"
                        :title="concert.published === false ? 'Показать на сайте' : 'Скрыть с сайта'"
                      >
                        <i class="bi" :class="concert.published === false ? 'bi-eye' : 'bi-eye-slash'"></i>
                      </button>
                      <button class="btn btn-outline-danger" @click="deleteConcertHandler(concert.id)" title="Удалить">
                        <i class="bi bi-trash"></i>
                      </button>
                      <a :href="`/${concert.slug}`" target="_blank" class="btn btn-outline-info" title="Открыть на сайте">
                        <i class="bi bi-box-arrow-up-right"></i>
                      </a>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import { fetchAllConcerts, createConcert, updateConcert, deleteConcert, uploadPoster, bulkCreateSeats, addCategorySeats, addRestaurantTables, fetchSeatCategories, fetchSeats, deleteSeat, assignConcertScheme, type HallScheme } from '../services/api';
import ConcertSchemePicker from '../components/ConcertSchemePicker.vue';
import SchemeSeatsPanel from '../components/SchemeSeatsPanel.vue';
import SchemeSeatPricing from '../components/SchemeSeatPricing.vue';
import EventTicketCategories from '../components/EventTicketCategories.vue';
import EventSessionsPanel from '../components/EventSessionsPanel.vue';
import EventWidgetPanel from '../components/EventWidgetPanel.vue';
import { formatSessionWhen, loadAdminSessions } from '../services/sessions';
import VenuePicker from '../components/VenuePicker.vue';
import { applyVenueToPlace } from '../services/venues';
import type { Venue } from '../types';
import SalesRecords from '../components/SalesRecords.vue';
import { formatSeatPlace } from '../utils/seatLabel';
import { useAdminStore } from '../stores/adminStore';
import { organizerPreview, previewHasEvent, rememberPreviewEvent } from '../utils/organizerPreview';
import type { Concert, ConcertSession, CreateConcertRequest, UpdateConcertRequest, SeatCategorySummary, BulkCreateSeatsRequest, Seat } from '../types';
const router = useRouter();
const route = useRoute();
const adminStore = useAdminStore();

type EventTab = 'overview' | 'description' | 'sessions' | 'seats' | 'widget' | 'orders' | 'tickets' | 'settings';

const eventTabs: Array<{ key: EventTab; label: string; icon: string }> = [
  { key: 'overview', label: 'Обзор', icon: 'bi bi-speedometer2' },
  { key: 'description', label: 'Описание', icon: 'bi bi-card-text' },
  { key: 'sessions', label: 'Сеансы', icon: 'bi bi-calendar2-week' },
  { key: 'seats', label: 'Схема и цены', icon: 'bi bi-grid-3x3-gap' },
  { key: 'widget', label: 'Виджет', icon: 'bi bi-window' },
  { key: 'orders', label: 'Заказы', icon: 'bi bi-receipt' },
  { key: 'tickets', label: 'Билеты', icon: 'bi bi-ticket-perforated' },
  { key: 'settings', label: 'Настройки', icon: 'bi bi-sliders' }
];

const isNewPage = computed(() => route.meta.eventPage === 'new');
const isDetailPage = computed(() => route.meta.eventPage === 'detail');
const organizerOnly = computed(() =>
  adminStore.roles.includes('ROLE_ORGANIZER') &&
  !adminStore.roles.includes('ROLE_ADMIN') &&
  !adminStore.roles.includes('ROLE_MANAGER')
);
const activeTab = computed<EventTab>(() => {
  const tab = route.query.tab;
  return tab === 'description' || tab === 'sessions' || tab === 'seats' || tab === 'widget' || tab === 'orders' || tab === 'tickets' || tab === 'settings' ? tab : 'overview';
});
const showDescriptionFields = computed(() => isNewPage.value || activeTab.value === 'description');
const showEventForm = computed(() => {
  if (isNewPage.value) return true;
  if (!isDetailPage.value || !editingConcert.value) return false;
  if (activeTab.value === 'description' || activeTab.value === 'settings') return true;
  return activeTab.value === 'seats' && !concertForm.value.simpleMode;
});
const overviewSeats = ref<Seat[]>([]);
const publicationSaving = ref(false);
const pricingKey = ref(0);
const seatSessions = ref<ConcertSession[]>([]);
const selectedSeatSessionId = ref<number | null>(null);

const schemeNeedsSave = computed(() =>
  !!editingConcert.value && (concertForm.value.salesSchemeUrl || '') !== (editingConcert.value.salesSchemeUrl || '')
);

const onSchemeAssigned = async () => {
  await loadConcerts();
  const saved = editingConcert.value && concerts.value.find((concert) => concert.id === editingConcert.value?.id);
  if (saved) {
    const url = concertForm.value.salesSchemeUrl;
    editingConcert.value = saved;
    selectedConcertForSeats.value = saved;
    concertForm.value.salesSchemeUrl = saved.salesSchemeUrl || url || '';
    await loadExistingSeats(saved.id);
  }
  pricingKey.value += 1;
};

const selectTab = (tab: EventTab) => {
  const query = { ...route.query };
  if (tab === 'overview') delete query.tab;
  else query.tab = tab;
  void router.push({ path: route.path, query });
  window.scrollTo({ top: 0, behavior: 'smooth' });
};

const toLocalInput = (value?: string | null) => {
  if (!value) return '';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return '';
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 16);
};

const publishEventTitle = (title: string) => {
  window.dispatchEvent(new CustomEvent('admin-event-title', { detail: { title } }));
};

const concerts = ref<Concert[]>([]);
const eventSearchQuery = computed(() => (typeof route.query.q === 'string' ? route.query.q.trim() : ''));
const visibleConcerts = computed(() => {
  const query = eventSearchQuery.value.toLocaleLowerCase('ru-RU');
  if (!query) return concerts.value;
  return concerts.value.filter((concert) =>
    [concert.title, concert.slug, concert.venue, concert.city || ''].some((value) =>
      (value || '').toLocaleLowerCase('ru-RU').includes(query)
    )
  );
});
const loading = ref(false);
const error = ref('');
const seatCategoriesLoading = ref(false);
const successMessage = ref('');
const showCreateForm = ref(false);
const editingConcert = ref<Concert | null>(null);
const saving = ref(false);
const saveError = ref('');
const posterUploading = ref(false);
const pendingScheme = ref<HallScheme | null>(null);
const showCreateSeatsForm = ref(false);
const selectedConcertForSeats = ref<Concert | null>(null);
const seatCategories = ref<SeatCategorySummary[]>([]);

// Функция загрузки категорий мест
const loadSeatCategories = async () => {
  seatCategoriesLoading.value = true;
  try {
    const categories = await fetchSeatCategories();
    seatCategories.value = categories.map(cat => ({
      ...cat,
      priceCents: typeof cat.priceCents === 'number' ? cat.priceCents : (cat.priceCents != null ? Number(cat.priceCents) : 0)
    }));
  } catch (err: any) {
    console.error('Error loading seat categories:', err);
    // Не показываем ошибку, просто оставляем пустым
  } finally {
    seatCategoriesLoading.value = false;
  }
};

const seatsForm = ref<BulkCreateSeatsRequest>({
  concertId: 0,
  categoryId: 0,
  tables: [],
  danceFloor: undefined
});
const showDanceFloor = ref(false);
const danceFloorCapacity = ref(250);
const creatingSeats = ref(false);
const createSeatsError = ref('');
const existingSeats = ref<Seat[]>([]);
const existingSeatsLoading = ref(false);
const showExistingSeats = ref(true);
const deletingSeats = ref<Record<number, boolean>>({});
const deletingCategory = ref<string | null>(null);
const expandedCategories = ref<Record<string, boolean>>({});

interface SeatGroup {
  categoryName: string;
  priceCents: number;
  seats: Seat[];
  available: number;
  sold: number;
}

const seatsGroupedByCategory = computed<SeatGroup[]>(() => {
  const groups: Record<string, SeatGroup> = {};
  for (const seat of existingSeats.value) {
    const key = seat.categoryName || 'Без категории';
    if (!groups[key]) {
      groups[key] = {
        categoryName: key,
        priceCents: seat.priceCents,
        seats: [],
        available: 0,
        sold: 0
      };
    }
    groups[key].seats.push(seat);
    if (seat.status === 'AVAILABLE') groups[key].available++;
    if (seat.status === 'SOLD') groups[key].sold++;
  }
  for (const group of Object.values(groups)) {
    group.seats.sort((a, b) => a.tableNumber - b.tableNumber || a.chairNumber - b.chairNumber);
  }
  return Object.values(groups).sort((a, b) => a.categoryName.localeCompare(b.categoryName));
});

const toggleCategoryExpanded = (categoryName: string) => {
  expandedCategories.value = {
    ...expandedCategories.value,
    [categoryName]: !expandedCategories.value[categoryName]
  };
};

const deleteCategory = async (categoryName: string) => {
  const group = seatsGroupedByCategory.value.find((g) => g.categoryName === categoryName);
  if (!group) return;
  
  if (group.sold > 0) {
    createSeatsError.value = 'Нельзя удалить категорию с проданными местами';
    return;
  }
  
  const deletableSeats = group.seats.filter((s) => s.status !== 'SOLD');
  if (deletableSeats.length === 0) return;
  
  if (!confirm(`Удалить все ${deletableSeats.length} мест категории "${categoryName}"? Это действие нельзя отменить.`)) {
    return;
  }
  
  deletingCategory.value = categoryName;
  createSeatsError.value = '';
  
  try {
    for (const seat of deletableSeats) {
      await deleteSeat(seat.id);
    }
    successMessage.value = `Удалено ${deletableSeats.length} мест категории "${categoryName}"`;
    if (selectedConcertForSeats.value) {
      await loadExistingSeats(selectedConcertForSeats.value.id);
    }
    setTimeout(() => {
      successMessage.value = '';
    }, 3000);
  } catch (err: any) {
    createSeatsError.value = err.response?.data?.error || err.message || 'Не удалось удалить места';
  } finally {
    deletingCategory.value = null;
  }
};
const categoryToAdd = ref<number | ''>('');
const restaurantTables = ref(true);
const bulkTablesCount = ref<number | null>(null);
const bulkChairsPerTable = ref<number | null>(null);
const simpleSeatsSelection = ref<Array<{
  categoryId: number;
  categoryName: string;
  priceCents: number;
  quantity: number;
  tablesCount: number;
  chairsPerTable: number;
}>>([]);

const nextRestaurantTable = computed(() => {
  const max = existingSeats.value.reduce(
    (highest, seat) => (seat.tableNumber > highest ? seat.tableNumber : highest),
    0
  );
  return max + 1;
});

const restaurantBatchSummary = computed(() => {
  const tables = bulkTablesCount.value || 0;
  const chairs = bulkChairsPerTable.value || 0;
  const categories = simpleSeatsSelection.value.length;
  if (tables < 1 || chairs < 1 || categories < 1) return '';
  const totalTables = tables * categories;
  const seats = totalTables * chairs;
  const first = nextRestaurantTable.value;
  const last = first + totalTables - 1;
  return `Будет добавлено ${totalTables} столов, ${seats} мест: стол ${first} место 1 … стол ${last} место ${chairs}. Каждые ${chairs} билетов переходят на следующий стол.`;
});

const availableCategoriesToAdd = computed(() =>
  seatCategories.value.filter(
    (cat) => !simpleSeatsSelection.value.some((s) => s.categoryId === cat.id)
  )
);

const hasSimpleSeatsSelection = computed(() =>
  restaurantTables.value
    ? (bulkTablesCount.value ?? 0) > 0
      && (bulkChairsPerTable.value ?? 0) > 0
      && simpleSeatsSelection.value.length > 0
    : simpleSeatsSelection.value.some((item) => item.quantity > 0)
);

const addSimpleCategory = () => {
  if (!categoryToAdd.value) return;
  const cat = seatCategories.value.find((c) => c.id === categoryToAdd.value);
  if (cat) {
    simpleSeatsSelection.value = [
      ...simpleSeatsSelection.value,
      {
        categoryId: cat.id,
        categoryName: cat.name,
        priceCents: cat.priceCents ?? 0,
        quantity: 0,
        tablesCount: bulkTablesCount.value || 0,
        chairsPerTable: bulkChairsPerTable.value || 0
      }
    ];
    categoryToAdd.value = '';
  }
};

const removeSimpleCategory = (categoryId: number) => {
  simpleSeatsSelection.value = simpleSeatsSelection.value.filter(
    (s) => s.categoryId !== categoryId
  );
};

const concertForm = ref<CreateConcertRequest & { id?: number }>({
  title: '',
  slug: '',
  description: '',
  concertDate: '',
  eventStartTime: '',
  guestStartTime: '',
  venue: '',
  city: '',
  venueId: null,
  venueLat: null,
  venueLon: null,
  currency: 'RUB',
  ageRestriction: '',
  eventType: '',
  posterUrl: '',
  salesSchemeUrl: '',
  simpleMode: false,
  telegramManagerChatIds: ''
});

const loadConcerts = async () => {
  loading.value = true;
  error.value = '';
  
  // Проверяем наличие токена
  const token = localStorage.getItem('ticketing-token');
  if (!token) {
    error.value = 'Требуется авторизация. Пожалуйста, войдите в систему.';
    loading.value = false;
    return;
  }
  
  try {
    concerts.value = await fetchAllConcerts();
  } catch (err: any) {
    console.error('Error loading concerts:', err);
    console.error('Response status:', err.response?.status);
    console.error('Response data:', err.response?.data);
    
    if (err.response?.status === 403) {
      error.value = 'Доступ запрещен. Для управления концертами требуется роль ADMIN или MANAGER. ' +
                    'Текущий пользователь не имеет необходимых прав. Обратитесь к администратору для получения доступа.';
    } else if (err.response?.status === 401) {
      error.value = 'Сессия истекла. Пожалуйста, войдите в систему снова.';
      // Очищаем токен и перенаправляем на страницу входа
      localStorage.removeItem('ticketing-token');
      setTimeout(() => {
        window.location.href = '/admin';
      }, 2000);
    } else {
      error.value = err.response?.data?.error || err.message || 'Не удалось загрузить концерты';
    }
  } finally {
    loading.value = false;
  }
};

const applyVenue = (venue: Venue | null) => {
  if (!venue) {
    concertForm.value.venueId = null;
    return;
  }
  Object.assign(concertForm.value, applyVenueToPlace(venue));
};

const editConcert = (concert: Concert) => {
  editingConcert.value = concert;
  concertForm.value = {
    title: concert.title,
    slug: concert.slug,
    description: concert.description || '',
    concertDate: toLocalInput(concert.concertDate),
    eventStartTime: toLocalInput(concert.eventStartTime),
    guestStartTime: toLocalInput(concert.guestStartTime),
    venue: concert.venue || '',
    city: concert.city || '',
    venueId: concert.venueId ?? null,
    venueLat: concert.venueLat ?? null,
    venueLon: concert.venueLon ?? null,
    currency: concert.currency || 'RUB',
    ageRestriction: concert.ageRestriction || '',
    eventType: concert.eventType || '',
    posterUrl: concert.posterUrl || '',
    salesSchemeUrl: concert.salesSchemeUrl || '',
    simpleMode: concert.simpleMode || false,
    telegramManagerChatIds: concert.telegramManagerChatIds || '',
    id: concert.id
  };
  pendingScheme.value = null;
  showCreateForm.value = true;
  publishEventTitle(concert.title);
};

const cancelEdit = () => {
  if (isNewPage.value) {
    void router.push('/admin/concerts');
    return;
  }
  if (isDetailPage.value && editingConcert.value) {
    const current = editingConcert.value;
    editConcert(current);
    saveError.value = '';
    return;
  }
  showCreateForm.value = false;
  editingConcert.value = null;
  pendingScheme.value = null;
  concertForm.value = {
    title: '',
    slug: '',
    description: '',
    concertDate: '',
    eventStartTime: '',
    guestStartTime: '',
    venue: '',
    city: '',
    venueId: null as number | null,
    venueLat: null as number | null,
    venueLon: null as number | null,
    currency: 'RUB',
    ageRestriction: '',
    eventType: '',
    posterUrl: '',
    salesSchemeUrl: '',
    simpleMode: false,
    telegramManagerChatIds: ''
  };
  saveError.value = '';
  successMessage.value = '';
};

const transliteration: Record<string, string> = {
  а: 'a', б: 'b', в: 'v', г: 'g', д: 'd', е: 'e', ё: 'e', ж: 'zh', з: 'z', и: 'i', й: 'y',
  к: 'k', л: 'l', м: 'm', н: 'n', о: 'o', п: 'p', р: 'r', с: 's', т: 't', у: 'u', ф: 'f',
  х: 'h', ц: 'ts', ч: 'ch', ш: 'sh', щ: 'sch', ъ: '', ы: 'y', ь: '', э: 'e', ю: 'yu', я: 'ya'
};

const generateSlug = (title: string) => {
  return title
    .toLowerCase()
    .split('')
    .map((char) => (char in transliteration ? transliteration[char] : char))
    .join('')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
};

const handleTitleChange = () => {
  if (!editingConcert.value && !concertForm.value.slug) {
    concertForm.value.slug = generateSlug(concertForm.value.title);
  }
};

const handlePosterUpload = async (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  if (!file) return;
  
  posterUploading.value = true;
  saveError.value = '';
  try {
    const url = await uploadPoster(file);
    concertForm.value.posterUrl = url;
    successMessage.value = 'Афиша успешно загружена';
    setTimeout(() => successMessage.value = '', 3000);
  } catch (err: any) {
    saveError.value = 'Не удалось загрузить афишу: ' + (err.response?.data?.error || err.message);
  } finally {
    posterUploading.value = false;
    input.value = '';
  }
};

const saveConcert = async () => {
  if (!concertForm.value.title || !concertForm.value.slug) {
    saveError.value = 'Название и адрес страницы обязательны';
    if (isDetailPage.value && activeTab.value !== 'settings' && concertForm.value.title) selectTab('settings');
    else if (isDetailPage.value && !concertForm.value.title) selectTab('description');
    return;
  }
  if (!/^[a-z0-9-]+$/.test(concertForm.value.slug)) {
    saveError.value = 'В адресе страницы можно использовать только латинские буквы, цифры и дефисы';
    if (isDetailPage.value) selectTab('settings');
    return;
  }
  if (!concertForm.value.concertDate) {
    saveError.value = 'Укажите дату и время мероприятия';
    if (isDetailPage.value) selectTab('description');
    return;
  }

  let createdId: number | null = null;
  
  saving.value = true;
  saveError.value = '';
  successMessage.value = '';
  
  try {
    if (editingConcert.value) {
      const updateData: UpdateConcertRequest = {
        title: concertForm.value.title,
        slug: concertForm.value.slug,
        description: concertForm.value.description || null,
        concertDate: concertForm.value.concertDate ? new Date(concertForm.value.concertDate).toISOString() : null,
        eventStartTime: concertForm.value.eventStartTime ? new Date(concertForm.value.eventStartTime).toISOString() : null,
        guestStartTime: concertForm.value.guestStartTime ? new Date(concertForm.value.guestStartTime).toISOString() : null,
        venue: concertForm.value.venue || null,
        city: concertForm.value.city || null,
        venueId: concertForm.value.venueId && concertForm.value.venueId > 0 ? concertForm.value.venueId : 0,
        venueLat: concertForm.value.venueLat ?? null,
        venueLon: concertForm.value.venueLon ?? null,
        currency: concertForm.value.currency || null,
        ageRestriction: concertForm.value.ageRestriction || null,
        eventType: concertForm.value.eventType || null,
        posterUrl: concertForm.value.posterUrl || null,
        salesSchemeUrl: concertForm.value.salesSchemeUrl ?? '',
        simpleMode: concertForm.value.simpleMode || false,
        telegramManagerChatIds: concertForm.value.telegramManagerChatIds || null
      };
      await updateConcert(editingConcert.value.id, updateData);
      if (pendingScheme.value && !concertForm.value.simpleMode) {
        await assignConcertScheme(editingConcert.value.id, pendingScheme.value.id);
      }
      successMessage.value = 'Изменения сохранены';
    } else {
      const createData: CreateConcertRequest = {
        title: concertForm.value.title,
        slug: concertForm.value.slug,
        description: concertForm.value.description || null,
        concertDate: new Date(concertForm.value.concertDate).toISOString(),
        eventStartTime: concertForm.value.eventStartTime ? new Date(concertForm.value.eventStartTime).toISOString() : null,
        guestStartTime: concertForm.value.guestStartTime ? new Date(concertForm.value.guestStartTime).toISOString() : null,
        venue: concertForm.value.venue || null,
        city: concertForm.value.city || null,
        venueId: concertForm.value.venueId && concertForm.value.venueId > 0 ? concertForm.value.venueId : 0,
        venueLat: concertForm.value.venueLat ?? null,
        venueLon: concertForm.value.venueLon ?? null,
        currency: concertForm.value.currency || null,
        ageRestriction: concertForm.value.ageRestriction || null,
        eventType: concertForm.value.eventType || null,
        posterUrl: concertForm.value.posterUrl || null,
        salesSchemeUrl: concertForm.value.salesSchemeUrl || null,
        simpleMode: concertForm.value.simpleMode || false,
        telegramManagerChatIds: concertForm.value.telegramManagerChatIds || null,
        organizerId: organizerPreview.value?.id || null
      };
      const created = await createConcert(createData);
      createdId = created.id;
      rememberPreviewEvent(created.id);
      if (pendingScheme.value && !concertForm.value.simpleMode) {
        await assignConcertScheme(created.id, pendingScheme.value.id);
      }
      successMessage.value = 'Мероприятие создано. Теперь можно настроить места и цены.';
    }
    
    await loadConcerts();
    if (createdId) {
      await router.push(`/admin/concerts/${createdId}`);
      return;
    }
    const saved = editingConcert.value && concerts.value.find((concert) => concert.id === editingConcert.value?.id);
    if (saved) {
      editConcert(saved);
      if (activeTab.value === 'seats') await openCreateSeatsForm(saved);
      overviewSeats.value = await fetchSeats(saved.id, selectedSeatSessionId.value || undefined).catch(() => overviewSeats.value);
    } else {
      cancelEdit();
    }
    
    setTimeout(() => {
      successMessage.value = '';
    }, 5000);
  } catch (err: any) {
    console.error('Error saving concert:', err);
    const errorMessage = err.response?.data?.error || err.response?.data?.message || err.message || 'Не удалось сохранить концерт';
    saveError.value = errorMessage;
  } finally {
    saving.value = false;
  }
};

const toggleConcertPublished = async (concert: Concert) => {
  const hide = concert.published !== false;
  const question = hide
    ? 'Скрыть мероприятие с сайта? Билеты и история останутся.'
    : 'Снова показать мероприятие на сайте?';
  if (!confirm(question)) {
    return;
  }
  try {
    publicationSaving.value = true;
    await updateConcert(concert.id, { published: !hide });
    successMessage.value = hide ? 'Мероприятие скрыто с сайта' : 'Мероприятие снова на сайте';
    await loadConcerts();
    const refreshed = concerts.value.find((item) => item.id === concert.id);
    if (refreshed && editingConcert.value?.id === concert.id) {
      editingConcert.value = refreshed;
    }
    if (refreshed && selectedConcertForSeats.value?.id === concert.id) {
      selectedConcertForSeats.value = refreshed;
    }
    setTimeout(() => {
      successMessage.value = '';
    }, 3000);
  } catch (err: any) {
    error.value = err.response?.data?.error || err.message || 'Не удалось изменить видимость';
  } finally {
    publicationSaving.value = false;
  }
};

const deleteConcertHandler = async (id: number) => {
  if (!confirm('Удалить это мероприятие? Это действие нельзя отменить.')) {
    return;
  }
  
  try {
    await deleteConcert(id);
    await router.push('/admin/concerts');
    return;
    setTimeout(() => {
      successMessage.value = '';
    }, 3000);
  } catch (err: any) {
    console.error('Error deleting concert:', err);
    error.value = err.response?.data?.error || err.message || 'Не удалось удалить концерт';
  }
};

const formatDate = (date: Date) => {
  return new Intl.DateTimeFormat('ru-RU', {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit'
  }).format(date);
};

const formatPrice = (cents: number | null | undefined) => {
  if (cents == null || cents === undefined || isNaN(Number(cents)) || cents < 0) {
    return '';
  }
  return new Intl.NumberFormat('ru-RU', {
    style: 'currency',
    currency: 'RUB'
  }).format(Number(cents) / 100);
};

const toggleDanceFloor = () => {
  showDanceFloor.value = !showDanceFloor.value;
  if (!showDanceFloor.value) {
    seatsForm.value.danceFloor = undefined;
    danceFloorCapacity.value = 250;
  }
};

const loadExistingSeats = async (concertId: number) => {
  existingSeatsLoading.value = true;
  try {
    if (editingConcert.value) {
      const loaded = await loadAdminSessions(editingConcert.value);
      seatSessions.value = loaded.sessions;
      if (!selectedSeatSessionId.value || !loaded.sessions.some((session) => session.id === selectedSeatSessionId.value)) {
        selectedSeatSessionId.value = loaded.sessions[0]?.id || null;
      }
    }
    existingSeats.value = await fetchSeats(concertId, selectedSeatSessionId.value || undefined);
  } catch (err: any) {
    console.error('Error loading existing seats:', err);
    existingSeats.value = [];
  } finally {
    existingSeatsLoading.value = false;
  }
};

const reloadSeatsForSession = async () => {
  if (selectedConcertForSeats.value) {
    pricingKey.value += 1;
    await loadExistingSeats(selectedConcertForSeats.value.id);
  }
};

const handleDeleteSeat = async (seat: Seat) => {
  if (!confirm(`Вы уверены, что хотите удалить место ${seat.tableNumber === 0 ? 'Танцпол' : 'Стол ' + seat.tableNumber} №${seat.chairNumber}? Это действие нельзя отменить.`)) {
    return;
  }

  deletingSeats.value[seat.id] = true;
  try {
    await deleteSeat(seat.id);

    // Обновляем список мест
    if (selectedConcertForSeats.value) {
      await loadExistingSeats(selectedConcertForSeats.value.id);
    }

    successMessage.value = 'Место успешно удалено';
    setTimeout(() => {
      successMessage.value = '';
    }, 3000);
  } catch (err: any) {
    console.error('Error deleting seat:', err);
    createSeatsError.value = err.response?.data?.error || err.message || 'Не удалось удалить место';
  } finally {
    deletingSeats.value[seat.id] = false;
  }
};

const openCreateSeatsForm = async (concert: Concert) => {
  selectedConcertForSeats.value = concert;
  showCreateSeatsForm.value = true;
  createSeatsError.value = '';
  showDanceFloor.value = false;
  danceFloorCapacity.value = 250;
  showExistingSeats.value = true;
  deletingSeats.value = {};
  deletingCategory.value = null;
  expandedCategories.value = {};
  categoryToAdd.value = '';
  restaurantTables.value = true;
  bulkTablesCount.value = null;
  bulkChairsPerTable.value = null;
  simpleSeatsSelection.value = [];
  seatsForm.value = {
    concertId: concert.id,
    categoryId: 0,
    tables: [{ tableNumber: 1, chairsCount: 6 }],
    danceFloor: undefined
  };

  // Загружаем существующие места
  await loadExistingSeats(concert.id);

  // Загружаем категории, если они еще не загружены
  if (seatCategories.value.length === 0) {
    await loadSeatCategories();
  }
};

const addTablesInBulk = () => {
  const tables = bulkTablesCount.value || 0;
  const chairs = bulkChairsPerTable.value || 0;
  if (tables < 1 || chairs < 1) {
    createSeatsError.value = 'Введите количество столов и стульев';
    return;
  }
  createSeatsError.value = '';
  const untouchedDefault =
    seatsForm.value.tables.length === 1
    && seatsForm.value.tables[0].tableNumber === 1
    && seatsForm.value.tables[0].chairsCount === 6;
  if (untouchedDefault) {
    seatsForm.value.tables = [];
  }
  const start = seatsForm.value.tables.reduce((max, table) => Math.max(max, table.tableNumber || 0), 0) + 1;
  for (let offset = 0; offset < tables; offset += 1) {
    seatsForm.value.tables.push({ tableNumber: start + offset, chairsCount: chairs });
  }
};

const cancelCreateSeats = () => {
  showCreateSeatsForm.value = false;
  selectedConcertForSeats.value = null;
  createSeatsError.value = '';
  showDanceFloor.value = false;
  danceFloorCapacity.value = 250;
};

const createSimpleSeats = async () => {
  const concertId = selectedConcertForSeats.value!.id;

  if (restaurantTables.value) {
    const tablesCount = bulkTablesCount.value || 0;
    const chairsPerTable = bulkChairsPerTable.value || 0;
    const rows = simpleSeatsSelection.value;
    if (rows.length === 0 || tablesCount < 1 || chairsPerTable < 1) {
      createSeatsError.value = 'Введите количество столов и стульев и добавьте категорию';
      return;
    }
    creatingSeats.value = true;
    createSeatsError.value = '';
    try {
      let totalCreated = 0;
      let firstTable = 0;
      let lastTable = 0;
      let chairs = 0;
      for (const row of rows) {
        const result = await addRestaurantTables({
          concertId,
          categoryId: row.categoryId,
          tablesCount,
          chairsPerTable
        });
        totalCreated += result.created;
        if (firstTable === 0) firstTable = result.firstTable;
        lastTable = result.lastTable;
        chairs = result.chairsPerTable;
      }
      successMessage.value = `Добавлено ${totalCreated} мест: стол ${firstTable} место 1 … стол ${lastTable} место ${chairs}`;
      await loadExistingSeats(concertId);
      simpleSeatsSelection.value = [];
      setTimeout(() => {
        successMessage.value = '';
      }, 5000);
    } catch (err: any) {
      console.error('Error creating restaurant tables:', err);
      createSeatsError.value = err.response?.data?.error || err.response?.data?.message || err.message || 'Не удалось создать столы';
    } finally {
      creatingSeats.value = false;
    }
    return;
  }

  const categories = simpleSeatsSelection.value
    .filter((item) => item.quantity > 0)
    .map((item) => ({
      categoryId: item.categoryId,
      quantity: item.quantity
    }));

  if (categories.length === 0) {
    createSeatsError.value = 'Укажите количество мест хотя бы для одной категории';
    return;
  }

  creatingSeats.value = true;
  createSeatsError.value = '';

  try {
    let totalCreated = 0;
    // Add each category separately without removing existing seats
    for (const cat of categories) {
      const result = await addCategorySeats({
        concertId,
        categoryId: cat.categoryId,
        quantity: cat.quantity
      });
      totalCreated += result.created;
    }
    successMessage.value = `Успешно создано ${totalCreated} мест`;

    if (selectedConcertForSeats.value) {
      await loadExistingSeats(selectedConcertForSeats.value.id);
    }

    simpleSeatsSelection.value = [];

    setTimeout(() => {
      successMessage.value = '';
    }, 5000);
  } catch (err: any) {
    console.error('Error creating simple seats:', err);
    createSeatsError.value = err.response?.data?.error || err.message || 'Не удалось создать места';
  } finally {
    creatingSeats.value = false;
  }
};

const createDanceFloorOnly = async () => {
  if (!seatsForm.value.categoryId) {
    createSeatsError.value = 'Выберите категорию мест';
    return;
  }

  if (!danceFloorCapacity.value || danceFloorCapacity.value < 1) {
    createSeatsError.value = 'Укажите количество мест на танцполе';
    return;
  }

  creatingSeats.value = true;
  createSeatsError.value = '';

  try {
    // Создаем только танцпол
    const requestData: BulkCreateSeatsRequest = {
      concertId: seatsForm.value.concertId,
      sessionId: selectedSeatSessionId.value,
      categoryId: seatsForm.value.categoryId,
      tables: [{
        tableNumber: 0,
        chairsCount: danceFloorCapacity.value
      }]
    };

    const result = await bulkCreateSeats(requestData);
    successMessage.value = `Успешно создано ${result.created} мест для танцпола`;

    // Перезагружаем существующие места
    if (selectedConcertForSeats.value) {
      await loadExistingSeats(selectedConcertForSeats.value.id);
    }

    setTimeout(() => {
      successMessage.value = '';
    }, 5000);
  } catch (err: any) {
    console.error('Error creating dance floor seats:', err);
    createSeatsError.value = err.response?.data?.error || err.message || 'Не удалось создать места для танцпола';
  } finally {
    creatingSeats.value = false;
  }
};

const applySchemeConfiguration = (payload: { tables: { tableNumber: number; chairsCount: number }[]; danceFloorCapacity: number | null }) => {
  seatsForm.value.tables = payload.tables.map((table) => ({ ...table }));
  if (payload.danceFloorCapacity && payload.danceFloorCapacity > 0) {
    showDanceFloor.value = true;
    danceFloorCapacity.value = payload.danceFloorCapacity;
  } else {
    showDanceFloor.value = false;
  }
};

const reloadSeatsAfterScheme = async () => {
  if (selectedConcertForSeats.value) {
    await loadExistingSeats(selectedConcertForSeats.value.id);
  }
};

const createSeatsForConcert = async () => {
  if (!seatsForm.value.categoryId) {
    createSeatsError.value = 'Выберите категорию мест';
    return;
  }

  if (seatsForm.value.tables.length === 0 && !showDanceFloor.value) {
    createSeatsError.value = 'Добавьте хотя бы один стол или включите танцпол';
    return;
  }

  if (showDanceFloor.value) {
    // Проверка не нужна - все круги с data-table="0" автоматически считаются танцполом
    if (!danceFloorCapacity.value || danceFloorCapacity.value < 1) {
      createSeatsError.value = 'Укажите количество мест на танцполе';
      return;
    }
  }

  creatingSeats.value = true;
  createSeatsError.value = '';

  try {
    // Подготавливаем данные для отправки
    const requestData: BulkCreateSeatsRequest = {
      concertId: seatsForm.value.concertId,
      sessionId: selectedSeatSessionId.value,
      categoryId: seatsForm.value.categoryId,
      tables: [...seatsForm.value.tables]
    };

    // Если танцпол включен, добавляем его как стол с номером 0
    if (showDanceFloor.value && danceFloorCapacity.value > 0) {
      requestData.tables.push({
        tableNumber: 0,
        chairsCount: danceFloorCapacity.value
      });
    }

    const result = await bulkCreateSeats(requestData);
    successMessage.value = `Успешно создано ${result.created} мест`;

    // Перезагружаем существующие места
    if (selectedConcertForSeats.value) {
      await loadExistingSeats(selectedConcertForSeats.value.id);
    }

    setTimeout(() => {
      successMessage.value = '';
    }, 5000);
  } catch (err: any) {
    console.error('Error creating seats:', err);
    createSeatsError.value = err.response?.data?.error || err.message || 'Не удалось создать места';
  } finally {
    creatingSeats.value = false;
  }
};

const eventStatus = computed(() => {
  const event = editingConcert.value;
  if (event?.published === false) return { key: 'hidden', label: 'Скрыто с сайта', icon: 'bi bi-eye-slash' };
  if (event?.concertDate) {
    const start = new Date();
    start.setHours(0, 0, 0, 0);
    if (new Date(event.concertDate).getTime() < start.getTime()) {
      return { key: 'past', label: 'Прошло', icon: 'bi bi-check2' };
    }
  }
  return { key: 'live', label: 'На сайте', icon: 'bi bi-broadcast' };
});

const seatStats = computed(() => {
  const seats = overviewSeats.value;
  const sold = seats.filter((seat) => seat.status === 'SOLD');
  return {
    capacity: seats.filter((seat) => seat.status !== 'BLOCKED').length,
    sold: sold.length,
    held: seats.filter((seat) => seat.status === 'HELD').length,
    available: seats.filter((seat) => seat.status === 'AVAILABLE').length,
    blocked: seats.filter((seat) => seat.status === 'BLOCKED').length,
    revenue: sold.reduce((sum, seat) => sum + (seat.priceCents || 0), 0)
  };
});

const percentOf = (value: number) => {
  const total = overviewSeats.value.length;
  return total ? (value / total) * 100 : 0;
};
const soldPercent = computed(() => Math.round(percentOf(seatStats.value.sold)));

const categoryStats = computed(() => {
  const groups = new Map<string, { name: string; color: string; total: number; sold: number; prices: Set<number> }>();
  for (const seat of overviewSeats.value) {
    const name = seat.categoryName || 'Без категории';
    const group = groups.get(name) || { name, color: seat.categoryColorHex || '', total: 0, sold: 0, prices: new Set<number>() };
    group.total += 1;
    if (seat.status === 'SOLD') group.sold += 1;
    if (seat.priceCents != null) group.prices.add(seat.priceCents);
    groups.set(name, group);
  }
  return Array.from(groups.values())
    .sort((a, b) => a.name.localeCompare(b.name, 'ru'))
    .map((group) => {
      const prices = Array.from(group.prices).sort((a, b) => a - b);
      const priceLabel = prices.length === 0
        ? ''
        : prices.length === 1
          ? formatPrice(prices[0])
          : `${formatPrice(prices[0])} – ${formatPrice(prices[prices.length - 1])}`;
      return { ...group, priceLabel };
    });
});

const readiness = computed(() => {
  const event = editingConcert.value;
  const schemeReady = !!event?.simpleMode || !!event?.salesSchemeUrl;
  return [
    {
      label: 'Описание',
      hint: event?.description ? 'Текст для покупателей заполнен' : 'Добавьте описание мероприятия',
      done: !!event?.description?.trim(),
      tab: 'description' as EventTab
    },
    {
      label: 'Афиша',
      hint: event?.posterUrl ? 'Афиша загружена' : 'Загрузите изображение афиши',
      done: !!event?.posterUrl,
      tab: 'description' as EventTab
    },
    {
      label: 'Дата и площадка',
      hint: event?.concertDate && event?.venue ? 'Дата и место указаны' : 'Укажите дату и место проведения',
      done: !!event?.concertDate && !!event?.venue,
      tab: 'description' as EventTab
    },
    {
      label: event?.simpleMode ? 'Продажа по категориям' : 'Схема зала',
      hint: schemeReady ? (event?.simpleMode ? 'Билеты продаются без схемы' : 'Схема выбрана') : 'Выберите схему зала',
      done: schemeReady,
      tab: 'seats' as EventTab
    },
    {
      label: 'Места и цены',
      hint: overviewSeats.value.length ? `${overviewSeats.value.length} мест создано` : 'Создайте места для продажи',
      done: overviewSeats.value.length > 0,
      tab: 'seats' as EventTab
    },
    {
      label: 'Публикация',
      hint: event?.published === false ? 'Мероприятие скрыто с сайта' : 'Мероприятие видно покупателям',
      done: event?.published !== false,
      tab: 'settings' as EventTab
    }
  ];
});
const readyCount = computed(() => readiness.value.filter((item) => item.done).length);

const openRouteEvent = async () => {
  if (isNewPage.value) {
    editingConcert.value = null;
    pendingScheme.value = null;
    concertForm.value = {
      title: '',
      slug: '',
      description: '',
      concertDate: '',
      eventStartTime: '',
      guestStartTime: '',
      venue: '',
      city: '',
      venueId: null,
      venueLat: null,
      venueLon: null,
      currency: 'RUB',
      ageRestriction: '',
      eventType: '',
      posterUrl: '',
      salesSchemeUrl: '',
      simpleMode: false,
      telegramManagerChatIds: ''
    };
    showCreateForm.value = true;
    publishEventTitle('');
    return;
  }
  if (!isDetailPage.value) return;
  const id = Number(route.params.id);
  if (organizerPreview.value && !previewHasEvent(id)) {
    await router.replace('/admin/concerts');
    return;
  }
  const concert = concerts.value.find((item) => item.id === id);
  if (!concert) {
    editingConcert.value = null;
    publishEventTitle('');
    return;
  }
  editConcert(concert);
  overviewSeats.value = [];
  await openCreateSeatsForm(concert);
  overviewSeats.value = existingSeats.value;
};

watch(
  () => [route.meta.eventPage, route.params.id],
  async (current, previous) => {
    if (previous && current[0] === previous[0] && current[1] === previous[1]) return;
    if (!concerts.value.length && !loading.value) return;
    successMessage.value = '';
    await openRouteEvent();
  }
);

watch(activeTab, async (tab) => {
  if (tab === 'seats' && editingConcert.value && selectedConcertForSeats.value?.id !== editingConcert.value.id) {
    await openCreateSeatsForm(editingConcert.value);
  }
  if (editingConcert.value && tab === 'overview') {
    overviewSeats.value = await fetchSeats(editingConcert.value.id, selectedSeatSessionId.value || undefined).catch(() => overviewSeats.value);
  }
});

watch(existingSeats, (seats) => {
  if (selectedConcertForSeats.value && editingConcert.value && selectedConcertForSeats.value.id === editingConcert.value.id) {
    overviewSeats.value = seats;
  }
});

onMounted(async () => {
  // Проверяем наличие токена перед загрузкой
  const token = localStorage.getItem('ticketing-token');
  if (!token) {
    error.value = 'Требуется авторизация. Пожалуйста, войдите в систему через /admin';
    return;
  }
  await loadConcerts();
  loadSeatCategories(); // Загружаем категории при монтировании
  await openRouteEvent();
});
</script>

<style scoped>
.concerts-management {
  --lime: #dbff06;
  --ink: #0b0b0b;
  min-height: 100%;
  padding: 4px 8px 32px;
  background-color: transparent;
  color: #141414;
}

.concerts-management > .container-fluid {
  padding-left: 24px;
  padding-right: 24px;
}

.event-back {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
  color: #5f635c;
  font-size: 0.88rem;
  font-weight: 600;
  text-decoration: none;
}

.event-back:hover {
  color: #000;
}

.event-header {
  display: flex;
  align-items: center;
  gap: 22px;
  margin-bottom: 22px;
  padding: 22px 24px;
  border-radius: 22px;
  background: var(--ink);
  color: #fff;
}

.event-header h1 {
  margin: 6px 0 8px;
  font-size: clamp(1.45rem, 2.4vw, 2rem);
  font-weight: 700;
  letter-spacing: -0.02em;
  color: #fff;
}

.event-header > div > p,
.event-header__eyebrow {
  margin: 0;
  color: #c7c9c2;
}

.event-header__eyebrow {
  color: var(--lime) !important;
  font-size: 0.76rem;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.event-header__poster {
  width: 92px;
  height: 116px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: #242424 center / cover no-repeat;
  color: #777;
  font-size: 1.6rem;
}

.event-header__info {
  flex: 1;
  min-width: 0;
}

.event-header__status-row,
.event-header__meta,
.event-header__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 16px;
}

.event-header__type {
  padding: 2px 9px;
  border: 1px solid #3a3a3a;
  border-radius: 999px;
  color: #d7d9d2;
  font-size: 0.76rem;
}

.event-header__meta {
  color: #c9cbc4;
  font-size: 0.9rem;
}

.event-header__meta i {
  margin-right: 6px;
  color: var(--lime);
}

.event-status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 0.76rem;
  font-weight: 700;
}

.event-status--live {
  background: var(--lime);
  color: #000;
}

.event-status--past {
  background: #333;
  color: #ddd;
}

.event-status--hidden {
  background: #5a4210;
  color: #ffd98a;
}

.event-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  min-height: 42px;
  padding: 0 16px;
  border: 1px solid transparent;
  border-radius: 12px;
  font-size: 0.9rem;
  font-weight: 600;
  white-space: nowrap;
  text-decoration: none;
  transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
}

.event-btn--primary {
  background: var(--lime);
  color: #000;
}

.event-btn--primary:hover {
  background: #fff;
  color: #000;
}

.event-btn--ghost {
  border-color: #444;
  background: transparent;
  color: #fff;
}

.event-btn--ghost:hover {
  border-color: var(--lime);
  background: var(--lime);
  color: #000;
}

.event-btn--danger {
  border-color: #e4b5b0;
  background: #fff;
  color: #b42318;
}

.event-btn--danger:hover {
  background: #b42318;
  border-color: #b42318;
  color: #fff;
}

.event-form .event-btn--primary,
.event-not-found .event-btn--primary {
  background: #0b0b0b;
  color: #fff;
}

.event-form .event-btn--primary:hover:not(:disabled),
.event-not-found .event-btn--primary:hover {
  background: var(--lime);
  color: #000;
}

.event-btn--on-light {
  border-color: #dedfd9;
  background: #fff;
  color: #141414;
}

.event-btn--on-light:hover:not(:disabled) {
  border-color: var(--lime);
  background: var(--lime);
  color: #000;
}

.event-btn--small {
  min-height: 36px;
  padding: 0 12px;
}

.event-chip {
  display: inline-flex;
  align-items: center;
  margin-left: 8px;
  padding: 3px 10px;
  border-radius: 999px;
  background: #eef0e8;
  color: #333;
  font-size: 0.76rem;
  font-weight: 700;
}

.event-alert {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
  padding: 14px 16px;
  border-radius: 14px;
}

.event-alert p {
  margin: 4px 0 0;
}

.event-alert--error {
  background: #fff4f3;
  color: #9f231b;
}

.event-alert--ok {
  background: #eef8d8;
  color: #24510d;
}

.event-alert__hint {
  color: inherit;
  font-size: 0.86rem;
}

.event-alert__close {
  border: 0;
  background: transparent;
  color: inherit;
}

.sessions-pick {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-top: 10px;
  font-size: 0.82rem;
  font-weight: 600;
}

.sessions-pick select {
  min-height: 40px;
  padding: 0 10px;
  border: 1px solid #dedfd9;
  border-radius: 12px;
  font-weight: 400;
}

.event-tabs {
  display: flex;
  gap: 4px;
  margin-bottom: 22px;
  padding: 5px;
  overflow-x: auto;
  border: 1px solid #e3e4de;
  border-radius: 16px;
  background: #fff;
}

.event-tabs__item {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 42px;
  padding: 0 18px;
  border: 0;
  border-radius: 12px;
  background: transparent;
  color: #555952;
  font-weight: 600;
  white-space: nowrap;
}

.event-tabs__item:hover {
  background: #f3f4ee;
  color: #000;
}

.event-tabs__item.is-active {
  background: var(--ink);
  color: #fff;
}

.event-tabs__count {
  padding: 1px 7px;
  border-radius: 999px;
  background: #eef0e8;
  color: #333;
  font-size: 0.74rem;
}

.event-tabs__item.is-active .event-tabs__count {
  background: var(--lime);
  color: #000;
}

.event-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 16px;
}

.event-metric {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 18px 20px;
  border: 1px solid #e5e6e0;
  border-radius: 18px;
  background: #fff;
}

.event-metric__icon {
  width: 38px;
  height: 38px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 8px;
  border-radius: 12px;
  background: var(--ink);
  color: var(--lime);
}

.event-metric__label {
  color: #6d716a;
  font-size: 0.84rem;
  font-weight: 600;
}

.event-metric strong {
  font-size: 1.7rem;
  line-height: 1.15;
}

.event-metric__hint {
  color: #858980;
  font-size: 0.8rem;
}

.event-metric--accent {
  border-color: var(--ink);
  background: var(--ink);
  color: #fff;
}

.event-metric--accent .event-metric__icon {
  background: var(--lime);
  color: #000;
}

.event-metric--accent .event-metric__label,
.event-metric--accent .event-metric__hint {
  color: #c7c9c2;
}

.event-overview__grid {
  display: grid;
  grid-template-columns: minmax(0, 1.8fr) minmax(280px, 1fr);
  gap: 16px;
  align-items: start;
}

.event-overview__main,
.event-overview__side {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.event-card,
.event-form,
.event-seats,
.event-danger {
  border: 1px solid #e5e6e0;
  border-radius: 20px;
  background: #fff;
  box-shadow: none;
  overflow: hidden;
}

.event-card {
  padding: 20px 22px;
}

.event-card__head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 16px;
}

.event-card__head h2,
.event-form__head h2,
.event-danger h2 {
  margin: 0;
  font-size: 1.08rem;
  font-weight: 700;
}

.event-card__head p,
.event-form__head p,
.event-danger p {
  margin: 4px 0 0;
  color: #74786f;
  font-size: 0.86rem;
}

.event-link {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0;
  border: 0;
  background: transparent;
  color: #141414;
  font-size: 0.86rem;
  font-weight: 600;
  white-space: nowrap;
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
}

.event-bar {
  display: flex;
  height: 12px;
  overflow: hidden;
  border-radius: 999px;
  background: #eceee7;
}

.event-bar__sold { background: #0b0b0b; }
.event-bar__held { background: #dbff06; }
.event-bar__blocked { background: #b8bbb3; }

.event-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 18px;
  margin-top: 12px;
  color: #5f635c;
  font-size: 0.82rem;
}

.event-legend i {
  display: inline-block;
  width: 10px;
  height: 10px;
  margin-right: 6px;
  border-radius: 3px;
}

.event-legend .is-sold { background: #0b0b0b; }
.event-legend .is-held { background: #dbff06; }
.event-legend .is-available { background: #eceee7; border: 1px solid #cfd1c8; }
.event-legend .is-blocked { background: #b8bbb3; }

.event-categories {
  margin-top: 18px;
  border-top: 1px solid #eef0e9;
}

.event-category {
  display: grid;
  grid-template-columns: 12px minmax(0, 1fr) minmax(110px, auto) 80px;
  align-items: center;
  gap: 12px;
  padding: 11px 0;
  border-bottom: 1px solid #f0f1eb;
  font-size: 0.9rem;
}

.event-category:last-child {
  border-bottom: 0;
}

.event-category__color {
  width: 12px;
  height: 12px;
  border-radius: 4px;
}

.event-category__name {
  font-weight: 600;
}

.event-category__price {
  color: #5f635c;
}

.event-category__sold {
  text-align: right;
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}

.event-description {
  margin: 0 0 18px;
  white-space: pre-line;
  line-height: 1.6;
}

.event-description.is-empty {
  color: #8a8e86;
}

.event-details {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
  margin: 0;
}

.event-details dt {
  color: #858980;
  font-size: 0.76rem;
  font-weight: 700;
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.event-details dd {
  margin: 4px 0 0;
  font-weight: 600;
  overflow-wrap: anywhere;
}

.event-checklist {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.event-checklist li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px solid #f0f1eb;
}

.event-checklist li:last-child {
  border-bottom: 0;
}

.event-checklist li > i {
  color: #b3b6ae;
  font-size: 1.15rem;
}

.event-checklist li.is-done > i {
  color: #1f7a45;
}

.event-checklist span {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.event-checklist small {
  color: #858980;
}

.event-checklist button {
  border: 0;
  background: transparent;
  color: #141414;
  font-size: 0.82rem;
  font-weight: 600;
  text-decoration: underline;
  text-decoration-color: var(--lime);
  text-decoration-thickness: 3px;
}

.event-quick {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.event-quick a,
.event-quick button {
  display: grid;
  grid-template-columns: 22px minmax(0, 1fr) 16px;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 11px 12px;
  border: 1px solid #eceee7;
  border-radius: 12px;
  background: #fff;
  color: #141414;
  text-align: left;
  text-decoration: none;
  font-weight: 600;
}

.event-quick a:hover,
.event-quick button:hover {
  border-color: var(--lime);
  background: #f8fbd9;
}

.event-form__head {
  padding: 18px 22px;
  border-bottom: 1px solid #eceee7;
  background: #fff;
  color: #141414;
}

.event-form :deep(.form-control),
.event-form :deep(.form-select) {
  min-height: 44px;
  border-color: #dedfd9;
  border-radius: 12px;
}

.event-form :deep(textarea.form-control) {
  min-height: 120px;
}

.event-form :deep(.form-control:focus),
.event-form :deep(.form-select:focus) {
  border-color: #0b0b0b;
  box-shadow: 0 0 0 3px rgba(219, 255, 6, 0.55);
}

.event-form :deep(.form-label) {
  font-weight: 600;
}

.event-form :deep(.form-check-input:checked) {
  background-color: #0b0b0b;
  border-color: #0b0b0b;
}

.event-form :deep(.btn) {
  border-radius: 12px;
}

.event-setting {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 18px;
  padding: 16px 18px;
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  background: #fafbf6;
}

.event-setting p {
  margin: 4px 0 0;
  color: #74786f;
  font-size: 0.86rem;
}

.event-switch {
  position: relative;
  width: 52px;
  height: 30px;
  flex-shrink: 0;
  border: 0;
  border-radius: 999px;
  background: #c9cbc4;
  transition: background-color 0.16s ease;
}

.event-switch span {
  position: absolute;
  top: 3px;
  left: 3px;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background: #fff;
  transition: transform 0.16s ease;
}

.event-switch.is-on {
  background: var(--ink);
}

.event-switch.is-on span {
  transform: translateX(22px);
  background: var(--lime);
}

.event-danger .card-body {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 18px;
  padding: 20px 22px;
}

.event-danger {
  border-color: #f0d3d0;
}

.pricing-steps {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin: 0 0 16px;
  padding: 0;
  list-style: none;
}

.pricing-steps li {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  background: #fff;
}

.pricing-steps li > span {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: #eceee7;
  font-weight: 700;
}

.pricing-steps li.is-done > span {
  background: var(--lime);
}

.pricing-steps li div {
  display: flex;
  flex-direction: column;
}

.pricing-steps small {
  color: #74786f;
}

.pricing-empty {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 20px;
  border: 1px dashed #d5d7cf;
  border-radius: 16px;
  background: #fafbf6;
}

.pricing-empty > span {
  width: 48px;
  height: 48px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 14px;
  background: #0b0b0b;
  color: #dbff06;
  font-size: 1.25rem;
}

.pricing-empty p {
  margin: 4px 0 0;
  color: #74786f;
}

.pricing-details {
  margin-top: 18px;
  border: 1px solid #e5e6e0;
  border-radius: 16px;
  background: #fff;
}

.pricing-details summary {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 18px;
  cursor: pointer;
  font-weight: 600;
  list-style: none;
}

.pricing-details summary::-webkit-details-marker {
  display: none;
}

.pricing-details summary span {
  margin-left: auto;
  padding: 2px 9px;
  border-radius: 999px;
  background: #eef0e8;
  font-size: 0.78rem;
}

.pricing-details__body {
  padding: 4px 18px 18px;
  border-top: 1px solid #eceee7;
}

.pricing-details:not([open]) > .pricing-details__body {
  display: none;
}

.event-seats :deep(.card.border-primary) {
  border-color: #e5e6e0 !important;
  border-radius: 16px;
}

.event-loading,
.event-not-found {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  padding: 64px 20px;
  border: 1px dashed #d5d7cf;
  border-radius: 20px;
  background: #fff;
  text-align: center;
  color: #5f635c;
}

.event-loading {
  flex-direction: row;
  justify-content: center;
}

.event-not-found > i {
  font-size: 2.4rem;
}

.event-not-found h2 {
  margin: 0;
  font-size: 1.25rem;
}

.event-not-found p {
  margin: 0 0 8px;
}

@media (max-width: 1199.98px) {
  .event-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .event-overview__grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767.98px) {
  .concerts-management > .container-fluid {
    padding-left: 4px;
    padding-right: 4px;
  }

  .event-header {
    flex-wrap: wrap;
    padding: 18px;
  }

  .event-header__poster {
    width: 68px;
    height: 86px;
  }

  .event-header__actions {
    width: 100%;
  }

  .event-header__actions .event-btn {
    flex: 1;
  }

  .event-metrics {
    grid-template-columns: 1fr 1fr;
    gap: 10px;
  }

  .event-metric {
    padding: 14px;
  }

  .event-details,
  .event-category {
    grid-template-columns: 1fr;
  }

  .event-category {
    grid-template-columns: 12px minmax(0, 1fr) auto;
  }

  .event-category__price {
    grid-column: 2;
  }

  .event-category__sold {
    grid-column: 3;
    grid-row: 1 / span 2;
  }

  .event-danger .card-body,
  .event-card__head {
    flex-direction: column;
    align-items: stretch;
  }

  .pricing-steps {
    grid-template-columns: 1fr;
  }

  .event-tabs {
    display: grid;
    grid-template-columns: 1fr 1fr;
    overflow: visible;
  }

  .event-tabs__item {
    justify-content: center;
    padding: 0 10px;
  }
}

.table {
  margin-bottom: 0;
}

.table th {
  border-top: none;
  font-weight: 600;
  font-size: 0.875rem;
  text-transform: uppercase;
  color: #6c757d;
}

code {
  background-color: #f8f9fa;
  padding: 0.25rem 0.5rem;
  border-radius: 0.25rem;
  font-size: 0.875rem;
}
</style>
