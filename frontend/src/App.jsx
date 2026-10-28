import { Navigate, Route, Routes } from 'react-router-dom';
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
import LoginPage from './pages/LoginPage.jsx';
import RegisterPage from './pages/RegisterPage.jsx';

export default function App() {
  const { isAuthenticated } = useAuth();
  return (
    <Routes>
      <Route path="admin" element={<AdminLayout />}>
        <Route
          index
          element={
            <SectionPage
              title="Administración"
              description="Gestión de servicios, disponibilidad y usuarios."
            />
          }
        />
        <Route
          path="servicios"
          element={
            <SectionPage
              title="Administrar servicios"
              description="La gestión del catálogo estará disponible próximamente."
            />
          }
        />
        <Route
          path="agenda"
          element={
            <SectionPage
              title="Configurar disponibilidad"
              description="La configuración de la agenda estará disponible próximamente."
            />
          }
        />
        <Route
          path="usuarios"
          element={
            <SectionPage
              title="Usuarios y roles"
              description="La administración de permisos estará disponible próximamente."
            />
          }
        />
        <Route path="*" element={<NotFoundPage />} />
      </Route>
      <Route element={<PublicLayout />}>
        <Route
          path="reservar"
          element={
            <SectionPage
              title="Solicitar una reserva"
              description="La consulta de horarios y las reservas estarán disponibles próximamente."
            />
          }
        />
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
              <AccountSectionPage section="appointments" />
            ) : (
              <Navigate to="/ingresar" replace />
            )
          }
        />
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
          element={isAuthenticated ? <Navigate to="/mi-cuenta" replace /> : <LoginPage />}
        />
        <Route
          path="registrarse"
          element={isAuthenticated ? <Navigate to="/mi-cuenta" replace /> : <RegisterPage />}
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
