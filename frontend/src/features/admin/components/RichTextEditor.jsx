import { useLayoutEffect, useRef, useState } from 'react';
import Icon from '../../../components/ui/Icon.jsx';
import RichText from '../../../components/ui/RichText.jsx';
import { applyFormat } from '../../../utils/richText.js';

const FORMATS = [
  { format: 'bold', label: 'Negrita', shortcut: 'b', content: <b aria-hidden="true">B</b> },
  { format: 'italic', label: 'Cursiva', shortcut: 'i', content: <i aria-hidden="true">I</i> },
  { format: 'bullets', label: 'Lista con viñetas', content: <Icon name="listBullets" /> },
  { format: 'numbers', label: 'Lista numerada', content: <Icon name="listNumbers" /> },
];

/**
 * Campo de texto largo con una barra de formato mínima (negrita, cursiva y listas) que escribe
 * Markdown simple, y una vista previa de cómo lo verá la clienta. El valor sigue siendo texto
 * plano: viaja con el formulario por su `name`, igual que un `<textarea>` común.
 * @param {{
 *   id: string, name: string, defaultValue?: string, maxLength: number, invalid?: boolean,
 *   describedBy?: string, toolbarLabel: string, onEdit?: () => void,
 * }} props
 */
export default function RichTextEditor({ id, name, defaultValue = '', maxLength, invalid, describedBy,
  toolbarLabel, onEdit }) {
  const [value, setValue] = useState(defaultValue);
  const [preview, setPreview] = useState(false);
  const fieldRef = useRef(/** @type {HTMLTextAreaElement | null} */ (null));
  const selectionRef = useRef(/** @type {{ start: number, end: number } | null} */ (null));

  // Después de aplicar un formato, devuelve el foco al texto con la selección nueva.
  useLayoutEffect(() => {
    const field = fieldRef.current;
    const selection = selectionRef.current;
    if (!field || !selection) return;
    selectionRef.current = null;
    field.focus();
    field.setSelectionRange(selection.start, selection.end);
  }, [value]);

  function format(kind) {
    const field = fieldRef.current;
    if (!field) return;
    const edit = applyFormat(value, field.selectionStart, field.selectionEnd, kind);
    if (edit.value.length > maxLength) return;
    selectionRef.current = { start: edit.start, end: edit.end };
    setValue(edit.value);
    onEdit?.();
  }

  function handleKeyDown(event) {
    if (!(event.ctrlKey || event.metaKey) || event.altKey || event.shiftKey) return;
    const shortcut = FORMATS.find((option) => option.shortcut === event.key.toLowerCase());
    if (!shortcut) return;
    event.preventDefault();
    format(shortcut.format);
  }

  return (
    <div className={`admin-rich-editor${preview ? ' admin-rich-editor--preview' : ''}`}>
      <div className="admin-rich-editor__toolbar">
        <div className="admin-rich-editor__formats" role="group" aria-label={toolbarLabel}>
          {FORMATS.map((option) => (
            <button key={option.format} type="button" className="admin-rich-editor__button"
              aria-label={option.label} title={option.shortcut ? `${option.label} (Ctrl+${option.shortcut.toUpperCase()})` : option.label}
              aria-controls={id} disabled={preview} onClick={() => format(option.format)}>
              {option.content}
            </button>
          ))}
        </div>
        <button type="button" className="admin-rich-editor__preview-toggle" aria-pressed={preview}
          onClick={() => setPreview((shown) => !shown)}>
          Vista previa
        </button>
      </div>
      <textarea ref={fieldRef} id={id} name={name} maxLength={maxLength} rows={5} value={value}
        hidden={preview} onChange={(event) => setValue(event.target.value)} onKeyDown={handleKeyDown}
        aria-invalid={invalid} aria-describedby={describedBy} />
      {preview && (
        <div className="admin-rich-editor__preview" role="region" aria-label="Vista previa">
          {value.trim()
            ? <RichText text={value} />
            : <p className="admin-rich-editor__empty">Todavía no hay texto para mostrar.</p>}
        </div>
      )}
    </div>
  );
}
