import { describe, expect, it } from 'vitest';
import { applyFormat, parseInline, parseRichText, plainText } from './richText.js';

describe('parseRichText', () => {
  it('reconoce negrita, cursiva y cursiva dentro de negrita', () => {
    expect(parseInline('Piel **suave y *luminosa*** al *instante*')).toEqual([
      { text: 'Piel ' },
      { text: 'suave y ', bold: true },
      { text: 'luminosa', bold: true, italic: true },
      { text: ' al ' },
      { text: 'instante', italic: true },
    ]);
  });

  it('deja como texto los marcadores sin cerrar o pegados a espacios', () => {
    expect(parseInline('2 * 3 = 6 y **sin cerrar')).toEqual([{ text: '2 * 3 = 6 y **sin cerrar' }]);
    expect(parseInline('** no ** es negrita')).toEqual([{ text: '** no ** es negrita' }]);
  });

  it('arma párrafos con sus saltos de línea y listas con viñetas o numeradas', () => {
    expect(parseRichText('Incluye:\r\nlimpieza\n\n- Exfoliación\n• Masaje\n\n3. Paso tres\n4) Paso cuatro')).toEqual([
      { type: 'paragraph', lines: [[{ text: 'Incluye:' }], [{ text: 'limpieza' }]] },
      { type: 'list', ordered: false, start: 1, items: [[{ text: 'Exfoliación' }], [{ text: 'Masaje' }]] },
      { type: 'list', ordered: true, start: 3, items: [[{ text: 'Paso tres' }], [{ text: 'Paso cuatro' }]] },
    ]);
  });

  it('no confunde una línea en cursiva con una lista', () => {
    expect(parseRichText('*Importante*')).toEqual([
      { type: 'paragraph', lines: [[{ text: 'Importante', italic: true }]] },
    ]);
  });

  it('devuelve nada para un texto vacío o nulo', () => {
    expect(parseRichText(null)).toEqual([]);
    expect(parseRichText('  \n\n ')).toEqual([]);
  });
});

it('plainText saca las marcas para el resumen y el buscador', () => {
  expect(plainText('Piel **suave**\n\n- *Limpieza*\n- Masaje')).toBe('Piel suave Limpieza Masaje');
  expect(plainText(undefined)).toBe('');
});

describe('applyFormat', () => {
  it('pone y saca negrita sobre la selección, dejando afuera los espacios del borde', () => {
    const bold = applyFormat('Piel suave ', 5, 11, 'bold');
    expect(bold).toEqual({ value: 'Piel **suave** ', start: 7, end: 12 });
    expect(applyFormat(bold.value, bold.start, bold.end, 'bold')).toEqual({ value: 'Piel suave ', start: 5, end: 10 });
  });

  it('sin selección inserta un texto de ejemplo ya seleccionado para reemplazarlo', () => {
    expect(applyFormat('Hola ', 5, 5, 'italic')).toEqual({ value: 'Hola *texto en cursiva*', start: 6, end: 22 });
  });

  it('no toma la negrita como cursiva al quitar el formato', () => {
    expect(applyFormat('**a**', 2, 3, 'italic').value).toBe('***a***');
  });

  it('convierte las líneas elegidas en lista numerada y la quita al repetir', () => {
    const list = applyFormat('Intro\nuno\n\ndos', 7, 14, 'numbers');
    expect(list.value).toBe('Intro\n1. uno\n\n2. dos');
    expect(applyFormat(list.value, list.start, list.end, 'numbers').value).toBe('Intro\nuno\n\ndos');
  });

  it('cambia una lista numerada a viñetas', () => {
    expect(applyFormat('1. uno\n2. dos', 0, 13, 'bullets').value).toBe('- uno\n- dos');
  });

  it('en una línea vacía deja la viñeta lista para escribir', () => {
    expect(applyFormat('Texto\n', 6, 6, 'bullets')).toEqual({ value: 'Texto\n- ', start: 8, end: 8 });
  });
});
