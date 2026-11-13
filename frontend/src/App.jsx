import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { bookingReturnPath } from './auth/bookingReturnPath.js';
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
import AdminLayout from './layouts/AdminLayout.jsx';
import AdminServicesPage from './pages/AdminServicesPage.jsx';
import AdminProfessionalsPage from './pages/AdminProfessionalsPage.jsx';
import AdminAgendaPage from './pages/AdminAgendaPage.jsx';
import LoginPage from './pages/LoginPage.jsx';
import RegisterPage from './pages/RegisterPage.jsx';
import BookingPage from './pages/BookingPage.jsx';
import MercadoPagoReturnPage from './pages/MercadoPagoReturnPage.jsx';
import BookingDetailsPage from './pages/BookingDetailsPage.jsx';
import MyBookingsPage from './pages/MyBookingsPage.jsx';
import AdminBankTransferPage from './pages/AdminBankTransferPage.jsx';
import AdminBookingsPage from './pages/AdminBookingsPage.jsx';
import AdminUsersPage from './pages/AdminUsersPage.jsx';
import ActivateAccountPage from './pages/ActivateAccountPage.jsx';
import AdminLoginPage from './pages/AdminLoginPage.jsx';

export default function App() {
  const { isAuthenticated, role } = useAuth();
  const location = useLocation();
  return (
    <Routes>
      <Route path="admin/ingresar" element={<AdminLoginPage />} />
      <Route path="admin" element={<AdminLayout />}>
        <Route
          index
          element={
            <SectionPage
              title={role === 'COLLABORATOR' ? 'Área profesional' : 'Administración'}
              description={role === 'COLLABORATOR'
                ? 'Consultá tus turnos y coordiná tus horarios.'
                : 'Gestión de servicios, disponibilidad y usuarios.'}
            />
          }
        />
        <Route
          path="servicios"
          element={
            <AdminServicesPage />
          }
        />
        <Route path="profesionales" element={<AdminProfessionalsPage />} />
        <Route path="transferencias" element={<AdminBankTransferPage />} />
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
          element={isAuthenticated ? <Navigate to={bookingReturnPath(location.search)} replace /> : <LoginPage />}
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
