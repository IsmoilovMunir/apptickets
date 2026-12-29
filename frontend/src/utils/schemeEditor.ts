export type SchemeObjectType = 'rect' | 'ellipse' | 'line' | 'text' | 'table' | 'seat' | 'dancefloor' | 'zone';

export interface ChairPosition {
  number: number;
  dx: number;
  dy: number;
}

export interface SchemeObject {
  id: string;
  type: SchemeObjectType;
  x: number;
  y: number;
  width: number;
  height: number;
  rotation: number;
  fill: string;
  stroke: string;
  strokeWidth: number;
  opacity: number;
  radius?: number;
  x2?: number;
  y2?: number;
  text?: string;
  fontSize?: number;
  tableNumber?: number;
  shape?: 'circle' | 'rect';
  chairRadius?: number;
  chairFill?: string;
  chairs?: ChairPosition[];
  showNumber?: boolean;
  rowNumber?: number;
  seatNumber?: number;
  capacity?: number;
  label?: string;
  zoneName?: string;
  zoneNumber?: number;
}

export interface SchemeBackground {
  dataUrl: string;
  visible: boolean;
  opacity: number;
  export: boolean;
}

export interface EditorSource {
  version: number;
  mode: 'editor';
  width: number;
  height: number;
  background?: SchemeBackground | null;
  objects: SchemeObject[];
}

export type MarkupKind = 'table' | 'seat' | 'dancefloor' | 'decoration';

export interface MarkupAssignment {
  kind: MarkupKind;
  table?: number;
  chair?: number;
  capacity?: number;
}

export interface ImportSource {
  version: number;
  mode: 'import';
  svg: string;
  assignments: Record<string, MarkupAssignment>;
}

export type SchemeSource = EditorSource | ImportSource;

export interface SchemeIssue {
  level: string;
  code: string;
  message: string;
  targets?: string[] | null;
}

export interface SchemeLayoutReport {
  tablesCount: number;
  seatsCount: number;
  hasDanceFloor: boolean;
  danceFloorElements: number;
  danceFloorCapacity?: number | null;
  unmarkedCircles: number;
  tables: Array<{ tableNumber: number; chairsCount: number; chairs: number[]; hasMarker: boolean }>;
  errors: SchemeIssue[];
  warnings: SchemeIssue[];
  publishable: boolean;
}

export interface SchemeSourceResponse {
  id: number;
  name: string;
  status: string;
  mode: 'editor' | 'import';
  version: number;
  source: SchemeSource;
  svg?: string | null;
  layout?: SchemeLayoutReport | null;
}

let idCounter = 0;
export const newId = (prefix = 'o') => {
  idCounter += 1;
  return `${prefix}${Date.now().toString(36)}${idCounter.toString(36)}`;
};

export const clone = <T>(value: T): T => JSON.parse(JSON.stringify(value)) as T;

export const emptyEditorSource = (): EditorSource => ({
  version: 1,
  mode: 'editor',
  width: 3569,
  height: 2200,
  background: null,
  objects: []
});

export const objectLabel = (object: SchemeObject) => {
  switch (object.type) {
    case 'table':
      return `Стол ${object.tableNumber ?? ''}`;
    case 'seat':
      return `Ряд ${object.rowNumber ?? ''}, место ${object.seatNumber ?? ''}`;
    case 'dancefloor':
      return 'Танцпол';
    case 'zone':
      return `Зона «${object.zoneName || ''}»`;
    case 'text':
      return `Текст «${object.text || ''}»`;
    case 'rect':
      return 'Прямоугольник';
    case 'ellipse':
      return 'Круг или эллипс';
    case 'line':
      return 'Линия';
    default:
      return 'Объект';
  }
};

export interface RowNumberLabel {
  key: string;
  text: string;
  x: number;
  y: number;
  fontSize: number;
  anchor: 'start' | 'middle' | 'end';
}

// Номер ряда показывается у обоих концов ряда, как на схемах зрительных залов.
export const rowNumberLabels = (objects: SchemeObject[]): RowNumberLabel[] => {
  const rows = new Map<string, SchemeObject[]>();
  objects.forEach((object) => {
    if (object.type !== 'seat' || !object.rowNumber) return;
    const zone = zoneOfSeat(objects, object);
    const key = `${zone?.id || ''}|${object.rowNumber}`;
    const seats = rows.get(key) || [];
    seats.push(object);
    rows.set(key, seats);
  });

  const labels: RowNumberLabel[] = [];
  rows.forEach((seats, key) => {
    const row = seats[0].rowNumber || 0;
    const minX = Math.min(...seats.map((seat) => seat.x));
    const minY = Math.min(...seats.map((seat) => seat.y));
    const maxX = Math.max(...seats.map((seat) => seat.x + seat.width));
    const maxY = Math.max(...seats.map((seat) => seat.y + seat.height));
    const size = Math.max(...seats.map((seat) => Math.min(seat.width, seat.height)));
    const fontSize = Math.max(16, size * 0.8);
    const gap = Math.max(10, size * 0.45);
    const vertical = maxY - minY > maxX - minX;
    const text = String(row);

    if (vertical) {
      const x = (minX + maxX) / 2;
      labels.push({ key: `${key}-top`, text, x, y: minY - gap, fontSize, anchor: 'middle' });
      labels.push({ key: `${key}-bottom`, text, x, y: maxY + gap, fontSize, anchor: 'middle' });
    } else {
      const y = (minY + maxY) / 2;
      labels.push({ key: `${key}-left`, text, x: minX - gap, y, fontSize, anchor: 'end' });
      labels.push({ key: `${key}-right`, text, x: maxX + gap, y, fontSize, anchor: 'start' });
    }
  });
  return labels;
};

export const nextTableNumber = (objects: SchemeObject[]) => {
  const used = new Set<number>();
  objects.forEach((object) => {
    if (object.type === 'table' && object.tableNumber) used.add(object.tableNumber);
    if (object.type === 'seat' && object.rowNumber) used.add(object.rowNumber);
  });
  let number = 1;
  while (used.has(number)) number += 1;
  return number;
};

export const arrangeChairs = (
  count: number,
  width: number,
  height: number,
  chairRadius: number,
  shape: 'circle' | 'rect',
  gap = 14
): ChairPosition[] => {
  const chairs: ChairPosition[] = [];
  const total = Math.max(0, Math.min(99, Math.round(count)));
  if (total === 0) return chairs;

  if (shape === 'rect') {
    const halfW = width / 2 + chairRadius + gap;
    const halfH = height / 2 + chairRadius + gap;
    const perimeter = 4 * (halfW + halfH);
    for (let i = 0; i < total; i++) {
      let distance = ((i + 0.5) / total) * perimeter;
      let dx = 0;
      let dy = 0;
      if (distance < 2 * halfW) {
        dx = -halfW + distance;
        dy = -halfH;
      } else if ((distance -= 2 * halfW) < 2 * halfH) {
        dx = halfW;
        dy = -halfH + distance;
      } else if ((distance -= 2 * halfH) < 2 * halfW) {
        dx = halfW - distance;
        dy = halfH;
      } else {
        distance -= 2 * halfW;
        dx = -halfW;
        dy = halfH - distance;
      }
      chairs.push({ number: i + 1, dx: Math.round(dx * 100) / 100, dy: Math.round(dy * 100) / 100 });
    }
    return chairs;
  }

  const rx = width / 2 + chairRadius + gap;
  const ry = height / 2 + chairRadius + gap;
  for (let i = 0; i < total; i++) {
    const angle = -Math.PI / 2 + (i * 2 * Math.PI) / total;
    chairs.push({
      number: i + 1,
      dx: Math.round(Math.cos(angle) * rx * 100) / 100,
      dy: Math.round(Math.sin(angle) * ry * 100) / 100
    });
  }
  return chairs;
};

const base = (type: SchemeObjectType, x: number, y: number, width: number, height: number): SchemeObject => ({
  id: newId(),
  type,
  x,
  y,
  width,
  height,
  rotation: 0,
  fill: '#D9D9D9',
  stroke: 'none',
  strokeWidth: 2,
  opacity: 1
});

export const createRect = (x: number, y: number, width: number, height: number, rounded = false): SchemeObject => ({
  ...base('rect', x, y, width, height),
  radius: rounded ? Math.min(width, height) / 5 : 0
});

export const createEllipse = (x: number, y: number, width: number, height: number): SchemeObject =>
  base('ellipse', x, y, width, height);

export const createLine = (x: number, y: number, x2: number, y2: number): SchemeObject => ({
  ...base('line', x, y, Math.abs(x2 - x), Math.abs(y2 - y)),
  x2,
  y2,
  stroke: '#333333',
  strokeWidth: 6
});

export const createText = (x: number, y: number, text: string): SchemeObject => ({
  ...base('text', x, y, Math.max(120, text.length * 32), 70),
  text,
  fontSize: 48,
  fill: '#222222'
});

export const createTable = (
  cx: number,
  cy: number,
  tableNumber: number,
  chairsCount = 10,
  shape: 'circle' | 'rect' = 'circle'
): SchemeObject => {
  const width = shape === 'rect' ? 220 : 121;
  const height = shape === 'rect' ? 120 : 121;
  const chairRadius = 19;
  return {
    ...base('table', cx - width / 2, cy - height / 2, width, height),
    fill: '#E14C4C',
    tableNumber,
    shape,
    chairRadius,
    chairFill: '#505050',
    showNumber: true,
    radius: 12,
    chairs: arrangeChairs(chairsCount, width, height, chairRadius, shape)
  };
};

export const createSeat = (x: number, y: number, rowNumber: number, seatNumber: number, size = 38): SchemeObject => ({
  ...base('seat', x, y, size, size),
  fill: '#505050',
  shape: 'circle',
  rowNumber,
  seatNumber,
  showNumber: true
});

export const createZone = (
  x: number,
  y: number,
  width: number,
  height: number,
  zoneName: string,
  zoneNumber: number
): SchemeObject => ({
  ...base('zone', x, y, width, height),
  fill: '#E7F1FF',
  stroke: '#6EA8FE',
  strokeWidth: 3,
  opacity: 0.85,
  radius: 24,
  zoneName,
  zoneNumber
});

export const nextZoneNumber = (objects: SchemeObject[]) => {
  const used = new Set(objects.filter((object) => object.type === 'zone').map((object) => object.zoneNumber || 0));
  let number = 1;
  while (used.has(number)) number += 1;
  return number;
};

const zoneContains = (zone: SchemeObject, x: number, y: number) => {
  const angle = (-(zone.rotation || 0) * Math.PI) / 180;
  const cx = zone.x + zone.width / 2;
  const cy = zone.y + zone.height / 2;
  const localX = cx + (x - cx) * Math.cos(angle) - (y - cy) * Math.sin(angle);
  const localY = cy + (x - cx) * Math.sin(angle) + (y - cy) * Math.cos(angle);
  return localX >= zone.x && localX <= zone.x + zone.width && localY >= zone.y && localY <= zone.y + zone.height;
};

// Место относится к зоне, внутри которой находится его центр. Если зон несколько, выбирается меньшая.
export const zoneOfSeat = (objects: SchemeObject[], seat: SchemeObject): SchemeObject | undefined => {
  const cx = seat.x + seat.width / 2;
  const cy = seat.y + seat.height / 2;
  let found: SchemeObject | undefined;
  objects.forEach((object) => {
    if (object.type !== 'zone' || !zoneContains(object, cx, cy)) return;
    if (!found || object.width * object.height < found.width * found.height) found = object;
  });
  return found;
};

export const createDanceFloor = (x: number, y: number, width: number, height: number): SchemeObject => ({
  ...base('dancefloor', x, y, width, height),
  fill: '#E46904',
  shape: 'circle',
  capacity: 250,
  label: 'Танцпол'
});

export interface Bounds {
  x: number;
  y: number;
  width: number;
  height: number;
}

export const objectBounds = (object: SchemeObject): Bounds => {
  if (object.type === 'line') {
    const x2 = object.x2 ?? object.x;
    const y2 = object.y2 ?? object.y;
    return {
      x: Math.min(object.x, x2),
      y: Math.min(object.y, y2),
      width: Math.abs(x2 - object.x),
      height: Math.abs(y2 - object.y)
    };
  }
  if (object.type === 'table') {
    const radius = object.chairRadius ?? 19;
    let minX = object.x;
    let minY = object.y;
    let maxX = object.x + object.width;
    let maxY = object.y + object.height;
    const cx = object.x + object.width / 2;
    const cy = object.y + object.height / 2;
    (object.chairs || []).forEach((chair) => {
      minX = Math.min(minX, cx + chair.dx - radius);
      minY = Math.min(minY, cy + chair.dy - radius);
      maxX = Math.max(maxX, cx + chair.dx + radius);
      maxY = Math.max(maxY, cy + chair.dy + radius);
    });
    return { x: minX, y: minY, width: maxX - minX, height: maxY - minY };
  }
  return { x: object.x, y: object.y, width: object.width, height: object.height };
};

export const unionBounds = (objects: SchemeObject[]): Bounds | null => {
  if (!objects.length) return null;
  const boxes = objects.map(objectBounds);
  const x = Math.min(...boxes.map((box) => box.x));
  const y = Math.min(...boxes.map((box) => box.y));
  const right = Math.max(...boxes.map((box) => box.x + box.width));
  const bottom = Math.max(...boxes.map((box) => box.y + box.height));
  return { x, y, width: right - x, height: bottom - y };
};

export const moveObject = (object: SchemeObject, dx: number, dy: number) => {
  object.x += dx;
  object.y += dy;
  if (object.type === 'line') {
    object.x2 = (object.x2 ?? object.x) + dx;
    object.y2 = (object.y2 ?? object.y) + dy;
  }
};
