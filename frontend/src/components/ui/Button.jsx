import { Link } from 'react-router-dom';

/** Botón con el estilo de la app: `to` navega dentro de la app, `href` abre un enlace externo. */
export default function Button({ to, href, children, variant = 'primary', className = '', ...props }) {
  const classes = `button button--${variant} ${className}`.trim();
  if (to) return <Link to={to} className={classes} {...props}>{children}</Link>;
  if (href) return <a href={href} className={classes} {...props}>{children}</a>;
  return (
    <button type="button" className={classes} {...props}>
      {children}
    </button>
  );
}
