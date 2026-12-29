// Отдельные места редактора без номера ряда экспортируются в группу data-row="0"
// с data-table="0". Такая группа относится к отдельным местам, а не к танцполу:
// каждому месту назначается свободный номер ряда и номер места.
// Та же нумерация выполняется в backend/.../scheme/UnnumberedRowSeats.java.

const number = (value: string | null) => {
  if (value == null || value.trim() === '') return undefined;
  const parsed = Number(value);
  return Number.isFinite(parsed) ? Math.trunc(parsed) : undefined;
};

const seatElements = (group: Element) =>
  Array.from(group.querySelectorAll<SVGElement>('ellipse[data-object-id], circle[data-object-id], rect[data-object-id]'))
    .filter((element) => element.hasAttribute('data-seat-id') && element.hasAttribute('data-chair'));

const insideUnnumberedGroup = (element: Element) => {
  const group = element.parentElement?.closest('g[data-row]');
  if (!group) return false;
  const row = number(group.getAttribute('data-row'));
  return row !== undefined && row < 1;
};

export const normalizeUnnumberedRowSeats = (root: Element): { seats: number; rows: number[] } => {
  const all = [root, ...Array.from(root.querySelectorAll('*'))];
  const groups: Element[] = [];
  const usedRows = new Set<number>();

  all.forEach((element) => {
    if (element.tagName.toLowerCase() === 'g' && element.hasAttribute('data-row')) {
      const row = number(element.getAttribute('data-row'));
      if (row !== undefined && row < 1 && seatElements(element).length) {
        groups.push(element);
        return;
      }
      if (row !== undefined && row > 0) usedRows.add(row);
    }
    if (element.hasAttribute('data-table')) {
      const table = number(element.getAttribute('data-table'));
      if (table !== undefined && table > 0 && table < 100 && !insideUnnumberedGroup(element)) {
        usedRows.add(table);
      }
    }
  });

  let seats = 0;
  const rows: number[] = [];
  groups.forEach((group) => {
    const zoneNumber = number(group.getAttribute('data-zone-number'));
    const zoneUsedRows = zoneNumber !== undefined && zoneNumber > 0
      ? new Set(all
        .filter((element) => element !== group && number(element.getAttribute('data-zone-number')) === zoneNumber)
        .map((element) => number(element.getAttribute('data-display-row'))
          ?? (element.tagName.toLowerCase() === 'g' ? number(element.getAttribute('data-row')) : undefined))
        .filter((value): value is number => value !== undefined && value > 0))
      : usedRows;
    let row = 1;
    while (zoneUsedRows.has(row)) row++;
    zoneUsedRows.add(row);
    rows.push(row);
    group.setAttribute('data-row', String(row));
    group.setAttribute('data-display-row', String(row));
    const positionRow = zoneNumber !== undefined && zoneNumber > 0 ? zoneNumber * 100 + Math.min(row, 99) : row;

    const elements = seatElements(group);
    const usedChairs = new Set<number>();
    const keepChair = new Set<Element>();
    elements.forEach((seat) => {
      const chair = number(seat.getAttribute('data-chair'));
      if (chair !== undefined && chair >= 1 && chair <= 99 && !usedChairs.has(chair)) {
        usedChairs.add(chair);
        keepChair.add(seat);
      }
    });

    let next = 1;
    elements.forEach((seat) => {
      const previous = number(seat.getAttribute('data-chair')) ?? 0;
      let chair: number;
      if (keepChair.has(seat)) {
        chair = previous;
      } else {
        while (next <= 99 && usedChairs.has(next)) next++;
        chair = next <= 99 ? next : previous;
        usedChairs.add(chair);
      }
      seat.setAttribute('data-table', String(positionRow));
      seat.setAttribute('data-chair', String(chair));
      seat.setAttribute('data-seat-id', String(positionRow * 100 + chair));
      seat.setAttribute('data-display-row', String(row));

      const label = seat.nextElementSibling;
      if (label && label.tagName.toLowerCase() === 'text' && !label.hasAttribute('data-table')
        && (label.textContent || '').trim() === String(previous)) {
        label.textContent = String(chair);
      }
      seats++;
    });

    group.querySelectorAll('text[data-table="0"]:not([data-seat-id])').forEach((marker) => {
      marker.setAttribute('data-table', String(positionRow));
      marker.setAttribute('data-display-row', String(row));
      if (zoneNumber !== undefined && zoneNumber > 0) marker.setAttribute('data-row-marker', 'true');
    });
  });

  return { seats, rows };
};

export const normalizeUnnumberedRowSeatsMarkup = (svg: string) => normalizeUnnumberedRowSeatsMarkupWithCount(svg).svg;

export const normalizeUnnumberedRowSeatsMarkupWithCount = (svg: string): { svg: string; seats: number; rows: number[] } => {
  if (!svg.includes('data-row="0"') && !svg.includes("data-row='0'")) return { svg, seats: 0, rows: [] };
  const document = new DOMParser().parseFromString(svg, 'image/svg+xml');
  if (document.querySelector('parsererror')) return { svg, seats: 0, rows: [] };
  const result = normalizeUnnumberedRowSeats(document.documentElement);
  if (!result.seats) return { svg, seats: 0, rows: [] };
  return { svg: new XMLSerializer().serializeToString(document.documentElement), seats: result.seats, rows: result.rows };
};
