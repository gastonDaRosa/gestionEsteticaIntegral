import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { getProfile } from '../api/profileApi.js';
import { SESSION_EXPIRED_EVENT } from '../api/httpClient.js';
import { roleFromToken } from './tokenRole.js';

const TOKEN_KEY = 'authToken';
const EXPIRES_KEY = 'authTokenExpiresAt';
const PROFILE_KEY = 'authProfile';


function readProfile() {
  try {
    return localStorage.getItem(TOKEN_KEY) && Number(localStorage.getItem(EXPIRES_KEY)) > Date.now()
      ? JSON.parse(localStorage.getItem(PROFILE_KEY))
      : null;
  } catch {
    return null;
  }
}

// Used only for display after the backend has authenticated the Google credential.
function profileFromCredential(credential) {
  try {
    const payload = credential.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const bytes = Uint8Array.from(atob(payload), (character) => character.charCodeAt(0));
    const claims = JSON.parse(new TextDecoder().decode(bytes));
    return { firstName: claims.given_name || claims.name || '' };
  } catch {
    return null;
  }
}

const AuthContext = createContext({
  isAuthenticated: false,
  role: null,
  startSession: () => {},
  endSession: () => {},
});

function readStoredToken() {
  try {
    const token = localStorage.getItem(TOKEN_KEY);
    const expiresAt = Number(localStorage.getItem(EXPIRES_KEY));
    if (token && expiresAt > Date.now()) {
      return token;
    }
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(EXPIRES_KEY);
  } catch {
    // localStorage no disponible (modo privado estricto): se sigue sin sesión
  }
  return null;
}

export function AuthProvider({ children }) {
  const [token, setToken] = useState(readStoredToken);
  const [profile, setProfile] = useState(readProfile);
  // Sube para pedir el perfil otra vez sin esperar los 30 s (por ejemplo, después de verificar el correo)
  const [profileVersion, setProfileVersion] = useState(0);
  const refreshProfile = useCallback(() => setProfileVersion((current) => current + 1), []);

  // profileSource: el ID token de Google (string) o, en el registro con contraseña, { firstName }
  const startSession = useCallback((authResponse, profileSource) => {
    const nextProfile =
      typeof profileSource === 'string'
        ? profileFromCredential(profileSource)
        : (profileSource ?? null);
    const expiresAt = Date.now() + authResponse.expiresInSeconds * 1000;
    try {
      localStorage.setItem(TOKEN_KEY, authResponse.accessToken);
      localStorage.setItem(EXPIRES_KEY, String(expiresAt));
      localStorage.setItem(PROFILE_KEY, JSON.stringify(nextProfile));
    } catch {
      // sin persistencia la sesión dura hasta recargar la página
    }
    setToken(authResponse.accessToken);
    setProfile(nextProfile);
  }, []);

  const endSession = useCallback(() => {
    try {
      localStorage.removeItem(TOKEN_KEY);
      localStorage.removeItem(EXPIRES_KEY);
      localStorage.removeItem(PROFILE_KEY);
    } catch {
      // nada que limpiar
    }
    setToken(null);
    setProfile(null);
  }, []);

  // Cualquier pedido que reciba 401 con el token actual avisa por este evento,
  // así la sesión se cierra en un solo lugar y no depende de cada pantalla.
  useEffect(() => {
    window.addEventListener(SESSION_EXPIRED_EVENT, endSession);
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, endSession);
  }, [endSession]);

  // Con sesión, trae el perfil real del backend. Si el token ya no sirve
  // (vencido, cuenta bloqueada), la API responde 401 y se cierra la sesión.
  useEffect(() => {
    if (!token) {
      return undefined;
    }
    let active = true;
    function loadProfile() {
      getProfile()
        .then((nextProfile) => {
          if (!active) return;
          try {
            localStorage.setItem(PROFILE_KEY, JSON.stringify(nextProfile));
          } catch {
            // sin persistencia se vuelve a pedir al recargar
          }
          setProfile(nextProfile);
        })
        .catch((requestError) => {
          if (active && requestError?.status === 401) {
            endSession();
          }
          // Otros errores (red, 500): se mantiene el perfil guardado
        });
    }
    loadProfile();
    const refreshTimer = window.setInterval(loadProfile, 30000);
    window.addEventListener('focus', loadProfile);
    return () => {
      active = false;
      window.clearInterval(refreshTimer);
      window.removeEventListener('focus', loadProfile);
    };
  }, [token, endSession, profileVersion]);

  const value = useMemo(
    () => ({
      isAuthenticated: Boolean(token),
      role: profile?.role || roleFromToken(token),
      permissions: profile?.permissions || [],
      profile,
      startSession,
      endSession,
      refreshProfile,
    }),
    [token, profile, startSession, endSession, refreshProfile]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  return useContext(AuthContext);
}
