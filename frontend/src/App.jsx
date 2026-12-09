import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { bookingReturnPath, postLoginPath } from './auth/bookingReturnPath.js';
import { useAuth } from './auth/AuthContext.jsx';
import AccountPage from './features/account/pages/AccountPage.jsx';
import AccountSectionPage from './features/account/pages/AccountSectionPage.jsx';
import PublicLayout from './features/site/PublicLayout.jsx';
import HomePage from './features/site/pages/HomePage.jsx';
import NotFoundPage from './features/site/pages/NotFoundPage.jsx';
import SectionPage from './features/site/pages/SectionPage.jsx';
import CatalogPage from './features/catalog/pages/CatalogPage.jsx';
import CatalogDetailPage from './features/catalog/pages/CatalogDetailPage.jsx';
import FaqPage from './features/site/pages/FaqPage.jsx';
import PrivacyPage from './features/site/pages/PrivacyPage.jsx';
import OrientationPage from './features/site/pages/OrientationPage.jsx';
import LoginPage from './features/auth/pages/LoginPage.jsx';
import RegisterPage from './features/auth/pages/RegisterPage.jsx';
import BookingPage from './features/booking/pages/BookingPage.jsx';
import MercadoPagoReturnPage from './features/booking/pages/MercadoPagoReturnPage.jsx';
import BookingDetailsPage from './features/booking/pages/BookingDetailsPage.jsx';
import MyBookingsPage from './features/booking/pages/MyBookingsPage.jsx';
import RescheduleBookingPage from './features/booking/pages/RescheduleBookingPage.jsx';
import ActivateAccountPage from './features/auth/pages/ActivateAccountPage.jsx';
import RecoverAccessPage from './features/auth/pages/RecoverAccessPage.jsx';
import ResetPasswordPage from './features/auth/pages/ResetPasswordPage.jsx';
import VerifyEmailPage from './features/auth/pages/VerifyEmailPage.jsx';

// El panel administrativo va en archivos aparte: quien entra a reservar no descarga su código
// ni sus estilos. Se bajan recién al abrir una ruta /admin.
const AdminLayout = lazy(() => import('./features/admin/AdminLayout.jsx'));
const AdminServicesPage = lazy(() => import('./features/admin/pages/AdminServicesPage.jsx'));
const AdminProfessionalsPage = lazy(() => import('./features/admin/pages/AdminProfessionalsPage.jsx'));
const AdminAgendaPage = lazy(() => import('./features/admin/pages/AdminAgendaPage.jsx'));
const AdminHomePage = lazy(() => import('./features/admin/pages/AdminHomePage.jsx'));
const AdminPendingPage = lazy(() => import('./features/admin/pages/AdminPendingPage.jsx'));
const AdminPaymentsPage = lazy(() => import('./features/admin/pages/AdminPaymentsPage.jsx'));
const AdminBookingsPage = lazy(() => import('./features/admin/pages/AdminBookingsPage.jsx'));
const AdminUsersPage = lazy(() => import('./features/admin/pages/AdminUsersPage.jsx'));
const AdminTransferProofsPage = lazy(() => import('./features/admin/pages/AdminTransferProofsPage.jsx'));
const AdminLoginPage = lazy(() => import('./features/admin/pages/AdminLoginPage.jsx'));

const panelLoading = <p className="container page-section" role="status">Cargando panel…</p>;

export default function App() {
  const { isAuthenticated, role } = useAuth();
  const location = useLocation();
  return (
    <Routes>
      <Route path="admin/ingresar" element={<Suspense fallback={panelLoading}><AdminLoginPage /></Suspense>} />
      <Route path="admin" element={<Suspense fallback={panelLoading}><AdminLayout /></Suspense>}>
        <Route index element={<AdminHomePage />} />
        <Route path="pendientes" element={<AdminPendingPage />} />
        <Route path="comprobantes" element={<AdminTransferProofsPage />} />
        <Route path="pagos" element={<AdminPaymentsPage />} />
        <Route
          path="servicios"
          element={
            <AdminServicesPage />
          }
        />
        <Route path="profesionales" element={<AdminProfessionalsPage />} />
        <Route path="transferencias" element={<Navigate to="/admin/pendientes" replace />} />
        <Route path="turnos" element={<AdminBookingsPage />} />
        <Route
          path="agenda"
          element={
            <AdminAgendaPage />
          }
        />
        <Route
          path="usuarios"
          element={
            <AdminUsersPage />
          }
        />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
      <Route element={<PublicLayout />}>
        <Route path="activar-cuenta" element={<ActivateAccountPage />} />
        <Route path="recuperar-acceso" element={<RecoverAccessPage />} />
        <Route path="restablecer-contrasena" element={<ResetPasswordPage />} />
        <Route path="verificar-correo" element={<VerifyEmailPage />} />
        <Route path="reservar" element={<BookingPage />} />
        <Route path="reservas/:bookingId/pago/retorno/:result" element={isAuthenticated
          ? <MercadoPagoReturnPage />
          : <Navigate to={'/ingresar?returnTo=' + encodeURIComponent(
            location.pathname + location.search
          )} replace />} />
        <Route
          index
          element={isAuthenticated ? <Navigate to="/mi-cuenta" replace /> : <HomePage />}
        />
        <Route
          path="mi-cuenta"
          element={isAuthenticated ? <AccountPage /> : <Navigate to="/ingresar" replace />}
        />
        <Route
          path="mis-turnos"
          element={
            isAuthenticated ? (
              <MyBookingsPage />
            ) : (
              <Navigate to="/ingresar" replace />
            )
          }
        />
        <Route path="mis-turnos/:bookingId" element={isAuthenticated
          ? <BookingDetailsPage /> : <Navigate to="/ingresar" replace />} />
        <Route path="mis-turnos/:bookingId/reprogramar" element={isAuthenticated
          ? <RescheduleBookingPage /> : <Navigate to="/ingresar" replace />} />
        <Route
          path="mis-cuponeras"
          element={
            isAuthenticated ? (
              <AccountSectionPage section="vouchers" />
            ) : (
              <Navigate to="/ingresar" replace />
            )
          }
        />
        <Route
          path="mi-perfil"
          element={
            isAuthenticated ? (
              <AccountSectionPage section="profile" />
            ) : (
              <Navigate to="/ingresar" replace />
            )
          }
        />
        <Route path="tratamientos" element={<CatalogPage kind="treatment" />} />
        <Route path="tratamientos/:id" element={<CatalogDetailPage kind="treatment" />} />
        <Route path="packs" element={<CatalogPage kind="pack" />} />
        <Route path="packs/:id" element={<CatalogDetailPage kind="pack" />} />
        <Route path="preguntas-frecuentes" element={<FaqPage />} />
        <Route path="privacidad" element={<PrivacyPage />} />
        <Route path="orientacion" element={<OrientationPage />} />
        <Route
          path="ingresar"
          element={isAuthenticated ? <Navigate to={postLoginPath(location.search, role)} replace /> : <LoginPage />}
        />
        <Route
          path="registrarse"
          element={isAuthenticated ? <Navigate to={bookingReturnPath(location.search)} replace /> : <RegisterPage />}
        />
        <Route
          path="nosotros"
          element={
            <SectionPage
              title="Nosotros y contacto"
              description="Un espacio pensado para cuidarte."
            />
          }
        />
        <Route
          path="contacto"
          element={<SectionPage title="Contacto" description="Estamos para acompañarte." />}
        />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  );
}
