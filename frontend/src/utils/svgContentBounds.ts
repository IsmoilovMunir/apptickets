/**
 * Подгоняет viewBox схемы к нарисованному содержимому.
 * Пустые поля холста убираются, поэтому схема занимает доступное место целиком.
 * Прямоугольник фона на весь холст при расчёте границ не учитывается.
 */
export const fitSvgViewBoxToContent = (svg: SVGSVGElement) => {
  const stored = svg.getAttribute('data-original-viewbox');
  if (!stored) {
    const current = svg.viewBox.baseVal;
    const width = current.width || svg.width.baseVal.value;
    const height = current.height || svg.height.baseVal.value;
    if (width && height) {
      svg.setAttribute('data-original-viewbox', `${current.x || 0} ${current.y || 0} ${width} ${height}`);
    }
  }
  const original = (svg.getAttribute('data-original-viewbox') || '').split(/\s+/).map(Number);
  const originX = original.length === 4 && Number.isFinite(original[0]) ? original[0] : 0;
  const originY = original.length === 4 && Number.isFinite(original[1]) ? original[1] : 0;
  const canvasWidth = original.length === 4 && original[2] ? original[2] : svg.viewBox.baseVal.width || svg.width.baseVal.value;
  const canvasHeight = original.length === 4 && original[3] ? original[3] : svg.viewBox.baseVal.height || svg.height.baseVal.value;
  const canvasRight = originX + canvasWidth;
  const canvasBottom = originY + canvasHeight;
  let minX = Infinity;
  let minY = Infinity;
  let maxX = -Infinity;
  let maxY = -Infinity;

  svg
    .querySelectorAll<SVGGraphicsElement>('rect, circle, ellipse, path, polygon, polyline, line, text, image')
    .forEach((element) => {
      if (element.closest('defs, clipPath, mask, symbol, pattern, marker')) return;
      if (typeof element.getBBox !== 'function') return;
      let box: DOMRect;
      try {
        box = element.getBBox();
      } catch {
        return;
      }
      if (!box.width && !box.height) return;
      if (box.width >= canvasWidth * 0.95 && box.height >= canvasHeight * 0.95) return;

      const matrix = element.getCTM();
      const root = svg.getCTM();
      let local = box;
      if (matrix && root) {
        const transform = root.inverse().multiply(matrix);
        const points = [
          new DOMPoint(box.x, box.y),
          new DOMPoint(box.x + box.width, box.y),
          new DOMPoint(box.x, box.y + box.height),
          new DOMPoint(box.x + box.width, box.y + box.height)
        ].map((point) => point.matrixTransform(transform));
        const xs = points.map((point) => point.x);
        const ys = points.map((point) => point.y);
        local = new DOMRect(
          Math.min(...xs),
          Math.min(...ys),
          Math.max(...xs) - Math.min(...xs),
          Math.max(...ys) - Math.min(...ys)
        );
      }
      // Части фигур за пределами исходного холста скрыты обрезкой SVG.
      const left = Math.max(local.x, originX);
      const top = Math.max(local.y, originY);
      const right = Math.min(local.x + local.width, canvasRight);
      const bottom = Math.min(local.y + local.height, canvasBottom);
      if (right <= left || bottom <= top) return;
      minX = Math.min(minX, left);
      minY = Math.min(minY, top);
      maxX = Math.max(maxX, right);
      maxY = Math.max(maxY, bottom);
    });

  if (!Number.isFinite(minX) || maxX <= minX || maxY <= minY) return;
  const padding = Math.max(maxX - minX, maxY - minY) * 0.04;
  const x = Math.max(originX, minX - padding);
  const y = Math.max(originY, minY - padding);
  const width = Math.min(canvasRight, maxX + padding) - x;
  const height = Math.min(canvasBottom, maxY + padding) - y;
  svg.setAttribute('viewBox', `${x} ${y} ${width} ${height}`);
  svg.setAttribute('preserveAspectRatio', 'xMidYMid meet');
};

export const readSvgViewBoxSize = (svg: SVGSVGElement) => {
  const viewBox = svg.viewBox.baseVal;
  if (viewBox && viewBox.width && viewBox.height) {
    return { width: viewBox.width, height: viewBox.height };
  }
  return {
    width: svg.width?.baseVal?.value || 0,
    height: svg.height?.baseVal?.value || 0
  };
};
