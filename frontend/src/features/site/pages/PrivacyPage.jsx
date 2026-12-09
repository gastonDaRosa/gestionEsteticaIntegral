import { Link } from 'react-router-dom';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import { PRIVACY_POLICY_VERSION } from '../../../api/authApi.js';

// Texto TENTATIVO, armado a partir de la Ley 18.331, el Decreto 414/009 y políticas de sitios
// uruguayos. Antes de publicarlo en producción: completar los datos marcados [COMPLETAR] con
// Leniza y hacerlo revisar. Si cambia el contenido, subir PRIVACY_POLICY_VERSION (authApi.js):
// el registro guarda la versión que aceptó cada persona.
const CONTACT_EMAIL = '[COMPLETAR: correo para datos personales]';
const LAST_UPDATE = '6 de diciembre de 2026';

export default function PrivacyPage() {
  return (
    <section className="container page-section client-legal">
      <PageHeading
        title="Política de privacidad"
        description={`Versión ${PRIVACY_POLICY_VERSION}, actualizada el ${LAST_UPDATE}.`}
      />

      <p>
        En Estética &amp; Salud cuidamos tus datos personales. Esta política explica qué datos recabamos cuando usás
        este sitio, para qué los usamos, con quién los compartimos y cómo podés ejercer tus derechos, de acuerdo con
        la Ley N° 18.331 de Protección de Datos Personales y su Decreto reglamentario N° 414/009.
      </p>

      <h2>1. Quién es responsable de tus datos</h2>
      <p>
        La responsable de la base de datos es Leniza Acuña, titular de Estética &amp; Salud, con domicilio en
        [COMPLETAR: dirección del salón], Uruguay, RUT [COMPLETAR]. Para cualquier consulta sobre tus datos podés
        escribir a {CONTACT_EMAIL}.
      </p>
      <p>La base de datos está inscripta ante la Unidad Reguladora y de Control de Datos Personales (URCDP) [COMPLETAR: confirmar inscripción].</p>

      <h2>2. Qué datos recabamos</h2>
      <ul>
        <li><strong>Datos de tu cuenta:</strong> nombre, apellido, correo electrónico, teléfono y contraseña (guardada cifrada, nadie puede leerla). Si ingresás con Google, recibimos tu nombre, correo y un identificador de tu cuenta de Google.</li>
        <li><strong>Turnos y pagos:</strong> los servicios que reservás, fechas, profesionales, cancelaciones, el medio de pago elegido, el estado del pago y, si pagás por transferencia, el comprobante que subís. No guardamos datos de tarjetas: los pagos en línea los procesa Mercado Pago.</li>
        <li><strong>Ficha de la clienta:</strong> los datos de salud y estéticos necesarios para atenderte con seguridad (por ejemplo, alergias, medicación o tratamientos previos). Son datos sensibles: solo se cargan con tu consentimiento expreso y por escrito, y nadie está obligado a darlos.</li>
        <li><strong>Mensajes:</strong> si reservás por WhatsApp, los mensajes de esa conversación necesarios para gestionar el turno.</li>
        <li><strong>Datos técnicos:</strong> la dirección IP y registros de acceso, solo para proteger el sitio (por ejemplo, frenar intentos de ingreso no autorizados).</li>
      </ul>

      <h2>3. Para qué los usamos</h2>
      <ul>
        <li>Crear y administrar tu cuenta, y verificar tu correo.</li>
        <li>Reservar, confirmar, reprogramar y cancelar turnos, y avisarte de ellos por correo o WhatsApp.</li>
        <li>Registrar y validar los pagos.</li>
        <li>Llevar tu ficha para brindarte una atención segura.</li>
        <li>Ayudarte a recuperar el acceso a tu cuenta.</li>
        <li>Mantener la seguridad del sitio y cumplir obligaciones legales.</li>
      </ul>
      <p>No vendemos tus datos ni los usamos para publicidad de terceros. Solo te enviaremos novedades o promociones si lo aceptás expresamente, y podés darte de baja cuando quieras.</p>

      <h2>4. Con quién los compartimos</h2>
      <p>Solo con proveedores que necesitamos para que el sitio funcione, y únicamente con los datos imprescindibles para cada tarea:</p>
      <ul>
        <li><strong>Microsoft Azure</strong>: aloja el sitio y la base de datos.</li>
        <li><strong>Google</strong>: ingreso con tu cuenta de Google y envío de correos.</li>
        <li><strong>Mercado Pago</strong>: procesamiento de pagos en línea.</li>
        <li><strong>Meta (WhatsApp)</strong>: mensajes de turnos, si elegís ese canal.</li>
      </ul>
      <p>También podremos comunicarlos cuando lo exija una ley o una orden judicial.</p>

      <h2>5. Transferencia internacional</h2>
      <p>
        Los servidores del sitio están en Canadá [COMPLETAR: confirmar región], y algunos de los proveedores
        mencionados procesan datos en otros países. Al aceptar esta política consentís esa transferencia, que se
        realiza con proveedores que aplican medidas de seguridad y protección de datos.
      </p>

      <h2>6. Cuánto tiempo los conservamos</h2>
      <p>
        Mientras tengas una cuenta activa o una relación con el salón. Después, conservamos solo lo que exija la ley
        (por ejemplo, registros contables) durante [COMPLETAR: plazo] y eliminamos o anonimizamos el resto.
      </p>

      <h2>7. Cómo los protegemos</h2>
      <p>
        Usamos conexiones cifradas (HTTPS), contraseñas cifradas, acceso restringido según el rol de cada persona del
        salón y registros de auditoría. Ningún sistema es completamente infalible, pero trabajamos para mantener la
        integridad, disponibilidad y confidencialidad de tus datos.
      </p>

      <h2>8. Tus derechos</h2>
      <p>
        Podés pedir en cualquier momento, sin costo, el acceso a tus datos, y su rectificación, actualización,
        inclusión o supresión. También podés retirar tu consentimiento. Escribí a {CONTACT_EMAIL} desde el correo
        de tu cuenta o acercate al salón con tu documento. Te respondemos dentro de los 5 días hábiles, como
        indica la ley.
      </p>
      <p>
        Si considerás que no respetamos tus derechos, podés presentar una denuncia ante la{' '}
        <a href="https://www.gub.uy/unidad-reguladora-control-datos-personales/" target="_blank" rel="noreferrer">
          Unidad Reguladora y de Control de Datos Personales (URCDP)
        </a>.
      </p>

      <h2>9. Almacenamiento en tu navegador</h2>
      <p>
        No usamos cookies de publicidad ni de seguimiento. El sitio guarda en tu navegador solo lo necesario para
        mantener tu sesión iniciada y recordar algunas preferencias, como si cerraste un aviso. Al salir de tu cuenta,
        los datos de la sesión se borran. El ingreso con Google puede usar cookies propias de Google.
      </p>

      <h2>10. Menores de edad</h2>
      <p>Para crear una cuenta tenés que ser mayor de 18 años. Los turnos de menores los gestiona su madre, padre o tutor.</p>

      <h2>11. Cambios en esta política</h2>
      <p>
        Si cambiamos esta política, actualizaremos la versión y la fecha de esta página y, si el cambio es
        importante, te lo avisaremos y te pediremos que la aceptes de nuevo.
      </p>
      <p>Esta política se rige por las leyes de la República Oriental del Uruguay.</p>

      <p>
        <Link to="/">Volver al inicio</Link>
      </p>
    </section>
  );
}
