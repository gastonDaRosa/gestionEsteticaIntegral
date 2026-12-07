import { Fragment } from 'react';
import { parseRichText } from '../../utils/richText.js';

/** @param {{ part: import('../../utils/richText.js').InlinePart }} props */
function Inline({ part }) {
  let content = <>{part.text}</>;
  if (part.italic) content = <em>{content}</em>;
  if (part.bold) content = <strong>{content}</strong>;
  return content;
}

/** @param {{ line: import('../../utils/richText.js').Line }} props */
function Line({ line }) {
  return line.map((part, index) => <Inline key={index} part={part} />);
}

/**
 * Muestra un texto con el Markdown mínimo de `utils/richText.js` (negrita, cursiva y listas).
 * Arma elementos de React a partir del texto, sin usar HTML: lo que escriba el personal no
 * puede inyectar código en la página.
 * @param {{ text: string | null | undefined, className?: string }} props
 */
export default function RichText({ text, className }) {
  const blocks = parseRichText(text);
  if (blocks.length === 0) return null;
  return (
    <div className={['rich-text', className].filter(Boolean).join(' ')}>
      {blocks.map((block, index) => {
        if (block.type === 'paragraph') {
          return <p key={index}>{block.lines.map((line, lineIndex) => <Fragment key={lineIndex}>
            {lineIndex > 0 && <br />}<Line line={line} />
          </Fragment>)}</p>;
        }
        const List = block.ordered ? 'ol' : 'ul';
        return <List key={index} start={block.ordered && block.start !== 1 ? block.start : undefined}>
          {block.items.map((item, itemIndex) => <li key={itemIndex}><Line line={item} /></li>)}
        </List>;
      })}
    </div>
  );
}
