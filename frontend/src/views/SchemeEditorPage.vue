<template>
  <div class="scheme-editor" :class="{ compact: narrowScreen }">
    <header class="editor-topbar">
      <RouterLink to="/admin/schemes" class="editor-btn editor-btn--ghost">
        <i class="bi bi-arrow-left me-1"></i>Библиотека
      </RouterLink>
      <div class="editor-title">
        <strong>{{ name || 'Схема' }}</strong>
        <span class="editor-status" :class="status === 'PUBLISHED' ? 'editor-status--live' : 'editor-status--draft'">
          {{ status === 'PUBLISHED' ? 'Опубликована' : status === 'ARCHIVED' ? 'В архиве' : 'Черновик' }}
        </span>
        <span class="save-state ms-2">{{ saveState }}</span>
      </div>
      <div class="d-flex flex-wrap gap-1 align-items-center">
        <template v-if="mode === 'editor'">
          <button class="editor-btn editor-btn--ghost" :disabled="!undoStack.length" title="Отменить (Ctrl+Z)" @click="undo">
            <i class="bi bi-arrow-counterclockwise"></i>
          </button>
          <button class="editor-btn editor-btn--ghost" :disabled="!redoStack.length" title="Повторить (Ctrl+Shift+Z)" @click="redo">
            <i class="bi bi-arrow-clockwise"></i>
          </button>
        </template>
        <button class="editor-btn editor-btn--ghost" @click="openPreview">
          <i class="bi bi-eye me-1"></i>Предпросмотр продажи
        </button>
        <button class="editor-btn editor-btn--primary" :disabled="saving" @click="save(false)">
          <span v-if="saving" class="spinner-border spinner-border-sm me-1"></span>
          <i v-else class="bi bi-save me-1"></i>Сохранить
        </button>
        <button
          v-if="status !== 'PUBLISHED'"
          class="editor-btn editor-btn--primary"
          :disabled="saving || dirty || !layout?.publishable"
          :title="layout?.publishable ? 'Опубликовать' : 'Исправьте ошибки разметки'"
          @click="publish"
        >
          Опубликовать
        </button>
      </div>
    </header>

    <div v-if="loadError" class="alert alert-danger m-3">{{ loadError }}</div>
    <div v-else-if="loading" class="p-4 text-body-secondary">Загрузка редактора…</div>
    <div v-else-if="narrowScreen" class="alert alert-info m-3">
      Редактор схем рассчитан на экран компьютера шириной от 1280 пикселей. Откройте эту страницу на компьютере.
    </div>

    <div v-else-if="mode === 'import'" class="editor-body">
      <SchemeMarkupEditor
        v-if="importSource"
        ref="markupEditor"
        :source="importSource"
        :layout="layout"
        @change="onImportChange"
      />
    </div>

    <div v-else-if="editorSource" class="editor-body">
      <aside class="editor-tools">
        <button
          v-for="item in tools"
          :key="item.id"
          type="button"
          class="tool-button"
          :class="{ active: tool === item.id, 'tool-group-start': item.id === 'rect' || item.id === 'table' }"
          :title="item.title"
          :aria-label="item.label"
          @click="selectTool(item.id)"
        >
          <i class="bi" :class="item.icon"></i>
        </button>
        <hr />
        <label class="tool-file" title="Фоновое изображение для обводки" aria-label="Фон">
          <i class="bi bi-image"></i>
          <input type="file" accept="image/png,image/jpeg,image/webp" class="d-none" @change="loadBackground" />
        </label>
      </aside>

      <main class="editor-canvas-area">
        <div class="canvas-toolbar">
          <button class="btn btn-sm btn-outline-secondary" title="Уменьшить" @click="zoomBy(1 / 1.2)"><i class="bi bi-zoom-out"></i></button>
          <span class="zoom-label">{{ Math.round(zoom * 100) }}%</span>
          <button class="btn btn-sm btn-outline-secondary" title="Увеличить" @click="zoomBy(1.2)"><i class="bi bi-zoom-in"></i></button>
          <button class="btn btn-sm btn-outline-secondary" @click="fitToScreen">Вписать</button>
          <button class="btn btn-sm btn-outline-secondary" @click="setZoom(1)">100%</button>
          <div class="form-check form-switch ms-2 mb-0">
            <input id="grid-toggle" v-model="showGrid" class="form-check-input" type="checkbox" />
            <label class="form-check-label small" for="grid-toggle">Сетка</label>
          </div>
          <div class="form-check form-switch mb-0">
            <input id="snap-toggle" v-model="snapToGrid" class="form-check-input" type="checkbox" />
            <label class="form-check-label small" for="snap-toggle">Привязка</label>
          </div>
          <label class="small d-flex align-items-center gap-1 mb-0">
            Шаг
            <input v-model.number="gridSize" type="number" min="1" max="500" class="form-control form-control-sm grid-size" />
          </label>
          <span
            class="toolbar-help ms-auto"
            title="Пробел + перетаскивание или средняя кнопка мыши — перемещение холста. Колесо с Ctrl — масштаб. Ctrl+Z — отмена, Ctrl+S — сохранение, Delete — удалить."
            aria-label="Подсказки по управлению"
          ><i class="bi bi-question-circle"></i></span>
        </div>

        <div
          ref="viewport"
          class="canvas-viewport"
          :class="{ panning: spacePressed || tool === 'pan', drawing: tool !== 'select' && tool !== 'pan' }"
          @wheel="onWheel"
          @pointerdown="onViewportPointerDown"
        >
          <svg
            ref="svgEl"
            class="canvas-svg"
            :width="editorSource.width * zoom"
            :height="editorSource.height * zoom"
            :viewBox="`0 0 ${editorSource.width} ${editorSource.height}`"
            xmlns="http://www.w3.org/2000/svg"
            @pointerdown="onCanvasPointerDown"
            @pointermove="onCanvasPointerMove"
            @pointerup="onCanvasPointerUp"
            @pointercancel="onCanvasPointerUp"
            @dblclick="onDoubleClick"
          >
            <defs>
              <pattern id="scheme-grid" :width="gridSize" :height="gridSize" patternUnits="userSpaceOnUse">
                <path :d="`M ${gridSize} 0 L 0 0 0 ${gridSize}`" fill="none" stroke="#dfe3e8" :stroke-width="1 / zoom" />
              </pattern>
            </defs>
            <rect x="0" y="0" :width="editorSource.width" :height="editorSource.height" fill="#ffffff" />
            <image
              v-if="editorSource.background?.dataUrl && editorSource.background.visible"
              x="0"
              y="0"
              :width="editorSource.width"
              :height="editorSource.height"
              preserveAspectRatio="none"
              :opacity="editorSource.background.opacity"
              :href="editorSource.background.dataUrl"
              pointer-events="none"
            />
            <rect
              v-if="showGrid"
              x="0"
              y="0"
              :width="editorSource.width"
              :height="editorSource.height"
              fill="url(#scheme-grid)"
              pointer-events="none"
            />

            <SchemeObjectView
              v-for="object in canvasObjects"
              :key="object.id"
              :object="object"
              :selected="selectedIds.has(object.id)"
              :selected-chair="selectedChair?.objectId === object.id ? selectedChair.index : null"
              :scale="zoom"
            />

            <g pointer-events="none" class="row-number-labels">
              <text
                v-for="label in visibleRowLabels"
                :key="label.key"
                :x="label.x"
                :y="label.y"
                :font-size="label.fontSize"
                :text-anchor="label.anchor"
                font-family="Arial, sans-serif"
                dominant-baseline="central"
                fill="#6c757d"
              >{{ label.text }}</text>
            </g>

            <rect
              x="0"
              y="0"
              :width="editorSource.width"
              :height="editorSource.height"
              fill="none"
              stroke="#adb5bd"
              :stroke-width="2 / zoom"
              pointer-events="none"
            />

            <g v-if="draftShape" pointer-events="none" opacity="0.7">
              <SchemeObjectView :object="draftShape" :scale="zoom" />
            </g>
            <line
              v-if="rowDraft"
              :x1="rowDraft.x1"
              :y1="rowDraft.y1"
              :x2="rowDraft.x2"
              :y2="rowDraft.y2"
              stroke="#0d6efd"
              :stroke-width="3 / zoom"
              stroke-dasharray="10 6"
              pointer-events="none"
            />

            <g v-if="selectionBounds" pointer-events="none">
              <rect
                :x="selectionBounds.x"
                :y="selectionBounds.y"
                :width="selectionBounds.width"
                :height="selectionBounds.height"
                fill="none"
                stroke="#0d6efd"
                :stroke-width="2 / zoom"
                stroke-dasharray="8 5"
              />
            </g>
            <g v-if="singleSelected && singleSelected.type !== 'line' && !selectedChair">
              <rect
                v-for="handle in resizeHandles"
                :key="handle.id"
                :x="handle.x - handleSize / 2"
                :y="handle.y - handleSize / 2"
                :width="handleSize"
                :height="handleSize"
                fill="#ffffff"
                stroke="#0d6efd"
                :stroke-width="2 / zoom"
                :data-handle="handle.id"
                :style="{ cursor: handle.cursor }"
              />
              <line
                :x1="singleSelected.x + singleSelected.width / 2"
                :y1="singleSelected.y"
                :x2="singleSelected.x + singleSelected.width / 2"
                :y2="singleSelected.y - rotateOffset"
                stroke="#0d6efd"
                :stroke-width="2 / zoom"
                pointer-events="none"
              />
              <circle
                :cx="singleSelected.x + singleSelected.width / 2"
                :cy="singleSelected.y - rotateOffset"
                :r="handleSize * 0.7"
                fill="#ffffff"
                stroke="#0d6efd"
                :stroke-width="2 / zoom"
                data-handle="rotate"
                style="cursor: grab"
              />
            </g>
            <rect
              v-if="marquee"
              :x="marquee.x"
              :y="marquee.y"
              :width="marquee.width"
              :height="marquee.height"
              fill="rgba(13,110,253,0.08)"
              stroke="#0d6efd"
              :stroke-width="1.5 / zoom"
              pointer-events="none"
            />
          </svg>
        </div>
      </main>

      <aside class="editor-panel">
        <ul class="nav nav-tabs">
          <li class="nav-item">
            <button class="nav-link" :class="{ active: panelTab === 'properties' }" @click="panelTab = 'properties'">Свойства</button>
          </li>
          <li class="nav-item">
            <button class="nav-link" :class="{ active: panelTab === 'layers' }" @click="panelTab = 'layers'">Объекты</button>
          </li>
          <li class="nav-item">
            <button class="nav-link" :class="{ active: panelTab === 'issues' }" @click="panelTab = 'issues'">
              Проверка
              <span v-if="layout?.errors.length" class="badge text-bg-danger ms-1">{{ layout.errors.length }}</span>
            </button>
          </li>
        </ul>

        <div v-if="panelTab === 'properties'" class="panel-content">
          <div v-if="tool === 'row'" class="card card-body p-2 mb-3 small">
            <div class="fw-semibold mb-2">Ряд мест</div>
            <label class="form-label mb-1">Номер ряда</label>
            <input v-model.number="rowOptions.rowNumber" type="number" min="1" class="form-control form-control-sm mb-2" />
            <label class="form-label mb-1">Количество мест</label>
            <input v-model.number="rowOptions.count" type="number" min="1" max="99" class="form-control form-control-sm mb-2" />
            <label class="form-label mb-1">Первый номер места</label>
            <input v-model.number="rowOptions.start" type="number" min="1" max="99" class="form-control form-control-sm mb-2" />
            <label class="form-label mb-1">Размер места</label>
            <input v-model.number="rowOptions.size" type="number" min="4" class="form-control form-control-sm mb-2" />
            <div class="text-body-secondary">Проведите линию на холсте: места равномерно расположатся вдоль неё.</div>
          </div>
          <div v-if="tool === 'table'" class="card card-body p-2 mb-3 small">
            <div class="fw-semibold mb-2">Новый стол</div>
            <label class="form-label mb-1">Стульев</label>
            <input v-model.number="tableOptions.chairs" type="number" min="0" max="99" class="form-control form-control-sm mb-2" />
            <label class="form-label mb-1">Форма</label>
            <select v-model="tableOptions.shape" class="form-select form-select-sm">
              <option value="circle">Круглый</option>
              <option value="rect">Прямоугольный</option>
            </select>
            <div class="text-body-secondary mt-2">Нажмите на холст, чтобы поставить стол. Номер назначится автоматически.</div>
          </div>

          <template v-if="selectedObjects.length === 0">
            <h3 class="h6">Холст</h3>
            <div class="row g-2 mb-3">
              <div class="col-6">
                <label class="form-label small mb-1">Ширина</label>
                <input :value="editorSource.width" type="number" min="100" max="20000" class="form-control form-control-sm" @change="changeCanvasSize('width', $event)" />
              </div>
              <div class="col-6">
                <label class="form-label small mb-1">Высота</label>
                <input :value="editorSource.height" type="number" min="100" max="20000" class="form-control form-control-sm" @change="changeCanvasSize('height', $event)" />
              </div>
            </div>
            <div v-if="editorSource.background?.dataUrl" class="border rounded p-2 mb-3 small">
              <div class="fw-semibold mb-2">Фоновое изображение</div>
              <div class="form-check">
                <input id="bg-visible" v-model="editorSource.background.visible" class="form-check-input" type="checkbox" @change="commitChange" />
                <label class="form-check-label" for="bg-visible">Показывать в редакторе</label>
              </div>
              <div class="form-check mb-2">
                <input id="bg-export" v-model="editorSource.background.export" class="form-check-input" type="checkbox" @change="commitChange" />
                <label class="form-check-label" for="bg-export">Включить в итоговую схему</label>
              </div>
              <label class="form-label mb-1">Прозрачность: {{ Math.round(editorSource.background.opacity * 100) }}%</label>
              <input v-model.number="editorSource.background.opacity" type="range" min="0.05" max="1" step="0.05" class="form-range" @change="commitChange" />
              <button class="btn btn-sm btn-outline-danger mt-2" @click="removeBackground">Удалить фон</button>
            </div>
            <p class="small text-body-secondary">Выберите объект на холсте, чтобы изменить его свойства.</p>
          </template>

          <template v-else-if="selectedObjects.length > 1">
            <h3 class="h6">Выбрано объектов: {{ selectedObjects.length }}</h3>
            <div v-if="selectedSeats.length" class="border rounded p-2 mb-3">
              <div class="fw-semibold small mb-1">Номер ряда для выбранных мест: {{ selectedSeats.length }}</div>
              <div class="small text-body-secondary mb-2">Сейчас: {{ selectedSeatRows }}</div>
              <div class="d-flex gap-1">
                <input
                  v-model.number="groupRowNumber"
                  type="number"
                  min="1"
                  class="form-control form-control-sm"
                  aria-label="Номер ряда для выбранных мест"
                  @keydown.enter.prevent="applyGroupRowNumber"
                />
                <button class="btn btn-sm btn-primary text-nowrap" @click="applyGroupRowNumber">Применить</button>
              </div>
              <button class="btn btn-sm btn-outline-secondary mt-2 w-100" @click="duplicateAsNextRow">
                Дублировать как следующий ряд
              </button>
              <div class="small text-body-secondary mt-2">
                При копировании и вставке или дублировании нескольких мест они получают следующий номер ряда и встают под исходным рядом. Номера мест сохраняются. Копия одного места остаётся в том же ряду и получает следующий номер места. Чтобы задать ряд вручную, введите номер и нажмите «Применить».
              </div>
            </div>
            <div class="fw-semibold small mb-1">Выравнивание</div>
            <div class="btn-group btn-group-sm mb-2 flex-wrap">
              <button class="btn btn-outline-secondary" title="По левому краю" @click="align('left')"><i class="bi bi-align-start"></i></button>
              <button class="btn btn-outline-secondary" title="По центру по горизонтали" @click="align('centerX')"><i class="bi bi-align-center"></i></button>
              <button class="btn btn-outline-secondary" title="По правому краю" @click="align('right')"><i class="bi bi-align-end"></i></button>
              <button class="btn btn-outline-secondary" title="По верхнему краю" @click="align('top')"><i class="bi bi-align-top"></i></button>
              <button class="btn btn-outline-secondary" title="По центру по вертикали" @click="align('centerY')"><i class="bi bi-align-middle"></i></button>
              <button class="btn btn-outline-secondary" title="По нижнему краю" @click="align('bottom')"><i class="bi bi-align-bottom"></i></button>
            </div>
            <div class="fw-semibold small mb-1">Распределение</div>
            <div class="btn-group btn-group-sm mb-3">
              <button class="btn btn-outline-secondary" :disabled="selectedObjects.length < 3" @click="distribute('x')">По горизонтали</button>
              <button class="btn btn-outline-secondary" :disabled="selectedObjects.length < 3" @click="distribute('y')">По вертикали</button>
            </div>
            <div class="d-flex flex-wrap gap-1">
              <button class="btn btn-sm btn-outline-secondary" @click="duplicateSelected">Дублировать</button>
              <button class="btn btn-sm btn-outline-danger" @click="deleteSelected">Удалить</button>
            </div>
          </template>

          <template v-else-if="singleSelected">
            <div class="d-flex justify-content-between align-items-center mb-2">
              <h3 class="h6 mb-0">{{ objectLabel(singleSelected) }}</h3>
            </div>

            <div v-if="selectedChair && singleSelected.type === 'table'" class="alert alert-primary py-2 small">
              Выбран стул {{ singleSelected.chairs?.[selectedChair.index]?.number }} стола {{ singleSelected.tableNumber }}.
              Перетащите его мышью или измените номер.
              <div class="mt-2">
                <label class="form-label mb-1">Номер стула</label>
                <input
                  :value="singleSelected.chairs?.[selectedChair.index]?.number"
                  type="number"
                  min="1"
                  max="99"
                  class="form-control form-control-sm"
                  @change="changeChairNumber"
                />
              </div>
              <button class="btn btn-sm btn-link px-0 mt-1" @click="selectedChair = null">Выбрать весь стол</button>
            </div>

            <template v-if="singleSelected.type === 'table'">
              <div class="row g-2 mb-2">
                <div class="col-6">
                  <label class="form-label small mb-1">Номер стола</label>
                  <input v-model.number="singleSelected.tableNumber" type="number" min="1" class="form-control form-control-sm" @change="commitChange" />
                </div>
                <div class="col-6">
                  <label class="form-label small mb-1">Стульев</label>
                  <input :value="singleSelected.chairs?.length || 0" type="number" min="0" max="99" class="form-control form-control-sm" @change="changeChairCount" />
                </div>
                <div class="col-6">
                  <label class="form-label small mb-1">Форма</label>
                  <select v-model="singleSelected.shape" class="form-select form-select-sm" @change="rearrangeChairs">
                    <option value="circle">Круглый</option>
                    <option value="rect">Прямоугольный</option>
                  </select>
                </div>
                <div class="col-6">
                  <label class="form-label small mb-1">Размер стула</label>
                  <input v-model.number="singleSelected.chairRadius" type="number" min="1" class="form-control form-control-sm" @change="commitChange" />
                </div>
              </div>
              <button class="btn btn-sm btn-outline-secondary mb-2" @click="rearrangeChairs">Расставить стулья заново</button>
              <div class="form-check mb-2">
                <input id="show-table-number" v-model="singleSelected.showNumber" class="form-check-input" type="checkbox" @change="commitChange" />
                <label class="form-check-label small" for="show-table-number">Показывать номер стола</label>
              </div>
              <label class="form-label small mb-1">Цвет стульев</label>
              <input v-model="singleSelected.chairFill" type="color" class="form-control form-control-color mb-2" @change="commitChange" />
            </template>

            <template v-if="singleSelected.type === 'seat'">
              <div class="row g-2 mb-2">
                <div class="col-6">
                  <label class="form-label small mb-1">Номер ряда</label>
                  <input v-model.number="singleSelected.rowNumber" type="number" min="1" class="form-control form-control-sm" @change="commitChange" />
                </div>
                <div class="col-6">
                  <label class="form-label small mb-1">Номер места</label>
                  <input v-model.number="singleSelected.seatNumber" type="number" min="1" max="99" class="form-control form-control-sm" @change="commitChange" />
                </div>
                <div class="col-12">
                  <label class="form-label small mb-1">Форма</label>
                  <select v-model="singleSelected.shape" class="form-select form-select-sm" @change="commitChange">
                    <option value="circle">Круг</option>
                    <option value="rect">Прямоугольник</option>
                  </select>
                </div>
              </div>
              <div class="form-check mb-2">
                <input id="show-seat-number" v-model="singleSelected.showNumber" class="form-check-input" type="checkbox" @change="commitChange" />
                <label class="form-check-label small" for="show-seat-number">Показывать номер места</label>
              </div>
            </template>

            <template v-if="singleSelected.type === 'zone'">
              <label class="form-label small mb-1">Название зоны или сектора</label>
              <input v-model="singleSelected.zoneName" class="form-control form-control-sm mb-2" maxlength="100" @change="commitChange" />
              <label class="form-label small mb-1">Цвет фона</label>
              <input v-model="singleSelected.fill" type="color" class="form-control form-control-color mb-2" @change="commitChange" />
              <label class="form-label small mb-1">Цвет рамки и названия</label>
              <input v-model="singleSelected.stroke" type="color" class="form-control form-control-color mb-2" @change="commitChange" />
              <div class="small text-body-secondary mb-2">
                Места внутри этой рамки относятся к зоне «{{ singleSelected.zoneName }}». В каждой зоне ряды можно нумеровать с 1.
              </div>
            </template>

            <template v-if="singleSelected.type === 'dancefloor'">
              <label class="form-label small mb-1">Вместимость</label>
              <input v-model.number="singleSelected.capacity" type="number" min="1" class="form-control form-control-sm mb-2" @change="commitChange" />
              <label class="form-label small mb-1">Подпись</label>
              <input v-model="singleSelected.label" class="form-control form-control-sm mb-2" maxlength="100" @change="commitChange" />
              <label class="form-label small mb-1">Форма</label>
              <select v-model="singleSelected.shape" class="form-select form-select-sm mb-2" @change="commitChange">
                <option value="circle">Круг или эллипс</option>
                <option value="rect">Прямоугольник</option>
              </select>
            </template>

            <template v-if="singleSelected.type === 'text'">
              <label class="form-label small mb-1">Текст</label>
              <input v-model="singleSelected.text" class="form-control form-control-sm mb-2" maxlength="500" @change="commitChange" />
              <label class="form-label small mb-1">Размер шрифта</label>
              <input v-model.number="singleSelected.fontSize" type="number" min="1" class="form-control form-control-sm mb-2" @change="commitChange" />
            </template>

            <div class="row g-2 mb-2">
              <div class="col-6">
                <label class="form-label small mb-1">X</label>
                <input v-model.number="singleSelected.x" type="number" class="form-control form-control-sm" @change="commitChange" />
              </div>
              <div class="col-6">
                <label class="form-label small mb-1">Y</label>
                <input v-model.number="singleSelected.y" type="number" class="form-control form-control-sm" @change="commitChange" />
              </div>
              <template v-if="singleSelected.type === 'line'">
                <div class="col-6">
                  <label class="form-label small mb-1">X конца</label>
                  <input v-model.number="singleSelected.x2" type="number" class="form-control form-control-sm" @change="commitChange" />
                </div>
                <div class="col-6">
                  <label class="form-label small mb-1">Y конца</label>
                  <input v-model.number="singleSelected.y2" type="number" class="form-control form-control-sm" @change="commitChange" />
                </div>
              </template>
              <template v-else>
                <div class="col-6">
                  <label class="form-label small mb-1">Ширина</label>
                  <input :value="singleSelected.width" type="number" min="1" class="form-control form-control-sm" @change="changeObjectSize('width', $event)" />
                </div>
                <div class="col-6">
                  <label class="form-label small mb-1">Высота</label>
                  <input :value="singleSelected.height" type="number" min="1" class="form-control form-control-sm" @change="changeObjectSize('height', $event)" />
                </div>
                <div class="col-6">
                  <label class="form-label small mb-1">Поворот, °</label>
                  <input v-model.number="singleSelected.rotation" type="number" class="form-control form-control-sm" @change="commitChange" />
                </div>
              </template>
              <div v-if="singleSelected.type === 'rect'" class="col-6">
                <label class="form-label small mb-1">Скругление</label>
                <input v-model.number="singleSelected.radius" type="number" min="0" class="form-control form-control-sm" @change="commitChange" />
              </div>
            </div>

            <div v-if="singleSelected.type !== 'dancefloor' && singleSelected.type !== 'line'" class="row g-2 mb-2">
              <div class="col-6">
                <label class="form-label small mb-1">{{ singleSelected.type === 'text' ? 'Цвет текста' : 'Заливка' }}</label>
                <input :value="colorValue(singleSelected.fill)" type="color" class="form-control form-control-color" @input="setColor('fill', $event)" @change="commitChange" />
              </div>
              <div v-if="['rect', 'ellipse', 'table'].includes(singleSelected.type)" class="col-6">
                <label class="form-label small mb-1">Обводка</label>
                <input :value="colorValue(singleSelected.stroke === 'none' ? '#000000' : singleSelected.stroke)" type="color" class="form-control form-control-color" @input="setColor('stroke', $event)" @change="commitChange" />
              </div>
            </div>
            <div v-if="singleSelected.type === 'line' || (singleSelected.stroke && singleSelected.stroke !== 'none' && ['rect', 'ellipse', 'table'].includes(singleSelected.type))" class="row g-2 mb-2">
              <div v-if="singleSelected.type === 'line'" class="col-6">
                <label class="form-label small mb-1">Цвет линии</label>
                <input :value="colorValue(singleSelected.stroke)" type="color" class="form-control form-control-color" @input="setColor('stroke', $event)" @change="commitChange" />
              </div>
              <div class="col-6">
                <label class="form-label small mb-1">Толщина обводки</label>
                <input v-model.number="singleSelected.strokeWidth" type="number" min="0" class="form-control form-control-sm" @change="commitChange" />
              </div>
            </div>
            <button
              v-if="['rect', 'ellipse', 'table'].includes(singleSelected.type) && singleSelected.stroke !== 'none'"
              class="btn btn-sm btn-link px-0"
              @click="singleSelected.stroke = 'none'; commitChange()"
            >
              Убрать обводку
            </button>

            <div class="fw-semibold small mt-2 mb-1">Порядок</div>
            <div class="btn-group btn-group-sm mb-3 order-buttons">
              <button class="btn btn-outline-secondary" title="На передний план" aria-label="На передний план" @click="reorder('front')"><i class="bi bi-front"></i></button>
              <button class="btn btn-outline-secondary" title="Выше" aria-label="Выше" @click="reorder('up')"><i class="bi bi-arrow-up"></i></button>
              <button class="btn btn-outline-secondary" title="Ниже" aria-label="Ниже" @click="reorder('down')"><i class="bi bi-arrow-down"></i></button>
              <button class="btn btn-outline-secondary" title="На задний план" aria-label="На задний план" @click="reorder('back')"><i class="bi bi-back"></i></button>
            </div>
            <div class="d-flex flex-wrap gap-1">
              <button class="btn btn-sm btn-outline-secondary" @click="duplicateSelected">Дублировать</button>
              <button class="btn btn-sm btn-outline-danger" @click="deleteSelected">Удалить</button>
            </div>
          </template>
        </div>

        <div v-else-if="panelTab === 'layers'" class="panel-content">
          <div v-if="!editorSource.objects.length" class="small text-body-secondary">Объектов пока нет.</div>
          <button
            v-for="object in [...editorSource.objects].reverse()"
            :key="object.id"
            type="button"
            class="layer-item"
            :class="{ active: selectedIds.has(object.id) }"
            @click="selectOnly(object.id)"
          >
            {{ objectLabel(object) }}
          </button>
        </div>

        <div v-else class="panel-content">
          <div v-if="dirty" class="small text-body-secondary mb-2">Проверка обновится после сохранения.</div>
          <template v-if="layout">
            <div class="small mb-2">
              Столов и рядов: {{ layout.tablesCount }} · Мест: {{ layout.seatsCount }}
              <span v-if="layout.hasDanceFloor"> · Танцпол</span>
            </div>
            <div v-if="!layout.errors.length" class="alert alert-success py-2 small">Ошибок нет, схему можно публиковать.</div>
            <button
              v-for="(issue, index) in layout.errors"
              :key="'err-' + index"
              type="button"
              class="issue issue-error"
              @click="selectIssue(issue)"
            >
              {{ issue.message }}
            </button>
            <button
              v-for="(issue, index) in layout.warnings"
              :key="'warn-' + index"
              type="button"
              class="issue issue-warning"
              @click="selectIssue(issue)"
            >
              {{ issue.message }}
            </button>
          </template>
        </div>
        <div v-if="saveError" class="alert alert-danger small m-2">{{ saveError }}</div>
      </aside>
    </div>

    <div v-if="previewOpen" class="preview-backdrop" @click.self="previewOpen = false">
      <div class="preview-dialog">
        <div class="d-flex justify-content-between align-items-center mb-2">
          <div>
            <h3 class="h5 mb-0">Предпросмотр продажи</h3>
            <div class="small text-body-secondary">
              Так схема выглядит для покупателя. Синим отмечены элементы, которые карта зала распознаёт как места, столы и танцпол.
            </div>
          </div>
          <button class="btn-close" aria-label="Закрыть" @click="previewOpen = false"></button>
        </div>
        <div v-if="layout" class="small mb-2">
          Столов и рядов: {{ layout.tablesCount }} · Мест: {{ layout.seatsCount }}
          <span v-if="layout.hasDanceFloor"> · Танцпол, вместимость {{ layout.danceFloorCapacity || 'не указана' }}</span>
        </div>
        <div class="preview-svg" v-html="previewSvg"></div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';
import { onBeforeRouteLeave, RouterLink, useRoute } from 'vue-router';
import SchemeObjectView from '../components/scheme-editor/SchemeObjectView.vue';
import SchemeMarkupEditor from '../components/scheme-editor/SchemeMarkupEditor.vue';
import {
  changeHallSchemeStatus,
  fetchHallSchemeSource,
  fetchHallSchemeSvg,
  saveHallSchemeSource
} from '../services/api';
import {
  arrangeChairs,
  clone,
  createDanceFloor,
  createZone,
  nextZoneNumber,
  zoneOfSeat,
  createEllipse,
  createLine,
  createRect,
  createSeat,
  createTable,
  createText,
  moveObject,
  newId,
  nextTableNumber,
  objectBounds,
  objectLabel,
  rowNumberLabels,
  unionBounds,
  type Bounds,
  type EditorSource,
  type ImportSource,
  type SchemeIssue,
  type SchemeLayoutReport,
  type SchemeObject,
  type SchemeSource
} from '../utils/schemeEditor';

type Tool = 'select' | 'pan' | 'rect' | 'rounded' | 'ellipse' | 'line' | 'text' | 'table' | 'seat' | 'row' | 'dancefloor' | 'zone';

const route = useRoute();
const schemeId = computed(() => Number(route.params.id));

const loading = ref(true);
const loadError = ref('');
const name = ref('');
const status = ref('DRAFT');
const mode = ref<'editor' | 'import'>('editor');
const editorSource = ref<EditorSource | null>(null);
const importSource = ref<ImportSource | null>(null);
const layout = ref<SchemeLayoutReport | null>(null);
const savedSvg = ref('');

const saving = ref(false);
const dirty = ref(false);
const saveError = ref('');
const lastSavedAt = ref<Date | null>(null);
let autosaveTimer: number | null = null;
let changeVersion = 0;

const narrowScreen = ref(window.innerWidth < 1280);
const onResize = () => {
  narrowScreen.value = window.innerWidth < 1280;
};

const tools: Array<{ id: Tool; label: string; title: string; icon: string }> = [
  { id: 'select', label: 'Выбор', title: 'Выбор и перемещение (V)', icon: 'bi-cursor' },
  { id: 'pan', label: 'Холст', title: 'Перемещение холста', icon: 'bi-arrows-move' },
  { id: 'rect', label: 'Прямоугольник', title: 'Прямоугольник', icon: 'bi-square' },
  { id: 'rounded', label: 'Скруглённый прямоугольник', title: 'Прямоугольник со скруглением', icon: 'bi-app' },
  { id: 'ellipse', label: 'Эллипс', title: 'Круг или эллипс', icon: 'bi-circle' },
  { id: 'line', label: 'Линия', title: 'Линия', icon: 'bi-slash-lg' },
  { id: 'text', label: 'Текст', title: 'Текст', icon: 'bi-type' },
  { id: 'table', label: 'Стол', title: 'Стол со стульями', icon: 'bi-record-circle' },
  { id: 'seat', label: 'Место', title: 'Отдельное место', icon: 'bi-circle-fill' },
  { id: 'row', label: 'Ряд', title: 'Ряд мест', icon: 'bi-three-dots' },
  { id: 'dancefloor', label: 'Танцпол', title: 'Танцпол', icon: 'bi-disc' },
  { id: 'zone', label: 'Зона', title: 'Зона или сектор: Партер, Фойе, 2 этаж, VIP', icon: 'bi-bounding-box' }
];

const tool = ref<Tool>('select');
const tableOptions = reactive({ chairs: 10, shape: 'circle' as 'circle' | 'rect' });
const rowOptions = reactive({ rowNumber: 1, count: 10, start: 1, size: 38 });

const selectedIds = ref<Set<string>>(new Set());
const selectedChair = ref<{ objectId: string; index: number } | null>(null);
const panelTab = ref<'properties' | 'layers' | 'issues'>('properties');

const undoStack = ref<string[]>([]);
const redoStack = ref<string[]>([]);
let clipboard: SchemeObject[] = [];

const zoom = ref(0.3);
const showGrid = ref(true);
const snapToGrid = ref(true);
const gridSize = ref(20);
const spacePressed = ref(false);

const viewport = ref<HTMLElement | null>(null);
const svgEl = ref<SVGSVGElement | null>(null);
const markupEditor = ref<InstanceType<typeof SchemeMarkupEditor> | null>(null);

const draftShape = ref<SchemeObject | null>(null);
const rowDraft = ref<{ x1: number; y1: number; x2: number; y2: number } | null>(null);
const marquee = ref<Bounds | null>(null);

const previewOpen = ref(false);
const previewSvg = ref('');

const saveState = computed(() => {
  if (saving.value) return 'Сохранение…';
  if (saveError.value) return 'Ошибка сохранения';
  if (dirty.value) return 'Есть несохранённые изменения';
  if (lastSavedAt.value) return `Сохранено в ${lastSavedAt.value.toLocaleTimeString('ru-RU', { hour: '2-digit', minute: '2-digit' })}`;
  return 'Все изменения сохранены';
});

const selectedObjects = computed(() =>
  editorSource.value ? editorSource.value.objects.filter((object) => selectedIds.value.has(object.id)) : []
);
const singleSelected = computed(() => (selectedObjects.value.length === 1 ? selectedObjects.value[0] : null));
const visibleRowLabels = computed(() => (editorSource.value ? rowNumberLabels(editorSource.value.objects) : []));
const canvasObjects = computed(() => {
  const objects = editorSource.value?.objects || [];
  return [...objects.filter((object) => object.type === 'zone'), ...objects.filter((object) => object.type !== 'zone')];
});
const selectedSeats = computed(() => selectedObjects.value.filter((object) => object.type === 'seat'));
const selectedSeatRows = computed(() => {
  const rows = [...new Set(selectedSeats.value.map((seat) => seat.rowNumber ?? '—'))];
  return rows.map((row) => `ряд ${row}`).join(', ');
});
const groupRowNumber = ref(1);

const applyGroupRowNumber = () => {
  const number = Math.trunc(Number(groupRowNumber.value));
  if (!number || number < 1 || !selectedSeats.value.length) return;
  const before = snapshot();
  selectedSeats.value.forEach((seat) => {
    seat.rowNumber = number;
  });
  recordAndDirty(before);
};

watch(selectedSeats, (seats) => {
  if (!seats.length || !editorSource.value) return;
  const rows = new Set(seats.map((seat) => seat.rowNumber));
  groupRowNumber.value = rows.size === 1 && seats[0].rowNumber
    ? seats[0].rowNumber
    : nextTableNumber(editorSource.value.objects);
});
const selectionBounds = computed(() => unionBounds(selectedObjects.value));
const handleSize = computed(() => 12 / zoom.value);
const rotateOffset = computed(() => 36 / zoom.value);

const resizeHandles = computed(() => {
  const object = singleSelected.value;
  if (!object) return [];
  const { x, y, width, height } = object;
  const angle = ((object.rotation || 0) * Math.PI) / 180;
  const cx = x + width / 2;
  const cy = y + height / 2;
  const rotatePoint = (px: number, py: number) => ({
    x: cx + (px - cx) * Math.cos(angle) - (py - cy) * Math.sin(angle),
    y: cy + (px - cx) * Math.sin(angle) + (py - cy) * Math.cos(angle)
  });
  return [
    { id: 'nw', ...rotatePoint(x, y), cursor: 'nwse-resize' },
    { id: 'ne', ...rotatePoint(x + width, y), cursor: 'nesw-resize' },
    { id: 'se', ...rotatePoint(x + width, y + height), cursor: 'nwse-resize' },
    { id: 'sw', ...rotatePoint(x, y + height), cursor: 'nesw-resize' }
  ];
});

const messageOf = (err: unknown) => {
  const data = (err as { response?: { data?: { message?: string; error?: string } } })?.response?.data;
  return data?.message || data?.error || 'Не удалось выполнить запрос';
};

const snap = (value: number) => {
  if (!snapToGrid.value || !gridSize.value) return Math.round(value * 100) / 100;
  return Math.round(value / gridSize.value) * gridSize.value;
};

const toCanvasPoint = (event: PointerEvent | MouseEvent) => {
  const svg = svgEl.value;
  if (!svg) return { x: 0, y: 0 };
  const point = svg.createSVGPoint();
  point.x = event.clientX;
  point.y = event.clientY;
  const matrix = svg.getScreenCTM();
  if (!matrix) return { x: 0, y: 0 };
  const transformed = point.matrixTransform(matrix.inverse());
  return { x: transformed.x, y: transformed.y };
};

const snapshot = () => JSON.stringify(editorSource.value);

const pushHistory = (before: string) => {
  undoStack.value.push(before);
  if (undoStack.value.length > 100) undoStack.value.shift();
  redoStack.value = [];
};

let historyBaseline = '';

const markDirty = () => {
  if (mode.value === 'editor' && historyBaseline && historyBaseline !== snapshot()) {
    pushHistory(historyBaseline);
  }
  historyBaseline = snapshot();
  dirty.value = true;
  changeVersion += 1;
  scheduleAutosave();
};

const scheduleAutosave = () => {
  if (autosaveTimer !== null) window.clearTimeout(autosaveTimer);
  autosaveTimer = window.setTimeout(() => {
    if (dirty.value && status.value !== 'PUBLISHED') void save(true);
  }, 2500);
};

const commitChange = () => {
  markDirty();
};

const recordAndDirty = (before: string) => {
  if (before !== snapshot()) {
    historyBaseline = before;
    markDirty();
  }
};

const undo = () => {
  const previous = undoStack.value.pop();
  if (!previous || !editorSource.value) return;
  redoStack.value.push(snapshot());
  editorSource.value = JSON.parse(previous) as EditorSource;
  selectedChair.value = null;
  pruneSelection();
  historyBaseline = previous;
  dirty.value = true;
  changeVersion += 1;
  scheduleAutosave();
};

const redo = () => {
  const next = redoStack.value.pop();
  if (!next || !editorSource.value) return;
  undoStack.value.push(snapshot());
  editorSource.value = JSON.parse(next) as EditorSource;
  selectedChair.value = null;
  pruneSelection();
  historyBaseline = next;
  dirty.value = true;
  changeVersion += 1;
  scheduleAutosave();
};

const pruneSelection = () => {
  const ids = new Set(editorSource.value?.objects.map((object) => object.id) || []);
  selectedIds.value = new Set([...selectedIds.value].filter((id) => ids.has(id)));
};

const selectTool = (next: Tool) => {
  tool.value = next;
  if (next === 'row' && editorSource.value) {
    rowOptions.rowNumber = nextTableNumber(editorSource.value.objects);
  }
};

const selectOnly = (id: string) => {
  selectedIds.value = new Set([id]);
  selectedChair.value = null;
  panelTab.value = 'properties';
};

// ---------- Загрузка и сохранение ----------

const load = async () => {
  loading.value = true;
  loadError.value = '';
  try {
    const response = await fetchHallSchemeSource(schemeId.value);
    name.value = response.name;
    status.value = response.status;
    mode.value = response.mode;
    layout.value = response.layout || null;
    savedSvg.value = response.svg || '';
    if (response.mode === 'import') {
      importSource.value = response.source as ImportSource;
    } else {
      const source = response.source as EditorSource;
      if (!Array.isArray(source.objects)) source.objects = [];
      editorSource.value = source;
    }
    dirty.value = false;
    undoStack.value = [];
    redoStack.value = [];
    historyBaseline = snapshot();
  } catch (err) {
    loadError.value = messageOf(err);
  } finally {
    loading.value = false;
  }
  // Холст появляется только после окончания загрузки, поэтому масштаб подгоняется после этого.
  await nextTick();
  fitToScreen();
};

const currentSource = (): SchemeSource | null => (mode.value === 'import' ? importSource.value : editorSource.value);

const save = async (automatic: boolean) => {
  const source = currentSource();
  if (!source || saving.value) return;
  if (mode.value === 'import' && markupEditor.value) {
    importSource.value = markupEditor.value.getSource();
  }
  const versionAtStart = changeVersion;
  saving.value = true;
  saveError.value = '';
  try {
    const response = await saveHallSchemeSource(schemeId.value, currentSource() as SchemeSource);
    layout.value = response.layout || null;
    savedSvg.value = response.svg || '';
    status.value = response.status;
    if (versionAtStart === changeVersion) {
      dirty.value = false;
    } else {
      markDirty();
    }
    lastSavedAt.value = new Date();
  } catch (err) {
    saveError.value = messageOf(err);
    if (!automatic) panelTab.value = 'issues';
  } finally {
    saving.value = false;
  }
};

const publish = async () => {
  try {
    if (dirty.value) await save(false);
    if (dirty.value) return;
    const saved = await changeHallSchemeStatus(schemeId.value, 'publish');
    status.value = saved.status;
  } catch (err) {
    saveError.value = messageOf(err);
  }
};

const onImportChange = (source: ImportSource) => {
  importSource.value = source;
  markDirty();
};

const openPreview = async () => {
  if (dirty.value) await save(false);
  let svg = savedSvg.value;
  if (!svg) {
    try {
      const blob = await fetchHallSchemeSvg(schemeId.value);
      svg = await blob.text();
    } catch {
      svg = '';
    }
  }
  const doc = new DOMParser().parseFromString(svg || '<svg xmlns="http://www.w3.org/2000/svg"></svg>', 'image/svg+xml');
  doc.querySelectorAll('[data-seat-id], [data-table], [data-chair]').forEach((element) => {
    element.setAttribute('stroke', '#0d6efd');
    element.setAttribute('stroke-width', '3');
    const title = doc.createElementNS('http://www.w3.org/2000/svg', 'title');
    const table = element.getAttribute('data-table');
    const chair = element.getAttribute('data-chair');
    const seatId = element.getAttribute('data-seat-id');
    if (table === '0') title.textContent = 'Танцпол';
    else if (chair) title.textContent = `Стол или ряд ${table}, место ${chair}`;
    else if (seatId) title.textContent = `Место, data-seat-id=${seatId}`;
    else title.textContent = `Стол ${table}`;
    element.appendChild(title);
  });
  previewSvg.value = new XMLSerializer().serializeToString(doc.documentElement);
  previewOpen.value = true;
};

// ---------- Масштаб ----------

const setZoom = (value: number) => {
  zoom.value = Math.min(4, Math.max(0.03, value));
};

const zoomBy = (factor: number) => setZoom(zoom.value * factor);

const fitToScreen = () => {
  if (!viewport.value || !editorSource.value) return;
  const width = viewport.value.clientWidth - 48;
  const height = viewport.value.clientHeight - 48;
  if (width <= 0 || height <= 0) return;
  setZoom(Math.min(width / editorSource.value.width, height / editorSource.value.height));
  viewport.value.scrollTo({ left: 0, top: 0 });
};

const onWheel = (event: WheelEvent) => {
  if (!(event.ctrlKey || event.metaKey)) return;
  event.preventDefault();
  zoomBy(event.deltaY < 0 ? 1.1 : 1 / 1.1);
};

// ---------- Взаимодействие с холстом ----------

type DragState =
  | { kind: 'move'; before: string; startX: number; startY: number; origins: Map<string, { x: number; y: number; x2?: number; y2?: number }>; moved: boolean }
  | { kind: 'chair'; before: string; objectId: string; index: number; moved: boolean }
  | { kind: 'resize'; before: string; handle: string; objectId: string; origin: SchemeObject; moved: boolean }
  | { kind: 'rotate'; before: string; objectId: string; moved: boolean }
  | { kind: 'marquee'; startX: number; startY: number; additive: boolean; initial: Set<string> }
  | { kind: 'draw'; startX: number; startY: number }
  | { kind: 'pan'; startX: number; startY: number; scrollLeft: number; scrollTop: number };

let drag: DragState | null = null;

const onViewportPointerDown = (event: PointerEvent) => {
  if (event.button === 1 || spacePressed.value || tool.value === 'pan') {
    if (!viewport.value) return;
    event.preventDefault();
    drag = {
      kind: 'pan',
      startX: event.clientX,
      startY: event.clientY,
      scrollLeft: viewport.value.scrollLeft,
      scrollTop: viewport.value.scrollTop
    };
    window.addEventListener('pointermove', onPanMove);
    window.addEventListener('pointerup', onPanEnd, { once: true });
  }
};

const onPanMove = (event: PointerEvent) => {
  if (!drag || drag.kind !== 'pan' || !viewport.value) return;
  viewport.value.scrollLeft = drag.scrollLeft - (event.clientX - drag.startX);
  viewport.value.scrollTop = drag.scrollTop - (event.clientY - drag.startY);
};

const onPanEnd = () => {
  window.removeEventListener('pointermove', onPanMove);
  if (drag?.kind === 'pan') drag = null;
};

const findObject = (id: string) => editorSource.value?.objects.find((object) => object.id === id);

const addObject = (object: SchemeObject) => {
  if (!editorSource.value) return;
  const before = snapshot();
  editorSource.value.objects.push(object);
  selectedIds.value = new Set([object.id]);
  selectedChair.value = null;
  recordAndDirty(before);
};

const onCanvasPointerDown = (event: PointerEvent) => {
  if (!editorSource.value || event.button !== 0) return;
  if (spacePressed.value || tool.value === 'pan') return;
  const point = toCanvasPoint(event);
  const target = event.target as Element;
  svgEl.value?.setPointerCapture(event.pointerId);

  const handle = target.getAttribute?.('data-handle');
  if (handle && singleSelected.value && tool.value === 'select') {
    drag = handle === 'rotate'
      ? { kind: 'rotate', before: snapshot(), objectId: singleSelected.value.id, moved: false }
      : { kind: 'resize', before: snapshot(), handle, objectId: singleSelected.value.id, origin: clone(singleSelected.value), moved: false };
    return;
  }

  if (tool.value !== 'select') {
    startDrawing(point);
    return;
  }

  const objectElement = target.closest?.('[data-object-id]') as Element | null;
  const objectId = objectElement?.getAttribute('data-object-id');
  if (!objectId) {
    if (!event.shiftKey) {
      selectedIds.value = new Set();
      selectedChair.value = null;
    }
    drag = { kind: 'marquee', startX: point.x, startY: point.y, additive: event.shiftKey, initial: new Set(selectedIds.value) };
    marquee.value = { x: point.x, y: point.y, width: 0, height: 0 };
    return;
  }

  const chairIndexAttr = target.getAttribute?.('data-chair-index');
  if (chairIndexAttr !== null && chairIndexAttr !== undefined && selectedIds.value.has(objectId) && selectedIds.value.size === 1 && !event.shiftKey) {
    const index = Number(chairIndexAttr);
    selectedChair.value = { objectId, index };
    drag = { kind: 'chair', before: snapshot(), objectId, index, moved: false };
    panelTab.value = 'properties';
    return;
  }

  selectedChair.value = null;
  if (event.shiftKey) {
    const next = new Set(selectedIds.value);
    if (next.has(objectId)) next.delete(objectId);
    else next.add(objectId);
    selectedIds.value = next;
  } else if (!selectedIds.value.has(objectId)) {
    selectedIds.value = new Set([objectId]);
  }
  panelTab.value = 'properties';

  if (!selectedIds.value.has(objectId)) return;
  const origins = new Map<string, { x: number; y: number; x2?: number; y2?: number }>();
  selectedObjects.value.forEach((object) => origins.set(object.id, { x: object.x, y: object.y, x2: object.x2, y2: object.y2 }));
  drag = { kind: 'move', before: snapshot(), startX: point.x, startY: point.y, origins, moved: false };
};

const startDrawing = (point: { x: number; y: number }) => {
  if (!editorSource.value) return;
  const x = snap(point.x);
  const y = snap(point.y);
  if (tool.value === 'table') {
    addObject(createTable(x, y, nextTableNumber(editorSource.value.objects), tableOptions.chairs, tableOptions.shape));
    tool.value = 'select';
    return;
  }
  if (tool.value === 'seat') {
    const row = rowOptions.rowNumber || nextTableNumber(editorSource.value.objects);
    const used = editorSource.value.objects
      .filter((object) => object.type === 'seat' && object.rowNumber === row)
      .map((object) => object.seatNumber || 0);
    const seatNumber = used.length ? Math.max(...used) + 1 : 1;
    const size = rowOptions.size || 38;
    addObject(createSeat(x - size / 2, y - size / 2, row, seatNumber, size));
    return;
  }
  if (tool.value === 'text') {
    const text = window.prompt('Текст подписи', 'Сцена');
    if (text) addObject(createText(x, y, text));
    tool.value = 'select';
    return;
  }
  if (tool.value === 'row') {
    rowDraft.value = { x1: x, y1: y, x2: x, y2: y };
  }
  drag = { kind: 'draw', startX: x, startY: y };
};

const onCanvasPointerMove = (event: PointerEvent) => {
  if (!drag || !editorSource.value) return;
  const point = toCanvasPoint(event);

  if (drag.kind === 'move') {
    let dx = point.x - drag.startX;
    let dy = point.y - drag.startY;
    if (Math.abs(dx) + Math.abs(dy) > 0.5) drag.moved = true;
    const first = drag.origins.values().next().value;
    if (first && snapToGrid.value) {
      dx = snap(first.x + dx) - first.x;
      dy = snap(first.y + dy) - first.y;
    }
    drag.origins.forEach((origin, id) => {
      const object = findObject(id);
      if (!object) return;
      object.x = origin.x;
      object.y = origin.y;
      if (object.type === 'line') {
        object.x2 = origin.x2;
        object.y2 = origin.y2;
      }
      moveObject(object, dx, dy);
    });
    return;
  }

  if (drag.kind === 'chair') {
    const object = findObject(drag.objectId);
    const chair = object?.chairs?.[drag.index];
    if (!object || !chair) return;
    const angle = (-(object.rotation || 0) * Math.PI) / 180;
    const cx = object.x + object.width / 2;
    const cy = object.y + object.height / 2;
    const px = point.x - cx;
    const py = point.y - cy;
    chair.dx = Math.round((px * Math.cos(angle) - py * Math.sin(angle)) * 100) / 100;
    chair.dy = Math.round((px * Math.sin(angle) + py * Math.cos(angle)) * 100) / 100;
    drag.moved = true;
    return;
  }

  if (drag.kind === 'resize') {
    const object = findObject(drag.objectId);
    if (!object) return;
    resizeObject(object, drag.origin, drag.handle, point, event.shiftKey);
    drag.moved = true;
    return;
  }

  if (drag.kind === 'rotate') {
    const object = findObject(drag.objectId);
    if (!object) return;
    const cx = object.x + object.width / 2;
    const cy = object.y + object.height / 2;
    let angle = (Math.atan2(point.y - cy, point.x - cx) * 180) / Math.PI + 90;
    if (event.shiftKey) angle = Math.round(angle / 15) * 15;
    object.rotation = Math.round(((angle % 360) + 360) % 360);
    drag.moved = true;
    return;
  }

  if (drag.kind === 'marquee') {
    marquee.value = {
      x: Math.min(drag.startX, point.x),
      y: Math.min(drag.startY, point.y),
      width: Math.abs(point.x - drag.startX),
      height: Math.abs(point.y - drag.startY)
    };
    return;
  }

  if (drag.kind === 'draw') {
    const x2 = snap(point.x);
    const y2 = snap(point.y);
    if (tool.value === 'row') {
      rowDraft.value = { x1: drag.startX, y1: drag.startY, x2, y2 };
      return;
    }
    const x = Math.min(drag.startX, x2);
    const y = Math.min(drag.startY, y2);
    let width = Math.abs(x2 - drag.startX);
    let height = Math.abs(y2 - drag.startY);
    if (event.shiftKey && tool.value !== 'line') {
      const size = Math.max(width, height);
      width = size;
      height = size;
    }
    if (tool.value === 'line') draftShape.value = createLine(drag.startX, drag.startY, x2, y2);
    else if (tool.value === 'ellipse') draftShape.value = createEllipse(x, y, width, height);
    else if (tool.value === 'dancefloor') draftShape.value = createDanceFloor(x, y, width, height);
    else if (tool.value === 'zone') draftShape.value = createZone(x, y, width, height, 'Зона', 1);
    else draftShape.value = createRect(x, y, width, height, tool.value === 'rounded');
  }
};

const resizeObject = (object: SchemeObject, origin: SchemeObject, handle: string, point: { x: number; y: number }, keepRatio: boolean) => {
  const angle = ((origin.rotation || 0) * Math.PI) / 180;
  const cx = origin.x + origin.width / 2;
  const cy = origin.y + origin.height / 2;
  const localX = cx + (point.x - cx) * Math.cos(-angle) - (point.y - cy) * Math.sin(-angle);
  const localY = cy + (point.x - cx) * Math.sin(-angle) + (point.y - cy) * Math.cos(-angle);

  const left = origin.x;
  const top = origin.y;
  const right = origin.x + origin.width;
  const bottom = origin.y + origin.height;
  const anchorX = handle.includes('w') ? right : left;
  const anchorY = handle.includes('n') ? bottom : top;
  let width = Math.max(4, Math.abs(snap(localX) - anchorX));
  let height = Math.max(4, Math.abs(snap(localY) - anchorY));
  if (keepRatio && origin.height > 0) {
    const ratio = origin.width / origin.height;
    if (width / height > ratio) height = width / ratio;
    else width = height * ratio;
  }
  const newLeft = handle.includes('w') ? anchorX - width : anchorX;
  const newTop = handle.includes('n') ? anchorY - height : anchorY;
  const newCx = newLeft + width / 2;
  const newCy = newTop + height / 2;
  const worldCx = cx + (newCx - cx) * Math.cos(angle) - (newCy - cy) * Math.sin(angle);
  const worldCy = cy + (newCx - cx) * Math.sin(angle) + (newCy - cy) * Math.cos(angle);

  const scaleX = origin.width ? width / origin.width : 1;
  const scaleY = origin.height ? height / origin.height : 1;
  object.width = width;
  object.height = height;
  object.x = worldCx - width / 2;
  object.y = worldCy - height / 2;
  if (object.type === 'table' && object.chairs) {
    object.chairs = (origin.chairs || []).map((chair) => ({
      number: chair.number,
      dx: chair.dx * scaleX,
      dy: chair.dy * scaleY
    }));
  }
  if (object.type === 'text' && origin.fontSize) {
    object.fontSize = Math.max(4, origin.fontSize * scaleY);
  }
};

const onCanvasPointerUp = (event: PointerEvent) => {
  if (!drag || !editorSource.value) return;
  const current = drag;
  drag = null;
  try {
    svgEl.value?.releasePointerCapture(event.pointerId);
  } catch {
    // Указатель уже освобождён.
  }

  if (current.kind === 'move' || current.kind === 'chair' || current.kind === 'resize' || current.kind === 'rotate') {
    if (current.moved) recordAndDirty(current.before);
    return;
  }

  if (current.kind === 'marquee') {
    const box = marquee.value;
    marquee.value = null;
    if (!box || (box.width < 3 && box.height < 3)) return;
    const next = current.additive ? new Set(current.initial) : new Set<string>();
    editorSource.value.objects.forEach((object) => {
      const bounds = objectBounds(object);
      const intersects = bounds.x < box.x + box.width && bounds.x + bounds.width > box.x
        && bounds.y < box.y + box.height && bounds.y + bounds.height > box.y;
      if (intersects) next.add(object.id);
    });
    selectedIds.value = next;
    return;
  }

  if (current.kind === 'draw') {
    if (tool.value === 'row') {
      const draft = rowDraft.value;
      rowDraft.value = null;
      if (!draft) return;
      const before = snapshot();
      const count = Math.max(1, Math.min(99, Math.round(rowOptions.count || 1)));
      const size = Math.max(4, rowOptions.size || 38);
      const length = Math.hypot(draft.x2 - draft.x1, draft.y2 - draft.y1);
      const created: string[] = [];
      for (let i = 0; i < count; i++) {
        const t = count === 1 ? 0.5 : i / (count - 1);
        const distance = length < size ? i * (size + 10) : t * length;
        const ratio = length < size ? 0 : distance / length;
        const cx = length < size ? draft.x1 + distance : draft.x1 + (draft.x2 - draft.x1) * ratio;
        const cy = length < size ? draft.y1 : draft.y1 + (draft.y2 - draft.y1) * ratio;
        const seat = createSeat(cx - size / 2, cy - size / 2, rowOptions.rowNumber, (rowOptions.start || 1) + i, size);
        editorSource.value.objects.push(seat);
        created.push(seat.id);
      }
      selectedIds.value = new Set(created);
      recordAndDirty(before);
      rowOptions.rowNumber = nextTableNumber(editorSource.value.objects);
      tool.value = 'select';
      return;
    }

    let shape = draftShape.value;
    draftShape.value = null;
    if (!shape || (shape.type !== 'line' && (shape.width < 4 || shape.height < 4))) {
      const defaults: Record<string, [number, number]> = {
        rect: [400, 240],
        rounded: [400, 240],
        ellipse: [240, 240],
        dancefloor: [500, 360],
        zone: [700, 500]
      };
      const [width, height] = defaults[tool.value] || [200, 200];
      if (tool.value === 'line') shape = createLine(current.startX, current.startY, current.startX + 300, current.startY);
      else if (tool.value === 'ellipse') shape = createEllipse(current.startX, current.startY, width, height);
      else if (tool.value === 'dancefloor') shape = createDanceFloor(current.startX, current.startY, width, height);
      else if (tool.value === 'zone') shape = createZone(current.startX, current.startY, width, height, 'Зона', 1);
      else shape = createRect(current.startX, current.startY, width, height, tool.value === 'rounded');
    }
    if (shape.type === 'zone') {
      const name = window.prompt('Название зоны или сектора', 'Партер');
      if (!name || !name.trim()) return;
      shape.zoneName = name.trim();
      shape.zoneNumber = nextZoneNumber(editorSource.value.objects);
      const before = snapshot();
      editorSource.value.objects.unshift(shape);
      selectedIds.value = new Set([shape.id]);
      selectedChair.value = null;
      recordAndDirty(before);
      tool.value = 'select';
      return;
    }
    addObject(shape);
    if (tool.value !== 'rect' && tool.value !== 'ellipse' && tool.value !== 'rounded') tool.value = 'select';
  }
};

const onDoubleClick = (event: MouseEvent) => {
  const element = (event.target as Element).closest?.('[data-object-id]');
  const object = element ? findObject(element.getAttribute('data-object-id') || '') : undefined;
  if (object?.type === 'text') {
    const before = snapshot();
    const text = window.prompt('Текст подписи', object.text || '');
    if (text !== null) {
      object.text = text;
      recordAndDirty(before);
    }
  }
};

// ---------- Операции с объектами ----------

const deleteSelected = () => {
  if (!editorSource.value || !selectedIds.value.size) return;
  const before = snapshot();
  editorSource.value.objects = editorSource.value.objects.filter((object) => !selectedIds.value.has(object.id));
  selectedIds.value = new Set();
  selectedChair.value = null;
  recordAndDirty(before);
};

const usedGroupNumbers = (objects: SchemeObject[]) => {
  const used = new Set<number>();
  objects.forEach((object) => {
    if (object.type === 'table' && object.tableNumber) used.add(object.tableNumber);
    if (object.type === 'seat' && object.rowNumber) used.add(object.rowNumber);
  });
  return used;
};

const nextFreeNumber = (used: Set<number>, from = 1) => {
  let number = Math.max(1, from);
  while (used.has(number)) number += 1;
  return number;
};

// Копии мест получают следующие свободные номера рядов, чтобы не повторять места исходного ряда.
const assignNextRowsToCopies = (copies: SchemeObject[], existing: SchemeObject[]) => {
  const seats = copies.filter((object) => object.type === 'seat');
  if (!seats.length) return;
  const zoneKey = (seat: SchemeObject, objects: SchemeObject[]) => zoneOfSeat(objects, seat)?.id || '';
  if (seats.length === 1) {
    const seat = seats[0];
    const zone = zoneKey(seat, existing);
    const usedSeats = existing
      .filter((object) => object.type === 'seat' && object.rowNumber === seat.rowNumber && zoneKey(object, existing) === zone)
      .map((object) => object.seatNumber || 0);
    const nextSeat = (usedSeats.length ? Math.max(...usedSeats) : 0) + 1;
    if (nextSeat <= 99) seat.seatNumber = nextSeat;
    return;
  }
  const zone = zoneKey(seats[0], existing);
  const zoneSeats = existing.filter((object) => object.type !== 'seat' || zoneKey(object, existing) === zone);
  const used = usedGroupNumbers([...zoneSeats, ...copies.filter((object) => object.type === 'table')]);
  const sourceRows = [...new Set(seats.map((seat) => seat.rowNumber || 0))].sort((a, b) => a - b);
  const mapping = new Map<number, number>();
  // Новый ряд идёт после ряда, который копируют, если этот номер ещё свободен.
  let candidate = Math.max(1, ...sourceRows.map((row) => row + 1));
  sourceRows.forEach((row) => {
    candidate = nextFreeNumber(used, candidate);
    mapping.set(row, candidate);
    used.add(candidate);
    candidate += 1;
  });
  seats.forEach((seat) => {
    seat.rowNumber = mapping.get(seat.rowNumber || 0);
  });
};

const cloneCopies = (objects: SchemeObject[], offset: number) => {
  const copies = objects.map((object) => {
    const copy = clone(object);
    copy.id = newId();
    moveObject(copy, offset, offset);
    return copy;
  });
  const used = usedGroupNumbers([...(editorSource.value?.objects || []), ...copies.filter((copy) => copy.type !== 'table')]);
  copies.forEach((copy) => {
    if (copy.type !== 'table') return;
    const number = nextFreeNumber(used);
    used.add(number);
    copy.tableNumber = number;
  });
  const copiedZones = copies.filter((copy) => copy.type === 'zone');
  if (copiedZones.length) {
    const usedZones = new Set(
      [...(editorSource.value?.objects || []), ...copies]
        .filter((object) => object.type === 'zone' && !copiedZones.includes(object))
        .map((object) => object.zoneNumber || 0)
    );
    copiedZones.forEach((zone) => {
      zone.zoneNumber = nextFreeNumber(usedZones);
      usedZones.add(zone.zoneNumber);
    });
  } else {
    assignNextRowsToCopies(copies, editorSource.value?.objects || []);
  }
  return copies;
};

// Несколько мест ставятся рядом с исходным рядом: под горизонтальным рядом или справа от вертикального.
const placeSeatCopiesBesideRow = (copies: SchemeObject[], source: SchemeObject[]) => {
  const seats = copies.filter((object) => object.type === 'seat');
  if (seats.length < 2 || seats.length !== copies.length) return false;
  const bounds = unionBounds(source.filter((object) => object.type === 'seat'));
  if (!bounds) return false;
  const gap = Math.max(20, gridSize.value);
  const vertical = bounds.height > bounds.width;
  copies.forEach((copy) => {
    if (vertical) moveObject(copy, bounds.width + gap, 0);
    else moveObject(copy, 0, bounds.height + gap);
  });
  return true;
};

const duplicateSelected = () => {
  if (!editorSource.value || !selectedObjects.value.length) return;
  const before = snapshot();
  const source = selectedObjects.value;
  const copies = cloneCopies(source, 40);
  if (placeSeatCopiesBesideRow(copies, source)) {
    copies.forEach((copy) => moveObject(copy, -40, -40));
  }
  editorSource.value.objects.push(...copies);
  selectedIds.value = new Set(copies.map((copy) => copy.id));
  selectedChair.value = null;
  recordAndDirty(before);
};

const duplicateAsNextRow = () => {
  if (!editorSource.value || !selectedSeats.value.length) return;
  const before = snapshot();
  const seats = selectedSeats.value;
  const copies = cloneCopies(seats, 0);
  if (!placeSeatCopiesBesideRow(copies, seats)) {
    const bounds = unionBounds(seats);
    const offsetY = bounds ? bounds.height + Math.max(20, gridSize.value) : 60;
    copies.forEach((copy) => moveObject(copy, 0, offsetY));
  }
  editorSource.value.objects.push(...copies);
  selectedIds.value = new Set(copies.map((copy) => copy.id));
  selectedChair.value = null;
  recordAndDirty(before);
};

const copySelected = () => {
  clipboard = selectedObjects.value.map((object) => clone(object));
};

const pasteClipboard = () => {
  if (!editorSource.value || !clipboard.length) return;
  const before = snapshot();
  const copies = cloneCopies(clipboard, 40);
  if (placeSeatCopiesBesideRow(copies, clipboard)) {
    copies.forEach((copy) => moveObject(copy, -40, -40));
  }
  editorSource.value.objects.push(...copies);
  selectedIds.value = new Set(copies.map((copy) => copy.id));
  clipboard = copies.map((copy) => clone(copy));
  recordAndDirty(before);
};

const reorder = (direction: 'front' | 'back' | 'up' | 'down') => {
  if (!editorSource.value || !selectedIds.value.size) return;
  const before = snapshot();
  const objects = editorSource.value.objects;
  const selected = objects.filter((object) => selectedIds.value.has(object.id));
  if (direction === 'front' || direction === 'back') {
    const rest = objects.filter((object) => !selectedIds.value.has(object.id));
    editorSource.value.objects = direction === 'front' ? [...rest, ...selected] : [...selected, ...rest];
  } else if (direction === 'up') {
    for (let i = objects.length - 2; i >= 0; i--) {
      if (selectedIds.value.has(objects[i].id) && !selectedIds.value.has(objects[i + 1].id)) {
        [objects[i], objects[i + 1]] = [objects[i + 1], objects[i]];
      }
    }
  } else {
    for (let i = 1; i < objects.length; i++) {
      if (selectedIds.value.has(objects[i].id) && !selectedIds.value.has(objects[i - 1].id)) {
        [objects[i], objects[i - 1]] = [objects[i - 1], objects[i]];
      }
    }
  }
  recordAndDirty(before);
};

const align = (mode: 'left' | 'centerX' | 'right' | 'top' | 'centerY' | 'bottom') => {
  const bounds = unionBounds(selectedObjects.value);
  if (!bounds) return;
  const before = snapshot();
  selectedObjects.value.forEach((object) => {
    const box = objectBounds(object);
    let dx = 0;
    let dy = 0;
    if (mode === 'left') dx = bounds.x - box.x;
    if (mode === 'right') dx = bounds.x + bounds.width - (box.x + box.width);
    if (mode === 'centerX') dx = bounds.x + bounds.width / 2 - (box.x + box.width / 2);
    if (mode === 'top') dy = bounds.y - box.y;
    if (mode === 'bottom') dy = bounds.y + bounds.height - (box.y + box.height);
    if (mode === 'centerY') dy = bounds.y + bounds.height / 2 - (box.y + box.height / 2);
    moveObject(object, dx, dy);
  });
  recordAndDirty(before);
};

const distribute = (axis: 'x' | 'y') => {
  const objects = [...selectedObjects.value];
  if (objects.length < 3) return;
  const before = snapshot();
  objects.sort((a, b) => {
    const ba = objectBounds(a);
    const bb = objectBounds(b);
    return axis === 'x' ? ba.x + ba.width / 2 - (bb.x + bb.width / 2) : ba.y + ba.height / 2 - (bb.y + bb.height / 2);
  });
  const center = (object: SchemeObject) => {
    const box = objectBounds(object);
    return axis === 'x' ? box.x + box.width / 2 : box.y + box.height / 2;
  };
  const first = center(objects[0]);
  const last = center(objects[objects.length - 1]);
  const step = (last - first) / (objects.length - 1);
  objects.forEach((object, index) => {
    const delta = first + step * index - center(object);
    moveObject(object, axis === 'x' ? delta : 0, axis === 'y' ? delta : 0);
  });
  recordAndDirty(before);
};

const changeChairCount = (event: Event) => {
  const object = singleSelected.value;
  if (!object) return;
  const count = Math.max(0, Math.min(99, Number((event.target as HTMLInputElement).value) || 0));
  const before = snapshot();
  const arranged = arrangeChairs(count, object.width, object.height, object.chairRadius || 19, object.shape || 'circle');
  const existing = object.chairs || [];
  object.chairs = arranged.map((chair, index) => existing[index] ? { ...existing[index], number: index + 1 } : chair);
  selectedChair.value = null;
  recordAndDirty(before);
};

const rearrangeChairs = () => {
  const object = singleSelected.value;
  if (!object || object.type !== 'table') return;
  const before = snapshot();
  object.chairs = arrangeChairs(object.chairs?.length || 0, object.width, object.height, object.chairRadius || 19, object.shape || 'circle');
  recordAndDirty(before);
};

const changeChairNumber = (event: Event) => {
  const object = singleSelected.value;
  if (!object?.chairs || !selectedChair.value) return;
  const chair = object.chairs[selectedChair.value.index];
  if (!chair) return;
  const before = snapshot();
  chair.number = Number((event.target as HTMLInputElement).value) || 0;
  recordAndDirty(before);
};

const changeObjectSize = (field: 'width' | 'height', event: Event) => {
  const object = singleSelected.value;
  if (!object) return;
  const value = Math.max(1, Number((event.target as HTMLInputElement).value) || 1);
  const before = snapshot();
  const ratio = object[field] ? value / object[field] : 1;
  if (object.type === 'table' && object.chairs) {
    object.chairs = object.chairs.map((chair) => ({
      ...chair,
      dx: field === 'width' ? chair.dx * ratio : chair.dx,
      dy: field === 'height' ? chair.dy * ratio : chair.dy
    }));
  }
  object[field] = value;
  recordAndDirty(before);
};

const changeCanvasSize = (field: 'width' | 'height', event: Event) => {
  if (!editorSource.value) return;
  const value = Math.min(20000, Math.max(100, Number((event.target as HTMLInputElement).value) || 100));
  const before = snapshot();
  editorSource.value[field] = value;
  recordAndDirty(before);
  nextTick(fitToScreen);
};

const colorValue = (value?: string) => (/^#[0-9a-fA-F]{6}$/.test(value || '') ? (value as string) : '#000000');

const setColor = (field: 'fill' | 'stroke', event: Event) => {
  if (!singleSelected.value) return;
  singleSelected.value[field] = (event.target as HTMLInputElement).value;
};

const loadBackground = (event: Event) => {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file || !editorSource.value) return;
  if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type)) {
    saveError.value = 'Фон должен быть изображением PNG, JPEG или WebP';
    return;
  }
  const reader = new FileReader();
  reader.onload = () => {
    const image = new Image();
    image.onload = () => {
      if (!editorSource.value) return;
      const maxSide = 2400;
      const scale = Math.min(1, maxSide / Math.max(image.width, image.height));
      const canvas = document.createElement('canvas');
      canvas.width = Math.max(1, Math.round(image.width * scale));
      canvas.height = Math.max(1, Math.round(image.height * scale));
      const context = canvas.getContext('2d');
      if (!context) return;
      context.drawImage(image, 0, 0, canvas.width, canvas.height);
      const dataUrl = file.type === 'image/png' ? canvas.toDataURL('image/png') : canvas.toDataURL('image/jpeg', 0.85);
      const before = snapshot();
      editorSource.value.background = { dataUrl, visible: true, opacity: 0.6, export: false };
      selectedIds.value = new Set();
      recordAndDirty(before);
    };
    image.src = String(reader.result);
  };
  reader.readAsDataURL(file);
};

const removeBackground = () => {
  if (!editorSource.value) return;
  const before = snapshot();
  editorSource.value.background = null;
  recordAndDirty(before);
};

const objectIdForElement = (index: number): string | null => {
  if (!savedSvg.value) return null;
  const doc = new DOMParser().parseFromString(savedSvg.value, 'image/svg+xml');
  const list: Element[] = [];
  const collect = (element: Element) => {
    list.push(element);
    Array.from(element.children).forEach(collect);
  };
  collect(doc.documentElement);
  let element: Element | null = list[index] || null;
  while (element) {
    const id = element.getAttribute('data-object-id');
    if (id) return id;
    element = element.parentElement;
  }
  return null;
};

const selectIssue = (issue: SchemeIssue) => {
  const ids = new Set<string>();
  (issue.targets || []).forEach((target) => {
    if (target.startsWith('object:')) {
      ids.add(target.slice('object:'.length));
    } else if (target.startsWith('element:')) {
      const id = objectIdForElement(Number(target.slice('element:'.length)));
      if (id) ids.add(id);
    }
  });
  if (ids.size) {
    selectedIds.value = new Set(ids);
    selectedChair.value = null;
    panelTab.value = 'properties';
  }
};

// ---------- Клавиатура ----------

const isTyping = (event: KeyboardEvent) => {
  const target = event.target as HTMLElement | null;
  return !!target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.tagName === 'SELECT' || target.isContentEditable);
};

const onKeyDown = (event: KeyboardEvent) => {
  if (mode.value !== 'editor' || previewOpen.value) return;
  if (event.code === 'Space' && !isTyping(event)) {
    spacePressed.value = true;
    event.preventDefault();
    return;
  }
  if (isTyping(event)) return;
  const meta = event.ctrlKey || event.metaKey;
  const key = event.key.toLowerCase();
  if (meta && key === 'z') {
    event.preventDefault();
    if (event.shiftKey) redo();
    else undo();
  } else if (meta && key === 'y') {
    event.preventDefault();
    redo();
  } else if (meta && key === 's') {
    event.preventDefault();
    void save(false);
  } else if (meta && key === 'c') {
    copySelected();
  } else if (meta && key === 'v') {
    pasteClipboard();
  } else if (meta && key === 'd') {
    event.preventDefault();
    duplicateSelected();
  } else if (meta && key === 'a' && editorSource.value) {
    event.preventDefault();
    selectedIds.value = new Set(editorSource.value.objects.map((object) => object.id));
  } else if (event.key === 'Delete' || event.key === 'Backspace') {
    if (selectedIds.value.size) {
      event.preventDefault();
      deleteSelected();
    }
  } else if (event.key === 'Escape') {
    selectedIds.value = new Set();
    selectedChair.value = null;
    tool.value = 'select';
  } else if (event.key.startsWith('Arrow') && selectedObjects.value.length) {
    event.preventDefault();
    const step = (event.shiftKey ? 10 : 1) * (snapToGrid.value ? gridSize.value : 1);
    const before = snapshot();
    const dx = event.key === 'ArrowLeft' ? -step : event.key === 'ArrowRight' ? step : 0;
    const dy = event.key === 'ArrowUp' ? -step : event.key === 'ArrowDown' ? step : 0;
    selectedObjects.value.forEach((object) => moveObject(object, dx, dy));
    recordAndDirty(before);
  } else if (!meta && key === 'v') {
    tool.value = 'select';
  }
};

const onKeyUp = (event: KeyboardEvent) => {
  if (event.code === 'Space') spacePressed.value = false;
};

const onBeforeUnload = (event: BeforeUnloadEvent) => {
  if (dirty.value) {
    event.preventDefault();
    event.returnValue = '';
  }
};

onBeforeRouteLeave(() => {
  if (dirty.value && !window.confirm('Есть несохранённые изменения. Уйти со страницы без сохранения?')) {
    return false;
  }
  return true;
});

watch(schemeId, () => {
  void load();
});

onMounted(() => {
  void load();
  window.addEventListener('keydown', onKeyDown);
  window.addEventListener('keyup', onKeyUp);
  window.addEventListener('beforeunload', onBeforeUnload);
  window.addEventListener('resize', onResize);
});

onBeforeUnmount(() => {
  if (autosaveTimer !== null) window.clearTimeout(autosaveTimer);
  window.removeEventListener('keydown', onKeyDown);
  window.removeEventListener('keyup', onKeyUp);
  window.removeEventListener('beforeunload', onBeforeUnload);
  window.removeEventListener('resize', onResize);
  window.removeEventListener('pointermove', onPanMove);
});
</script>

<style scoped>
.scheme-editor {
  display: flex;
  flex-direction: column;
  height: 100vh;
  min-height: 560px;
  background: #f1f3f5;
}

.editor-topbar {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 52px;
  padding: 8px 12px;
  background: #0b0b0b;
  color: #fff;
  flex-wrap: wrap;
}

.editor-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 36px;
  padding: 0 12px;
  border: 1px solid transparent;
  border-radius: 12px;
  font-size: 0.84rem;
  font-weight: 600;
  text-decoration: none;
  cursor: pointer;
}

.editor-btn--ghost {
  border-color: #3a3a3a;
  background: transparent;
  color: #fff;
}

.editor-btn--ghost:hover:not(:disabled) {
  border-color: #dbff06;
  background: #dbff06;
  color: #000;
}

.editor-btn--primary {
  background: #dbff06;
  color: #000;
}

.editor-btn--primary:hover:not(:disabled) {
  background: #fff;
  color: #000;
}

.editor-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.editor-status {
  display: inline-flex;
  margin-left: 8px;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 0.74rem;
  font-weight: 700;
}

.editor-status--live {
  background: #dbff06;
  color: #000;
}

.editor-status--draft {
  background: #333;
  color: #ddd;
}

.editor-title {
  flex: 1;
  min-width: 200px;
}

.save-state {
  font-size: 0.8rem;
  color: #ced4da;
}

.editor-body {
  display: flex;
  flex: 1;
  min-height: 0;
}

.editor-tools {
  width: 46px;
  flex-shrink: 0;
  background: #fff;
  border-right: 1px solid #dee2e6;
  overflow-y: auto;
  padding: 6px 4px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}

.tool-button,
.tool-file {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 34px;
  border: 1px solid transparent;
  background: transparent;
  border-radius: 7px;
  padding: 0;
  cursor: pointer;
  color: #495057;
  transition: background-color 0.12s, color 0.12s;
}

.tool-button i,
.tool-file i {
  font-size: 1.05rem;
}

.tool-group-start {
  margin-top: 7px;
  position: relative;
}

.tool-group-start::before {
  content: '';
  position: absolute;
  top: -5px;
  left: 6px;
  right: 6px;
  border-top: 1px solid #e9ecef;
}

.tool-button:hover,
.tool-file:hover {
  background: #f1f3f5;
}

.tool-button.active {
  background: #e7f1ff;
  border-color: #0d6efd;
  color: #0d6efd;
}

.editor-tools hr {
  width: 24px;
  margin: 4px 0;
}

.editor-canvas-area {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.canvas-toolbar {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 38px;
  padding: 3px 10px;
  background: #fff;
  border-bottom: 1px solid #dee2e6;
  flex-wrap: nowrap;
}

.toolbar-help {
  color: #6c757d;
  font-size: 1rem;
  cursor: help;
}

.zoom-label {
  min-width: 48px;
  text-align: center;
  font-size: 0.85rem;
}

.grid-size {
  width: 70px;
}

.canvas-viewport {
  flex: 1;
  overflow: auto;
  padding: 16px;
  background:
    linear-gradient(45deg, #e9ecef 25%, transparent 25%) 0 0 / 20px 20px,
    linear-gradient(-45deg, #e9ecef 25%, transparent 25%) 0 10px / 20px 20px,
    linear-gradient(45deg, transparent 75%, #e9ecef 75%) 10px -10px / 20px 20px,
    linear-gradient(-45deg, transparent 75%, #e9ecef 75%) -10px 0 / 20px 20px,
    #f8f9fa;
}

.canvas-viewport.panning {
  cursor: grab;
}

.canvas-viewport.drawing .canvas-svg {
  cursor: crosshair;
}

.canvas-svg {
  display: block;
  background: #fff;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.15);
  touch-action: none;
  user-select: none;
}

.editor-panel {
  width: 280px;
  flex-shrink: 0;
  background: #fff;
  border-left: 1px solid #dee2e6;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.panel-content {
  padding: 10px;
  overflow-y: auto;
  flex: 1;
  font-size: 0.85rem;
}

.panel-content :deep(.mb-3),
.panel-content .mb-3 {
  margin-bottom: 0.6rem !important;
}

.panel-content .mb-2 {
  margin-bottom: 0.4rem !important;
}

.panel-content .form-label {
  margin-bottom: 2px;
  font-size: 0.78rem;
  color: #495057;
}

.editor-panel .nav-tabs .nav-link {
  padding: 6px 10px;
  font-size: 0.85rem;
}

.order-buttons .btn {
  width: 36px;
}

.layer-item {
  display: block;
  width: 100%;
  text-align: left;
  border: 0;
  background: transparent;
  padding: 6px 8px;
  border-radius: 4px;
  font-size: 0.85rem;
}

.layer-item:hover {
  background: #f1f3f5;
}

.layer-item.active {
  background: #e7f1ff;
}

.issue {
  display: block;
  width: 100%;
  text-align: left;
  border: 1px solid;
  border-radius: 6px;
  padding: 6px 8px;
  margin-bottom: 6px;
  font-size: 0.82rem;
}

.issue-error {
  border-color: #f1aeb5;
  background: #f8d7da;
  color: #58151c;
}

.issue-warning {
  border-color: #ffe69c;
  background: #fff3cd;
  color: #664d03;
}

.preview-backdrop {
  position: fixed;
  inset: 0;
  z-index: 2000;
  background: rgba(0, 0, 0, 0.55);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 20px;
}

.preview-dialog {
  background: #fff;
  border-radius: 8px;
  width: min(1300px, 100%);
  max-height: calc(100vh - 40px);
  padding: 16px;
  display: flex;
  flex-direction: column;
}

.preview-svg {
  overflow: auto;
  border: 1px solid #dee2e6;
  background: #fff;
}

.preview-svg :deep(svg) {
  width: 100%;
  height: auto;
  display: block;
}

:global(jdiv) {
  display: none !important;
}
</style>
