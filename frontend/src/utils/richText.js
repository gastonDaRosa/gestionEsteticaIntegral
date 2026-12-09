// @ts-check
/**
 * Markdown mínimo para las descripciones de los servicios: **negrita**, *cursiva*, listas con
 * viñetas ("- ") y listas numeradas ("1. "). Todo lo demás se muestra como texto tal cual.
 * Se interpreta a una estructura de datos (no a HTML) para que la pantalla la dibuje con
 * elementos de React: el texto nunca se inserta como HTML, así que no hay riesgo de XSS.
 */

/** @typedef {{ text: string, bold?: boolean, italic?: boolean }} InlinePart */
/** @typedef {InlinePart[]} Line */
/**
 * @typedef {{ type: 'paragraph', lines: Line[] }
 *   | { type: 'list', ordered: boolean, start: number, items: Line[] }} Block
 */
/** @typedef {'bold' | 'italic' | 'bullets' | 'numbers'} Format */

const BULLET = /^\s*[-•*]\s+(.*)$/;
const NUMBERED = /^\s*(\d{1,4})[.)]\s+(.*)$/;
// Sin lookbehind: Safari de iOS anterior a 16.4 no lo entiende y rompería todo el sitio.
const EMPHASIS = /\*\*(\S(?:.*?\S)?)\*\*(?!\*)|\*([^\s*](?:[^*]*?[^\s*])?)\*/g;

/**
 * Parte una línea en tramos con su formato. Un marcador sin cerrar queda como texto.
 * @param {string} text
 * @param {boolean} [bold]
 * @returns {Line}
 */
export function parseInline(text, bold = false) {
  /** @type {Line} */
  const parts = [];
  let last = 0;
  for (const match of text.matchAll(EMPHASIS)) {
    const index = match.index ?? 0;
    if (index > last) parts.push(part(text.slice(last, index), bold, false));
    if (match[1] !== undefined) {
      parts.push(...parseInline(match[1], true));
    } else {
      parts.push(part(match[2], bold, true));
    }
    last = index + match[0].length;
  }
  if (last < text.length) parts.push(part(text.slice(last), bold, false));
  return parts;
}

/** @returns {InlinePart} */
function part(text, bold, italic) {
  /** @type {InlinePart} */
  const result = { text };
  if (bold) result.bold = true;
  if (italic) result.italic = true;
  return result;
}

/**
 * Convierte el texto en párrafos y listas. Una línea vacía separa párrafos; dentro de un
 * párrafo se respetan los saltos de línea.
 * @param {string | null | undefined} source
 * @returns {Block[]}
 */
export function parseRichText(source) {
  const lines = String(source ?? '').replace(/\r\n?/g, '\n').split('\n');
  /** @type {Block[]} */
  const blocks = [];
  /** @type {Block | null} */
  let current = null;
  for (const line of lines) {
    const bullet = line.match(BULLET);
    const numbered = bullet ? null : line.match(NUMBERED);
    if (bullet || numbered) {
      const ordered = Boolean(numbered);
      const content = bullet ? bullet[1] : /** @type {RegExpMatchArray} */ (numbered)[2];
      if (current?.type !== 'list' || current.ordered !== ordered) {
        current = { type: 'list', ordered, start: numbered ? Number(numbered[1]) : 1, items: [] };
        blocks.push(current);
      }
      current.items.push(parseInline(content.trim()));
    } else if (line.trim() === '') {
      current = null;
    } else {
      if (current?.type !== 'paragraph') {
        current = { type: 'paragraph', lines: [] };
        blocks.push(current);
      }
      current.lines.push(parseInline(line.trim()));
    }
  }
  return blocks;
}

/**
 * El texto sin marcas, en una sola línea: para el resumen del catálogo y para el buscador.
 * @param {string | null | undefined} source
 */
export function plainText(source) {
  const lines = parseRichText(source).flatMap((block) =>
    block.type === 'list' ? block.items : block.lines);
  return lines.map((line) => line.map((piece) => piece.text).join('')).join(' ');
}

/**
 * @typedef {{ value: string, start: number, end: number }} Edit
 * El texto nuevo y la selección que queda después de aplicar un formato.
 */

/**
 * Aplica (o quita, si ya estaba) un formato a la selección del campo de texto.
 * @param {string} value
 * @param {number} start
 * @param {number} end
 * @param {Format} format
 * @returns {Edit}
 */
export function applyFormat(value, start, end, format) {
  if (format === 'bold') return toggleWrap(value, start, end, '**', 'texto en negrita');
  if (format === 'italic') return toggleWrap(value, start, end, '*', 'texto en cursiva');
  return toggleList(value, start, end, format === 'numbers');
}

/** @returns {Edit} */
function toggleWrap(value, start, end, marker, placeholder) {
  const size = marker.length;
  const before = value.slice(start - size, start);
  const after = value.slice(end, end + size);
  // En cursiva, "**" alrededor es negrita, no cursiva.
  const wrapped = before === marker && after === marker
    && (size === 2 || (value[start - 2] !== '*' && value[end + 1] !== '*'));
  if (wrapped) {
    return {
      value: value.slice(0, start - size) + value.slice(start, end) + value.slice(end + size),
      start: start - size,
      end: end - size,
    };
  }
  // Los espacios de los bordes quedan afuera: "** texto**" no se reconoce como negrita.
  let from = start;
  let to = end;
  while (from < to && /\s/.test(value[from])) from += 1;
  while (to > from && /\s/.test(value[to - 1])) to -= 1;
  const selected = value.slice(from, to) || placeholder;
  return {
    value: value.slice(0, from) + marker + selected + marker + value.slice(to),
    start: from + size,
    end: from + size + selected.length,
  };
}

/** @returns {Edit} */
function toggleList(value, start, end, ordered) {
  const lineStart = value.lastIndexOf('\n', start - 1) + 1;
  // Si la selección termina justo al principio de una línea, esa línea no cuenta.
  const lastChar = end > start && value[end - 1] === '\n' ? end - 1 : end;
  const nextBreak = value.indexOf('\n', lastChar);
  const lineEnd = nextBreak === -1 ? value.length : nextBreak;
  const lines = value.slice(lineStart, lineEnd).split('\n');
  const own = ordered ? NUMBERED : BULLET;
  const filled = lines.filter((line) => line.trim() !== '');
  const remove = filled.length > 0 && filled.every((line) => own.test(line));
  let number = 0;
  const changed = lines.map((line) => {
    const content = line.replace(BULLET, '$1').replace(NUMBERED, '$2');
    if (remove) return content;
    if (line.trim() === '' && lines.length > 1) return line;
    number += 1;
    return (ordered ? `${number}. ` : '- ') + content;
  }).join('\n');
  return {
    value: value.slice(0, lineStart) + changed + value.slice(lineEnd),
    start: lines.length === 1 ? lineStart + changed.length : lineStart,
    end: lineStart + changed.length,
  };
}
