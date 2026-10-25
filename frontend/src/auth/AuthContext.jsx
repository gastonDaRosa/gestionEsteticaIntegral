import { createContext, useCallback, useContext, useMemo, useState } from 'react';

const TOKEN_KEY = 'authToken';
const EXPIRES_KEY = 'authTokenExpiresAt';

const AuthContext = createContext({
  isAuthenticated: false,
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

  const startSession = useCallback((authResponse) => {
    const expiresAt = Date.now() + authResponse.expiresInSeconds * 1000;
    try {
      localStorage.setItem(TOKEN_KEY, authResponse.accessToken);
      localStorage.setItem(EXPIRES_KEY, String(expiresAt));
    } catch {
      // sin persistencia la sesión dura hasta recargar la página
    }
    setToken(authResponse.accessToken);
  }, []);

  const endSession = useCallback(() => {
    try {
      localStorage.removeItem(TOKEN_KEY);
      localStorage.removeItem(EXPIRES_KEY);
    } catch {
      // nada que limpiar
    }
    setToken(null);
  }, []);

  const value = useMemo(
    () => ({ isAuthenticated: Boolean(token), startSession, endSession }),
    [token, startSession, endSession]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  return useContext(AuthContext);
}
