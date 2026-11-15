import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { bookingReturnPath, postLoginPath } from './auth/bookingReturnPath.js';
import { useAuth } from './auth/AuthContext.jsx';
import AccountPage from './pages/AccountPage.jsx';
import AccountSectionPage from './pages/AccountSectionPage.jsx';
import PublicLayout from './layouts/PublicLayout.jsx';
import HomePage from './pages/HomePage.jsx';
import NotFoundPage from './pages/NotFoundPage.jsx';
import SectionPage from './pages/SectionPage.jsx';
import CatalogPage from './pages/CatalogPage.jsx';
import CatalogDetailPage from './pages/CatalogDetailPage.jsx';
import FaqPage from './pages/FaqPage.jsx';
import OrientationPage from './pages/OrientationPage.jsx';
import LoginPage from './pages/LoginPage.jsx';
import RegisterPage from './pages/RegisterPage.jsx';
import BookingPage from './pages/BookingPage.jsx';
import MercadoPagoReturnPage from './pages/MercadoPagoReturnPage.jsx';
import BookingDetailsPage from './pages/BookingDetailsPage.jsx';
import MyBookingsPage from './pages/MyBookingsPage.jsx';
import ActivateAccountPage from './pages/ActivateAccountPage.jsx';

// El panel administrativo va en archivos aparte: quien entra a reservar no descarga su código
// ni sus estilos. Se bajan recién al abrir una ruta /admin.
const AdminLayout = lazy(() => import('./layouts/AdminLayout.jsx'));
const AdminServicesPage = lazy(() => import('./pages/AdminServicesPage.jsx'));
const AdminProfessionalsPage = lazy(() => import('./pages/AdminProfessionalsPage.jsx'));
const AdminAgendaPage = lazy(() => import('./pages/AdminAgendaPage.jsx'));
const AdminHomePage = lazy(() => import('./pages/AdminHomePage.jsx'));
const AdminPendingPage = lazy(() => import('./pages/AdminPendingPage.jsx'));
const AdminPaymentsPage = lazy(() => import('./pages/AdminPaymentsPage.jsx'));
const AdminBookingsPage = lazy(() => import('./pages/AdminBookingsPage.jsx'));
const AdminUsersPage = lazy(() => import('./pages/AdminUsersPage.jsx'));
const AdminLoginPage = lazy(() => import('./pages/AdminLoginPage.jsx'));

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
