import { readdirSync, readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { expect, it } from 'vitest';

// El CSS del panel se carga al entrar a /admin y queda activo si después se vuelve al sitio.
// Por eso el sitio de clientas y el panel no pueden definir la misma clase: una pisaría a la otra.
// Convención: clases nuevas del sitio con prefijo "client-", las del panel con "admin-".
const folder = dirname(fileURLToPath(import.meta.url));

function classesIn(file) {
  const css = readFileSync(join(folder, file), 'utf8').replace(/\/\*[\s\S]*?\*\//g, '');
  // Solo la primera clase de cada selector: ".admin-shell .button" es una regla del panel
  // acotada a su contenedor y no choca con el ".button" global.
  const selectors = [...css.matchAll(/([^{}@]+)\{/g)].flatMap((match) => match[1].split(','));
  return new Set(selectors.map((selector) => selector.trim().match(/^\.([a-zA-Z][\w-]*)/)?.[1])
    .filter(Boolean));
}

it('el sitio de clientas y el panel no comparten nombres de clase', () => {
  const client = classesIn('client.css');
  const shared = readdirSync(folder).filter((file) => file.startsWith('admin-') && file.endsWith('.css'))
    .flatMap((file) => [...classesIn(file)].filter((name) => client.has(name)).map((name) => `${file}: .${name}`));
  expect(shared).toEqual([]);
});
