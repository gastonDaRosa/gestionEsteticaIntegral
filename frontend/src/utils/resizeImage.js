// @ts-check
// Las fotos del celular suelen pesar varios MB. Antes de subirlas se achican a un tamaño
// suficiente para el catálogo; si el navegador no puede hacerlo, se sube el archivo original.
const MAX_SIDE = 1600;
const QUALITY = 0.85;

/**
 * @param {File} file
 * @returns {Promise<File>}
 */
export async function resizeImage(file) {
  if (typeof createImageBitmap !== 'function' || typeof document === 'undefined') return file;
  try {
    const bitmap = await createImageBitmap(file);
    const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(bitmap.width * scale);
    canvas.height = Math.round(bitmap.height * scale);
    const context = canvas.getContext('2d');
    if (!context) return file;
    context.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
    bitmap.close?.();
    /** @type {Blob | null} */
    const blob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', QUALITY));
    // Si no achica nada (por ejemplo, una imagen ya liviana), se conserva la original.
    if (!blob || blob.size >= file.size) return file;
    return new File([blob], file.name.replace(/\.[^.]+$/, '') + '.jpg', { type: 'image/jpeg' });
  } catch {
    return file;
  }
}
