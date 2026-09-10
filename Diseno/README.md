# Diseño del Proyecto Integrador

- Archivo Figma: https://www.figma.com/design/WLeR91x9fbcUb1ZLKkjNBh
- Equipo seleccionado: Proyecto Integrador Estetica de Leniza.
- [Guía de pantallas, componentes y entrega React](Guia-mockups-Figma-React.md).

La guía contiene 43 pantallas propuestas y distingue prioridades. Los frames identificados como «Esquema» son wireframes con contenido editable; no equivalen a mockups finales, formularios funcionales ni componentes React. Los precios y condiciones comerciales están pendientes de validación.

## Estado de la entrega

Se crearon nueve páginas, 43 esquemas desktop, 43 adaptaciones mobile y seis estados alternativos desktop. En `03 · Público` también se agregaron los mockups visuales de Inicio en Desktop (1440 px) y Mobile (390 px), agrupados dentro de sus carpetas visuales. Cada tamaño incluye un estado público y un estado con usuario logueado. Este último muestra saludo personalizado, próxima cita, accesos a turnos, cuponeras y perfil, además de recomendaciones. Los botones principales de reserva están conectados con la selección de tratamiento correspondiente. Los controles de los esquemas son representaciones y descripciones, no formularios funcionales. No se creó una biblioteca de componentes ni un prototipo exhaustivo de todas las acciones.

Se revisaron capturas representativas de escritorio y móvil y los límites de los 552 textos de las 92 pantallas; no se detectó desbordamiento tras corregir el ajuste de altura. Esta comprobación no constituye una prueba de usabilidad ni conformidad de accesibilidad.

## Carpetas locales propuestas

```text
Diseno/
  README.md
  Guia-mockups-Figma-React.md
  figma-estado.json          # inventario de objetos efectivamente creados
  tokens.css                # propuesta de tokens para la futura aplicación
  referencias/              # originales y decisiones de identidad
  exportaciones/            # SVG, imágenes y capturas aprobadas
```

Las carpetas referencias/ y exportaciones/ se crean cuando contengan archivos. El archivo Figma es la fuente de pantallas; evitar una copia .fig diferente por cada persona.

Las fotografías originales usadas en el Inicio se guardaron en `exportaciones/`. Los prompts de generación y el uso previsto de cada archivo están documentados en [exportaciones/prompts-imagenes.md](exportaciones/prompts-imagenes.md).
